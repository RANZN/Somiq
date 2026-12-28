package com.ranjan.somiq.chat.ui.conversation

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.usecase.ChatRealtimeUseCase
import com.ranjan.somiq.chat.domain.usecase.CreateConversationUseCase
import com.ranjan.somiq.chat.domain.usecase.DeleteMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.EditMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.GetConversationsUseCase
import com.ranjan.somiq.chat.domain.usecase.GetMessagesUseCase
import com.ranjan.somiq.chat.domain.usecase.MarkAsReadUseCase
import com.ranjan.somiq.chat.domain.usecase.SendMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.ToggleReactionUseCase
import com.ranjan.somiq.chat.domain.usecase.UploadChatMediaUseCase
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Effect
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.ScreenError
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.UiState
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.compressMediaForUpload
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_copied
import com.ranjan.somiq.core.resources.error_could_not_read_media
import com.ranjan.somiq.core.util.buildMediaUploadFileName
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.isVideoMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ConversationViewModel(
    private val initialConversationId: String?,
    private val targetUserId: String?,
    private val initialTitle: String?,
    private val chatRealtimeUseCase: ChatRealtimeUseCase,
    private val getConversationsUseCase: GetConversationsUseCase,
    private val createConversationUseCase: CreateConversationUseCase,
    private val getMessagesUseCase: GetMessagesUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val editMessageUseCase: EditMessageUseCase,
    private val deleteMessageUseCase: DeleteMessageUseCase,
    private val toggleReactionUseCase: ToggleReactionUseCase,
    private val markAsReadUseCase: MarkAsReadUseCase,
    private val uploadChatMediaUseCase: UploadChatMediaUseCase,
    private val authStateManager: AuthStateManager,
    private val mediaPicker: MediaPicker,
) : BaseViewModel<Intent, Effect>() {

    val uiState: StateFlow<UiState>
        field = MutableStateFlow(
            UiState(
                conversationId = initialConversationId,
                targetUserId = targetUserId,
                initialTitle = initialTitle,
            )
        )

    private var observationJob: Job? = null
    private var typingStopJob: Job? = null
    private var highlightJob: Job? = null
    private val activeUploadJobs = mutableMapOf<String, Job>()
    private var lastTypingSentAtMs: Long = 0L
    private var sentTypingActive: Boolean = false
    private var lastMarkedReadMessageId: String? = null
    private var localMessageSeq: Long = 0L

    init {
        chatRealtimeUseCase.ensureSocketStarted()
        observeConnectionAndErrors()
        handleIntent(Intent.Load)
    }

    private fun observeConnectionAndErrors() {
        viewModelScope.launch {
            authStateManager.userId.collect { uid ->
                uiState.update { it.copy(currentUserId = uid) }
            }
        }
        viewModelScope.launch {
            chatRealtimeUseCase.connectionState.collect { state ->
                uiState.update { it.copy(connectionState = state) }
            }
        }
        viewModelScope.launch {
            chatRealtimeUseCase.reconnected.collect {
                val convId = uiState.value.conversationId ?: return@collect
                loadInitialMessages(convId, showLoading = false)
            }
        }
        viewModelScope.launch {
            chatRealtimeUseCase.socketErrors.collect { err ->
                if (err.message.isNotBlank()) {
                    showSnackbar(UiText.Dynamic(err.message))
                }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        when (intent) {
            Intent.Load, Intent.Retry -> initializeConversation()
            Intent.LoadMore -> loadMoreMessages()
            is Intent.MessageTextChange -> onMessageTextChange(intent.text)
            Intent.SendMessage -> submitComposer()
            Intent.AttachImage -> attachAndSendImage()
            is Intent.RetryMessage -> retryMessage(intent.clientMessageId)
            is Intent.CancelMediaUpload -> cancelMediaUpload(intent.clientMessageId)
            is Intent.OpenImagePreview -> uiState.update { it.copy(previewImageUrl = intent.imageUrl) }
            Intent.CloseImagePreview -> uiState.update { it.copy(previewImageUrl = null) }
            is Intent.OpenMessageActions -> {
                if (!intent.message.isDeleted && intent.message.status == MessageStatus.SENT) {
                    uiState.update { it.copy(selectedActionMessage = intent.message) }
                }
            }
            Intent.DismissMessageActions -> uiState.update { it.copy(selectedActionMessage = null) }
            is Intent.StartReply -> {
                if (!intent.message.isDeleted && intent.message.status == MessageStatus.SENT) {
                    uiState.update {
                        it.copy(
                            replyingTo = intent.message,
                            editingMessage = null,
                            selectedActionMessage = null,
                        )
                    }
                }
            }
            Intent.CancelReply -> uiState.update { it.copy(replyingTo = null) }
            is Intent.StartEdit -> {
                val msg = intent.message
                if (!msg.isDeleted &&
                    msg.type == MessageType.TEXT &&
                    msg.status == MessageStatus.SENT &&
                    msg.senderId == uiState.value.currentUserId
                ) {
                    uiState.update {
                        it.copy(
                            editingMessage = msg,
                            replyingTo = null,
                            selectedActionMessage = null,
                            messageText = msg.content,
                        )
                    }
                }
            }
            Intent.CancelEdit -> uiState.update { it.copy(editingMessage = null, messageText = "") }
            is Intent.DeleteMessage -> deleteMessage(intent.message)
            is Intent.ToggleReaction -> toggleReaction(intent.messageId, intent.emoji)
            is Intent.JumpToMessage -> jumpToMessage(intent.messageId)
            Intent.CopiedMessage -> {
                uiState.update { it.copy(selectedActionMessage = null) }
                showSnackbar(UiText.Resource(Res.string.chat_copied))
            }
            Intent.NavigateBack -> emitEffect(Effect.NavigateBack)
            Intent.StartVoiceCall -> {
                val state = uiState.value
                val uid = state.conversation?.otherParticipantId(state.currentUserId)
                    ?: state.targetUserId
                    ?: return
                val name = state.conversation?.displayTitle(state.currentUserId)
                    ?: state.initialTitle
                    ?: uid
                emitEffect(Effect.StartVoiceCall(uid, name))
            }
            Intent.StartVideoCall -> {
                val state = uiState.value
                val uid = state.conversation?.otherParticipantId(state.currentUserId)
                    ?: state.targetUserId
                    ?: return
                val name = state.conversation?.displayTitle(state.currentUserId)
                    ?: state.initialTitle
                    ?: uid
                emitEffect(Effect.StartVideoCall(uid, name))
            }
        }
    }

    private fun initializeConversation() {
        if (uiState.value.isLoading) return
        viewModelScope.launch {
            val uid = authStateManager.getUserId()
            uiState.update { it.copy(currentUserId = uid, error = null) }

            val localResolvedConv = uiState.value.conversationId?.let { id ->
                getConversationsUseCase.getLocal(id)
            } ?: targetUserId?.let { target ->
                getConversationsUseCase.findLocalDirect(target)
            }

            if (localResolvedConv != null) {
                val quickMessages = getMessagesUseCase.getLocal(localResolvedConv.id)
                    .ifEmpty { listOfNotNull(localResolvedConv.lastMessage) }
                uiState.update {
                    it.copy(
                        conversationId = localResolvedConv.id,
                        conversation = it.conversation ?: localResolvedConv,
                        messages = if (it.messages.isEmpty()) quickMessages else it.messages,
                        isLoading = quickMessages.isEmpty() && it.messages.isEmpty(),
                    )
                }
            }

            val convId = uiState.value.conversationId ?: localResolvedConv?.id ?: run {
                val target = targetUserId
                if (target.isNullOrBlank()) {
                    uiState.update {
                        it.copy(
                            isLoading = false,
                            error = IllegalStateException("Missing conversation target")
                                .toAppError(ScreenError.CreateConversationFailed),
                        )
                    }
                    return@launch
                }
                uiState.update { it.copy(isLoading = true) }
                val created = createConversationUseCase.direct(target)
                created.fold(
                    onSuccess = { conv ->
                        uiState.update { it.copy(conversationId = conv.id, conversation = conv) }
                        conv.id
                    },
                    onFailure = { e ->
                        uiState.update {
                            it.copy(
                                isLoading = false,
                                error = e.toAppError(ScreenError.CreateConversationFailed),
                            )
                        }
                        return@launch
                    },
                )
            }

            val cachedMessages = getMessagesUseCase.getLocal(convId)
                .ifEmpty { listOfNotNull(localResolvedConv?.lastMessage) }
            uiState.update {
                it.copy(
                    conversationId = convId,
                    conversation = it.conversation ?: localResolvedConv,
                    messages = if (it.messages.isEmpty()) cachedMessages else it.messages,
                    isLoading = cachedMessages.isEmpty() && it.messages.isEmpty(),
                )
            }

            chatRealtimeUseCase.setActiveConversation(convId)
            startObservingConversation(convId)
            if (uiState.value.conversation == null && localResolvedConv == null) {
                viewModelScope.launch {
                    getConversationsUseCase.fetchRemote(convId).onSuccess { conv ->
                        uiState.update { it.copy(conversation = conv) }
                    }
                }
            }
            loadInitialMessages(convId, showLoading = cachedMessages.isEmpty() && uiState.value.messages.isEmpty())
        }
    }

    private fun startObservingConversation(conversationId: String) {
        if (observationJob?.isActive == true) return
        observationJob = viewModelScope.launch {
            launch {
                getConversationsUseCase.conversations.collect { list ->
                    val conv = list.firstOrNull { it.id == conversationId }
                    if (conv != null) {
                        uiState.update { it.copy(conversation = conv) }
                    }
                }
            }
            launch {
                var observedNonEmpty = false
                getMessagesUseCase.observe(conversationId).collect { messages ->
                    if (messages.isNotEmpty()) {
                        observedNonEmpty = true
                    }
                    uiState.update {
                        val effective = if (messages.isNotEmpty() || observedNonEmpty) {
                            messages
                        } else {
                            it.messages
                        }
                        it.copy(
                            messages = effective,
                            isLoading = if (effective.isNotEmpty()) false else it.isLoading,
                            error = if (effective.isNotEmpty()) null else it.error,
                        )
                    }
                    markLatestIncomingAsRead(conversationId, messages)
                }
            }
            launch {
                chatRealtimeUseCase.observeTypingUsers(conversationId).collect { typingIds ->
                    val participants = uiState.value.conversation?.participants.orEmpty()
                    val names = typingIds.map { typingId ->
                        participants.firstOrNull { it.id == typingId }?.name
                            ?.takeIf(String::isNotBlank)
                            ?: typingId
                    }
                    uiState.update { it.copy(typingUserNames = names) }
                }
            }
            launch {
                chatRealtimeUseCase.observeLastReadByOthers(conversationId).collect { readId ->
                    uiState.update { it.copy(lastReadMessageIdByOthers = readId) }
                }
            }
        }
    }

    private suspend fun loadInitialMessages(conversationId: String, showLoading: Boolean) {
        if (showLoading) {
            uiState.update { it.copy(isLoading = true, error = null) }
        }
        getMessagesUseCase(
            conversationId = conversationId,
            limit = PAGE_LIMIT,
            after = null,
            refresh = true,
        ).onSuccess { page ->
            uiState.update {
                it.copy(
                    isLoading = false,
                    nextCursor = page.nextCursor,
                    error = null,
                )
            }
        }.onFailure { e ->
            val appError = e.toAppError(ScreenError.LoadMessagesFailed)
            uiState.update {
                it.copy(
                    isLoading = false,
                    error = if (it.messages.isEmpty()) appError else null,
                )
            }
        }
    }

    private fun loadMoreMessages() {
        val state = uiState.value
        val convId = state.conversationId ?: return
        val cursor = state.nextCursor ?: return
        if (!state.canLoadMore) return

        viewModelScope.launch {
            uiState.update { it.copy(isLoadingMore = true) }
            getMessagesUseCase(
                conversationId = convId,
                limit = PAGE_LIMIT,
                after = cursor,
                refresh = false,
            ).onSuccess { page ->
                uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        nextCursor = page.nextCursor,
                    )
                }
            }.onFailure { e ->
                uiState.update { it.copy(isLoadingMore = false) }
                showSnackbar(e.toAppError(ScreenError.LoadMessagesFailed))
            }
        }
    }

    private fun onMessageTextChange(text: String) {
        uiState.update { it.copy(messageText = text) }
        val convId = uiState.value.conversationId ?: return
        if (uiState.value.isEditing) return

        if (text.isBlank()) {
            stopTypingNow(convId)
            return
        }

        val now = currentTimeMillis()
        if (!sentTypingActive || now - lastTypingSentAtMs >= TYPING_THROTTLE_MS) {
            sentTypingActive = true
            lastTypingSentAtMs = now
            viewModelScope.launch {
                chatRealtimeUseCase.sendTyping(convId, isTyping = true)
            }
        }

        typingStopJob?.cancel()
        typingStopJob = viewModelScope.launch {
            delay(TYPING_IDLE_TIMEOUT_MS)
            stopTypingNow(convId)
        }
    }

    private fun stopTypingNow(conversationId: String) {
        typingStopJob?.cancel()
        typingStopJob = null
        if (!sentTypingActive) return
        sentTypingActive = false
        viewModelScope.launch {
            chatRealtimeUseCase.sendTyping(conversationId, isTyping = false)
        }
    }

    private fun submitComposer() {
        val state = uiState.value
        val convId = state.conversationId ?: return
        val content = state.messageText.trim()
        if (content.isBlank()) return

        val editing = state.editingMessage
        if (editing != null) {
            uiState.update { it.copy(messageText = "", editingMessage = null) }
            if (content == editing.content) return
            viewModelScope.launch {
                editMessageUseCase(convId, editing.id, content).onFailure { e ->
                    showSnackbar(e.toAppError(ScreenError.EditMessageFailed))
                }
            }
            return
        }

        stopTypingNow(convId)
        val replyPreview = state.replyingTo?.let { buildReplyPreview(it) }
        uiState.update { it.copy(messageText = "", replyingTo = null) }

        val clientMessageId = nextClientMessageId()
        viewModelScope.launch {
            sendMessageUseCase(
                conversationId = convId,
                content = content,
                type = MessageType.TEXT,
                clientMessageId = clientMessageId,
                replyTo = replyPreview,
            ).onFailure { e ->
                showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
            }
        }
    }

    private fun buildReplyPreview(message: ChatMessage): ReplyPreview {
        val state = uiState.value
        val senderName = if (message.senderId == state.currentUserId) {
            ""
        } else {
            state.conversation?.participants
                ?.firstOrNull { it.id == message.senderId }
                ?.name
                ?.takeIf { it.isNotBlank() }
                ?: state.conversation?.displayTitle(state.currentUserId)
                ?: state.initialTitle
                ?: message.senderId
        }
        return ReplyPreview(
            messageId = message.id,
            senderId = message.senderId,
            senderName = senderName,
            content = message.content,
            type = message.type,
        )
    }

    private fun deleteMessage(message: ChatMessage) {
        val convId = uiState.value.conversationId ?: return
        if (message.senderId != uiState.value.currentUserId || message.isDeleted) return
        uiState.update {
            it.copy(
                selectedActionMessage = null,
                editingMessage = if (it.editingMessage?.id == message.id) null else it.editingMessage,
                replyingTo = if (it.replyingTo?.id == message.id) null else it.replyingTo,
            )
        }
        viewModelScope.launch {
            deleteMessageUseCase(convId, message.id).onFailure { e ->
                showSnackbar(e.toAppError(ScreenError.DeleteMessageFailed))
            }
        }
    }

    private fun toggleReaction(messageId: String, emoji: String) {
        val convId = uiState.value.conversationId ?: return
        uiState.update { it.copy(selectedActionMessage = null) }
        viewModelScope.launch {
            toggleReactionUseCase(convId, messageId, emoji).onFailure { e ->
                showSnackbar(e.toAppError(ScreenError.ReactFailed))
            }
        }
    }

    private fun jumpToMessage(messageId: String) {
        val index = uiState.value.messages.indexOfFirst { it.id == messageId }
        if (index < 0) return
        emitEffect(Effect.ScrollToMessageIndex(index))
        highlightJob?.cancel()
        uiState.update { it.copy(highlightedMessageId = messageId) }
        highlightJob = viewModelScope.launch {
            delay(HIGHLIGHT_DURATION_MS)
            uiState.update { it.copy(highlightedMessageId = null) }
        }
    }

    private fun attachAndSendImage() {
        val convId = uiState.value.conversationId ?: return

        viewModelScope.launch {
            val uris = mediaPicker.pickMultipleMedia()
            if (uris.isEmpty()) return@launch

            val firstReplyPreview = uiState.value.replyingTo?.let { buildReplyPreview(it) }
            if (firstReplyPreview != null) {
                uiState.update { it.copy(replyingTo = null) }
            }

            val staged = uris.mapIndexed { index, uri ->
                val clientMessageId = nextClientMessageId()
                val initialType = if (isVideoMedia(sourceUriOrName = uri)) MessageType.VIDEO else MessageType.IMAGE
                val itemReply = if (index == 0) firstReplyPreview else null
                sendMessageUseCase.stageLocalMedia(
                    conversationId = convId,
                    localUri = uri,
                    type = initialType,
                    clientMessageId = clientMessageId,
                    replyTo = itemReply,
                )
                Triple(clientMessageId, uri, initialType to itemReply)
            }

            staged.forEach { (clientMessageId, uri, meta) ->
                val (initialType, itemReply) = meta
                launchTrackedMediaUpload(
                    conversationId = convId,
                    clientMessageId = clientMessageId,
                    localUri = uri,
                    initialType = initialType,
                    replyTo = itemReply,
                )
            }
        }
    }

    private fun launchTrackedMediaUpload(
        conversationId: String,
        clientMessageId: String,
        localUri: String,
        initialType: MessageType,
        replyTo: ReplyPreview?,
    ) {
        activeUploadJobs.remove(clientMessageId)?.cancel()
        val job = viewModelScope.launch {
            uploadAndSendLocalMedia(
                conversationId = conversationId,
                clientMessageId = clientMessageId,
                localUri = localUri,
                initialType = initialType,
                replyTo = replyTo,
            )
        }
        activeUploadJobs[clientMessageId] = job
        job.invokeOnCompletion {
            if (activeUploadJobs[clientMessageId] === job) {
                activeUploadJobs.remove(clientMessageId)
            }
        }
    }

    private suspend fun uploadAndSendLocalMedia(
        conversationId: String,
        clientMessageId: String,
        localUri: String,
        initialType: MessageType,
        replyTo: ReplyPreview?,
    ) {
        try {
            val rawBytes = readUriToBytes(localUri)
            if (rawBytes == null) {
                sendMessageUseCase.markFailed(conversationId, clientMessageId)
                showSnackbar(UiText.Resource(Res.string.error_could_not_read_media))
                return
            }

            val actualType = if (isVideoMedia(sourceUriOrName = localUri, bytes = rawBytes)) {
                MessageType.VIDEO
            } else {
                initialType
            }
            if (actualType != initialType) {
                sendMessageUseCase.stageLocalMedia(
                    conversationId = conversationId,
                    localUri = localUri,
                    type = actualType,
                    clientMessageId = clientMessageId,
                    replyTo = replyTo,
                )
            }

            val compressed = compressMediaForUpload(
                sourceUri = localUri,
                bytes = rawBytes,
                isVideo = actualType == MessageType.VIDEO,
            )
            currentCoroutineContext().ensureActive()

            val fileName = compressed.extensionOverride?.let { ext ->
                "chat_${currentTimeMillis()}.$ext"
            } ?: buildMediaUploadFileName(
                prefix = "chat",
                timestampMs = currentTimeMillis(),
                sourceUri = localUri,
                bytes = compressed.bytes,
            )
            uploadChatMediaUseCase(bytes = compressed.bytes, fileName = fileName).fold(
                onSuccess = { uploadedUrl ->
                    currentCoroutineContext().ensureActive()
                    sendMessageUseCase(
                        conversationId = conversationId,
                        content = uploadedUrl,
                        type = actualType,
                        clientMessageId = clientMessageId,
                        replyTo = replyTo,
                    ).onFailure { e ->
                        if (e is CancellationException) throw e
                        sendMessageUseCase.markFailed(conversationId, clientMessageId)
                        showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
                    }
                },
                onFailure = { e ->
                    if (e is CancellationException) throw e
                    sendMessageUseCase.markFailed(conversationId, clientMessageId)
                    showSnackbar(e.toAppError(ScreenError.UploadAttachmentFailed))
                },
            )
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun cancelMediaUpload(clientMessageId: String) {
        val convId = uiState.value.conversationId ?: return
        activeUploadJobs.remove(clientMessageId)?.cancel()
        uiState.update { state ->
            state.copy(
                messages = state.messages.filterNot {
                    it.id == clientMessageId || it.clientMessageId == clientMessageId
                }
            )
        }
        viewModelScope.launch {
            sendMessageUseCase.cancelLocalMedia(convId, clientMessageId)
        }
    }

    private fun retryMessage(clientMessageId: String) {
        val convId = uiState.value.conversationId ?: return
        viewModelScope.launch {
            val existing = uiState.value.messages.firstOrNull {
                it.clientMessageId == clientMessageId || it.id == clientMessageId
            } ?: getMessagesUseCase.getLocal(convId).firstOrNull {
                it.clientMessageId == clientMessageId || it.id == clientMessageId
            }

            if (existing != null &&
                existing.type != MessageType.TEXT &&
                (existing.content.startsWith("file:", ignoreCase = true) ||
                    existing.content.startsWith("content:", ignoreCase = true))
            ) {
                sendMessageUseCase.stageLocalMedia(
                    conversationId = convId,
                    localUri = existing.content,
                    type = existing.type,
                    clientMessageId = clientMessageId,
                    replyTo = existing.replyTo,
                )
                launchTrackedMediaUpload(
                    conversationId = convId,
                    clientMessageId = clientMessageId,
                    localUri = existing.content,
                    initialType = existing.type,
                    replyTo = existing.replyTo,
                )
            } else {
                sendMessageUseCase.retry(convId, clientMessageId).onFailure { e ->
                    showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
                }
            }
        }
    }

    private fun markLatestIncomingAsRead(
        conversationId: String,
        messages: List<ChatMessage>,
    ) {
        val currentUserId = uiState.value.currentUserId
        val latestIncoming = messages.firstOrNull {
            it.status == MessageStatus.SENT && it.senderId != currentUserId
        } ?: return

        if (latestIncoming.id == lastMarkedReadMessageId) return
        lastMarkedReadMessageId = latestIncoming.id

        viewModelScope.launch {
            markAsReadUseCase(conversationId, latestIncoming.id)
        }
    }

    private fun nextClientMessageId(): String =
        "local-${currentTimeMillis()}-${++localMessageSeq}"

    override fun onCleared() {
        val convId = uiState.value.conversationId
        chatRealtimeUseCase.setActiveConversation(null)
        typingStopJob?.cancel()
        highlightJob?.cancel()
        if (convId != null && sentTypingActive) {
            sentTypingActive = false
            viewModelScope.launch {
                chatRealtimeUseCase.sendTyping(convId, isTyping = false)
            }
        }
        super.onCleared()
    }

    private companion object {
        const val PAGE_LIMIT = 20
        const val TYPING_THROTTLE_MS = 2_000L
        const val TYPING_IDLE_TIMEOUT_MS = 3_000L
        const val HIGHLIGHT_DURATION_MS = 1_500L
    }
}
