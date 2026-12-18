package com.ranjan.somiq.chat.ui.conversation

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.chat.domain.usecase.CreateConversationUseCase
import com.ranjan.somiq.chat.domain.usecase.GetMessagesUseCase
import com.ranjan.somiq.chat.domain.usecase.MarkAsReadUseCase
import com.ranjan.somiq.chat.domain.usecase.SendMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.UploadChatMediaUseCase
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Effect
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.ScreenError
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.UiState
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_could_not_read_image
import com.ranjan.somiq.core.util.buildUploadFileName
import com.ranjan.somiq.core.util.currentTimeMillis
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ConversationViewModel(
    private val initialConversationId: String?,
    private val targetUserId: String?,
    private val initialTitle: String?,
    private val chatRepository: ChatRepository,
    private val createConversationUseCase: CreateConversationUseCase,
    private val getMessagesUseCase: GetMessagesUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val markAsReadUseCase: MarkAsReadUseCase,
    private val uploadChatMediaUseCase: UploadChatMediaUseCase,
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
    private var lastTypingSentAtMs: Long = 0L
    private var sentTypingActive: Boolean = false
    private var lastMarkedReadMessageId: String? = null
    private var localMessageSeq: Long = 0L

    init {
        chatRepository.ensureSocketStarted()
        observeConnectionAndErrors()
        handleIntent(Intent.Load)
    }

    private fun observeConnectionAndErrors() {
        viewModelScope.launch {
            val uid = chatRepository.getCurrentUserId()
            uiState.update { it.copy(currentUserId = uid) }
        }
        viewModelScope.launch {
            chatRepository.connectionState.collect { state ->
                uiState.update { it.copy(connectionState = state) }
            }
        }
        viewModelScope.launch {
            chatRepository.reconnected.collect {
                val convId = uiState.value.conversationId ?: return@collect
                loadInitialMessages(convId, showLoading = false)
            }
        }
        viewModelScope.launch {
            chatRepository.socketErrors.collect { err ->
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
            Intent.SendMessage -> sendTextMessage()
            Intent.AttachImage -> attachAndSendImage()
            is Intent.RetryMessage -> retryMessage(intent.clientMessageId)
            is Intent.OpenImagePreview -> uiState.update { it.copy(previewImageUrl = intent.imageUrl) }
            Intent.CloseImagePreview -> uiState.update { it.copy(previewImageUrl = null) }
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
            val uid = chatRepository.getCurrentUserId()
            uiState.update { it.copy(isLoading = true, error = null, currentUserId = uid) }

            val convId = uiState.value.conversationId ?: run {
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

            chatRepository.setActiveConversation(convId)
            startObservingConversation(convId)
            if (uiState.value.conversation == null) {
                chatRepository.getConversation(convId).onSuccess { conv ->
                    uiState.update { it.copy(conversation = conv) }
                }
            }
            loadInitialMessages(convId, showLoading = true)
        }
    }

    private fun startObservingConversation(conversationId: String) {
        if (observationJob?.isActive == true) return
        observationJob = viewModelScope.launch {
            launch {
                chatRepository.conversations.collect { list ->
                    val conv = list.firstOrNull { it.id == conversationId }
                    if (conv != null) {
                        uiState.update { it.copy(conversation = conv) }
                    }
                }
            }
            launch {
                getMessagesUseCase.observe(conversationId).collect { messages ->
                    uiState.update { it.copy(messages = messages) }
                    markLatestIncomingAsRead(conversationId, messages)
                }
            }
            launch {
                chatRepository.observeTypingUsers(conversationId).collect { typingIds ->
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
                chatRepository.observeLastReadByOthers(conversationId).collect { readId ->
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
            if (uiState.value.messages.isNotEmpty()) {
                showSnackbar(appError)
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

        if (text.isBlank()) {
            stopTypingNow(convId)
            return
        }

        val now = currentTimeMillis()
        if (!sentTypingActive || now - lastTypingSentAtMs >= TYPING_THROTTLE_MS) {
            sentTypingActive = true
            lastTypingSentAtMs = now
            viewModelScope.launch {
                chatRepository.sendTyping(convId, isTyping = true)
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
            chatRepository.sendTyping(conversationId, isTyping = false)
        }
    }

    private fun sendTextMessage() {
        val state = uiState.value
        val convId = state.conversationId ?: return
        val content = state.messageText.trim()
        if (content.isBlank()) return

        stopTypingNow(convId)
        uiState.update { it.copy(messageText = "") }

        val clientMessageId = nextClientMessageId()
        viewModelScope.launch {
            sendMessageUseCase(
                conversationId = convId,
                content = content,
                type = MessageType.TEXT,
                clientMessageId = clientMessageId,
            ).onFailure { e ->
                showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
            }
        }
    }

    private fun attachAndSendImage() {
        val convId = uiState.value.conversationId ?: return
        if (uiState.value.isUploadingAttachment) return

        viewModelScope.launch {
            val uri = mediaPicker.pickMedia(MediaType.IMAGE) ?: return@launch
            val bytes = readUriToBytes(uri)
            if (bytes == null) {
                showSnackbar(UiText.Resource(Res.string.error_could_not_read_image))
                return@launch
            }

            uiState.update { it.copy(isUploadingAttachment = true) }
            val fileName = buildUploadFileName(
                prefix = "chat",
                timestampMs = currentTimeMillis(),
                sourceUri = uri,
                bytes = bytes,
            )
            uploadChatMediaUseCase(bytes = bytes, fileName = fileName).fold(
                onSuccess = { uploadedUrl ->
                    uiState.update { it.copy(isUploadingAttachment = false) }
                    val clientMessageId = nextClientMessageId()
                    sendMessageUseCase(
                        conversationId = convId,
                        content = uploadedUrl,
                        type = MessageType.IMAGE,
                        clientMessageId = clientMessageId,
                    ).onFailure { e ->
                        showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
                    }
                },
                onFailure = { e ->
                    uiState.update { it.copy(isUploadingAttachment = false) }
                    showSnackbar(e.toAppError(ScreenError.UploadAttachmentFailed))
                },
            )
        }
    }

    private fun retryMessage(clientMessageId: String) {
        val convId = uiState.value.conversationId ?: return
        viewModelScope.launch {
            sendMessageUseCase.retry(convId, clientMessageId).onFailure { e ->
                showSnackbar(e.toAppError(ScreenError.SendMessageFailed))
            }
        }
    }

    private fun markLatestIncomingAsRead(
        conversationId: String,
        messages: List<com.ranjan.somiq.chat.domain.model.ChatMessage>,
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
        chatRepository.setActiveConversation(null)
        typingStopJob?.cancel()
        if (convId != null && sentTypingActive) {
            sentTypingActive = false
            viewModelScope.launch {
                chatRepository.sendTyping(convId, isTyping = false)
            }
        }
        super.onCleared()
    }

    private companion object {
        const val PAGE_LIMIT = 20
        const val TYPING_THROTTLE_MS = 2_000L
        const val TYPING_IDLE_TIMEOUT_MS = 3_000L
    }
}
