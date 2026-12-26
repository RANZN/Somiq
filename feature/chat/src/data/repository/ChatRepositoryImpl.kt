package com.ranjan.somiq.chat.data.repository

import com.ranjan.somiq.chat.data.mapper.toDomain
import com.ranjan.somiq.chat.data.mapper.toDto
import com.ranjan.somiq.chat.data.mapper.toParticipant
import com.ranjan.somiq.chat.data.model.ChatAccountResponseDto
import com.ranjan.somiq.chat.data.model.ChatSearchResponseDto
import com.ranjan.somiq.chat.data.model.ChatUploadResponseDto
import com.ranjan.somiq.chat.data.model.ConversationDto
import com.ranjan.somiq.chat.data.model.ConversationTypeDto
import com.ranjan.somiq.chat.data.model.CreateConversationRequest
import com.ranjan.somiq.chat.data.model.EditMessageRestRequest
import com.ranjan.somiq.chat.data.model.MarkAsReadRequest
import com.ranjan.somiq.chat.data.model.MessageDto
import com.ranjan.somiq.chat.data.model.ReactMessageRestRequest
import com.ranjan.somiq.chat.data.model.SendMessageRestRequest
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.data.remote.ChatWebSocketClient
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.domain.model.SocketErrorEvent
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.network.ApiException
import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.inferImageContentType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

class ChatRepositoryImpl(
    private val httpClient: HttpClient,
    private val webSocketClient: ChatWebSocketClient,
    private val authStateManager: AuthStateManager,
    private val appScope: CoroutineScope,
) : ChatRepository {

    private val stateMutex = Mutex()
    private val participantMutex = Mutex()

    private val participantCache = mutableMapOf<String, ChatParticipant>()
    private val typingExpiryJobs = mutableMapOf<Pair<String, String>, Job>()
    private val pendingReplyByClientId = mutableMapOf<String, ReplyPreview>()

    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    override val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _messagesByConversation = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val _typingByConversation = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    override val typingByConversation: StateFlow<Map<String, Set<String>>> = _typingByConversation.asStateFlow()
    private val _lastReadByOthers = MutableStateFlow<Map<String, String>>(emptyMap())

    private val _socketErrors = MutableSharedFlow<SocketErrorEvent>(extraBufferCapacity = 32)
    override val socketErrors: SharedFlow<SocketErrorEvent> = _socketErrors.asSharedFlow()

    override val connectionState: StateFlow<SocketConnectionState> = webSocketClient.connectionState
    override val reconnected: SharedFlow<Unit> = webSocketClient.reconnected

    @Volatile
    private var activeConversationId: String? = null

    init {
        appScope.launch {
            webSocketClient.events.collect { event ->
                handleSocketEvent(event)
            }
        }
        appScope.launch {
            webSocketClient.reconnected.collect {
                getConversations(limit = 20, after = null, refresh = true)
            }
        }
        appScope.launch {
            authStateManager.userId.collect { uid ->
                if (uid.isNullOrBlank()) {
                    clearSessionState()
                }
            }
        }
    }

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        _messagesByConversation
            .map { it[conversationId].orEmpty() }
            .distinctUntilChanged()

    override fun observeTypingUsers(conversationId: String): Flow<Set<String>> =
        _typingByConversation
            .map { it[conversationId].orEmpty() }
            .distinctUntilChanged()

    override fun observeLastReadByOthers(conversationId: String): Flow<String?> =
        _lastReadByOthers
            .map { it[conversationId] }
            .distinctUntilChanged()

    override fun ensureSocketStarted() {
        webSocketClient.start()
    }

    override suspend fun connectSocketNow() {
        webSocketClient.connectNow()
    }

    override fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
    }

    override suspend fun getCurrentUserId(): String? = authStateManager.getUserId()

    override suspend fun getConversations(
        limit: Int,
        after: String?,
        refresh: Boolean,
    ): Result<PaginationResult<ChatConversation>> = safeApiCall(
        apiCall = {
            httpClient.get("v1/conversations") {
                parameter("limit", limit)
                if (!after.isNullOrBlank()) {
                    parameter("after", after)
                }
            }
        },
        onSuccess = { response ->
            val dtoPage = response.body<PaginationResult<ConversationDto>>()
            val resolved = resolveConversations(dtoPage.data)
            stateMutex.withLock {
                val nextList = if (after.isNullOrBlank() || refresh) {
                    val fetchedIds = resolved.mapTo(HashSet()) { it.id }
                    val tail = if (refresh) {
                        _conversations.value.filterNot { it.id in fetchedIds }
                    } else {
                        emptyList()
                    }
                    sortConversations(resolved + tail)
                } else {
                    val existing = _conversations.value
                    val byId = LinkedHashMap<String, ChatConversation>(existing.size + resolved.size)
                    existing.forEach { byId[it.id] = it }
                    resolved.forEach { byId[it.id] = it }
                    sortConversations(byId.values.toList())
                }
                _conversations.value = nextList
            }
            PaginationResult(data = resolved, nextCursor = dtoPage.nextCursor)
        },
    )

    override suspend fun getConversation(conversationId: String): Result<ChatConversation> = safeApiCall(
        apiCall = { httpClient.get("v1/conversations/$conversationId") },
        onSuccess = { response ->
            val dto = response.body<ConversationDto>()
            val resolved = resolveConversations(listOf(dto)).first()
            upsertConversation(resolved)
            resolved
        },
    )

    override suspend fun createOrGetDirectConversation(targetUserId: String): Result<ChatConversation> =
        safeApiCall(
            apiCall = {
                httpClient.post("v1/conversations") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        CreateConversationRequest(
                            type = ConversationTypeDto.DIRECT,
                            title = null,
                            participantIds = listOf(targetUserId),
                        )
                    )
                }
            },
            onSuccess = { response ->
                val dto = response.body<ConversationDto>()
                val resolved = resolveConversations(listOf(dto)).first()
                upsertConversation(resolved)
                resolved
            },
        )

    override suspend fun createGroupConversation(
        title: String?,
        participantIds: List<String>,
    ): Result<ChatConversation> = safeApiCall(
        apiCall = {
            httpClient.post("v1/conversations") {
                contentType(ContentType.Application.Json)
                setBody(
                    CreateConversationRequest(
                        type = ConversationTypeDto.GROUP,
                        title = title?.trim()?.takeIf { it.isNotEmpty() },
                        participantIds = participantIds.distinct(),
                    )
                )
            }
        },
        onSuccess = { response ->
            val dto = response.body<ConversationDto>()
            val resolved = resolveConversations(listOf(dto)).first()
            upsertConversation(resolved)
            resolved
        },
    )

    override suspend fun getMessages(
        conversationId: String,
        limit: Int,
        after: String?,
        refresh: Boolean,
    ): Result<PaginationResult<ChatMessage>> = safeApiCall(
        apiCall = {
            httpClient.get("v1/conversations/$conversationId/messages") {
                parameter("limit", limit)
                if (!after.isNullOrBlank()) {
                    parameter("after", after)
                }
            }
        },
        onSuccess = { response ->
            val dtoPage = response.body<PaginationResult<MessageDto>>()
            val fetched = dtoPage.data.map { it.toDomain() }
            stateMutex.withLock {
                val existing = _messagesByConversation.value[conversationId].orEmpty()
                val merged = mergeMessages(
                    existing = existing,
                    incoming = fetched,
                    isInitialOrRefresh = after.isNullOrBlank() || refresh,
                )
                _messagesByConversation.update { it + (conversationId to merged) }
            }
            PaginationResult(data = fetched, nextCursor = dtoPage.nextCursor)
        },
    )

    override suspend fun sendMessage(
        conversationId: String,
        content: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview?,
    ): Result<ChatMessage> {
        val currentUserId = authStateManager.getUserId().orEmpty()
        val nowMs = currentTimeMillis()
        if (replyTo != null) {
            stateMutex.withLock { pendingReplyByClientId[clientMessageId] = replyTo }
        }
        val optimistic = ChatMessage(
            id = clientMessageId,
            clientMessageId = clientMessageId,
            conversationId = conversationId,
            senderId = currentUserId,
            content = content,
            type = type,
            createdAt = "",
            createdAtMillis = nowMs,
            status = MessageStatus.SENDING,
            replyTo = replyTo,
        )
        insertOrUpdateMessage(conversationId, optimistic)

        val sentViaSocket = webSocketClient.send(
            SocketCommand.SendMessage(
                conversationId = conversationId,
                content = content,
                messageType = type.toDto(),
                clientMessageId = clientMessageId,
                replyToMessageId = replyTo?.messageId,
            )
        )
        if (sentViaSocket) {
            return Result.success(optimistic)
        }

        // Fallback to REST endpoint when WebSocket is offline
        return sendMessageViaRest(
            conversationId = conversationId,
            content = content,
            type = type,
            clientMessageId = clientMessageId,
            replyTo = replyTo,
        )
    }

    override suspend fun retryFailedMessage(
        conversationId: String,
        clientMessageId: String,
    ): Result<ChatMessage> {
        val existing = _messagesByConversation.value[conversationId]
            ?.firstOrNull { it.clientMessageId == clientMessageId || it.id == clientMessageId }
            ?: return Result.failure(NoSuchElementException("Message not found"))

        return sendMessage(
            conversationId = conversationId,
            content = existing.content,
            type = existing.type,
            clientMessageId = existing.clientMessageId ?: existing.id,
            replyTo = existing.replyTo,
        )
    }

    override suspend fun editMessage(
        conversationId: String,
        messageId: String,
        newContent: String,
    ): Result<ChatMessage> {
        val trimmed = newContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message content cannot be blank"))
        }

        val previousMessage = stateMutex.withLock {
            val list = _messagesByConversation.value[conversationId].orEmpty()
            val target = list.firstOrNull { it.id == messageId } ?: return@withLock null
            val updated = target.copy(content = trimmed, isEdited = true)
            _messagesByConversation.update {
                it + (conversationId to list.map { msg -> if (msg.id == messageId) updated else msg })
            }
            updateConversationLastMessageLocked(conversationId, messageId, updated)
            target
        } ?: return Result.failure(NoSuchElementException("Message not found"))

        val apiResult = safeApiCall(
            apiCall = {
                httpClient.patch("v1/conversations/$conversationId/messages/$messageId") {
                    contentType(ContentType.Application.Json)
                    setBody(EditMessageRestRequest(content = trimmed))
                }
            },
            onSuccess = { response -> response.body<MessageDto>().toDomain() },
        )

        val err = apiResult.exceptionOrNull()
        return when {
            apiResult.isSuccess -> {
                val confirmed = apiResult.getOrThrow().let { srv ->
                    srv.copy(
                        replyTo = srv.replyTo ?: previousMessage.replyTo,
                        reactions = srv.reactions.ifEmpty { previousMessage.reactions },
                        isEdited = true,
                    )
                }
                applyUpdatedMessage(confirmed)
                Result.success(confirmed)
            }
            err is ApiException.NotFound -> {
                Result.success(previousMessage.copy(content = trimmed, isEdited = true))
            }
            else -> {
                applyUpdatedMessage(previousMessage)
                Result.failure(err ?: IllegalStateException("Failed to edit message"))
            }
        }
    }

    override suspend fun deleteMessage(
        conversationId: String,
        messageId: String,
    ): Result<Unit> {
        val previousMessage = stateMutex.withLock {
            val list = _messagesByConversation.value[conversationId].orEmpty()
            val target = list.firstOrNull { it.id == messageId } ?: return@withLock null
            val deleted = target.copy(isDeleted = true, content = "", reactions = emptyList())
            _messagesByConversation.update {
                it + (conversationId to list.map { msg -> if (msg.id == messageId) deleted else msg })
            }
            updateConversationLastMessageLocked(conversationId, messageId, deleted)
            target
        } ?: return Result.failure(NoSuchElementException("Message not found"))

        val apiResult = safeApiCall(
            apiCall = {
                httpClient.delete("v1/conversations/$conversationId/messages/$messageId")
            },
            onSuccess = { },
        )

        val err = apiResult.exceptionOrNull()
        return when {
            apiResult.isSuccess || err is ApiException.NotFound -> Result.success(Unit)
            else -> {
                applyUpdatedMessage(previousMessage)
                Result.failure(err ?: IllegalStateException("Failed to delete message"))
            }
        }
    }

    override suspend fun toggleReaction(
        conversationId: String,
        messageId: String,
        emoji: String,
    ): Result<Unit> {
        val currentUserId = authStateManager.getUserId().orEmpty()
        val previousMessage = stateMutex.withLock {
            val list = _messagesByConversation.value[conversationId].orEmpty()
            val target = list.firstOrNull { it.id == messageId } ?: return@withLock null
            val nextReactions = toggleUserReaction(target.reactions, emoji, currentUserId)
            val updated = target.copy(reactions = nextReactions)
            _messagesByConversation.update {
                it + (conversationId to list.map { msg -> if (msg.id == messageId) updated else msg })
            }
            target
        } ?: return Result.failure(NoSuchElementException("Message not found"))

        val apiResult = safeApiCall(
            apiCall = {
                httpClient.post("v1/conversations/$conversationId/messages/$messageId/reactions") {
                    contentType(ContentType.Application.Json)
                    setBody(ReactMessageRestRequest(emoji = emoji))
                }
            },
            onSuccess = { },
        )

        val err = apiResult.exceptionOrNull()
        return when {
            apiResult.isSuccess || err is ApiException.NotFound -> Result.success(Unit)
            else -> {
                applyUpdatedMessage(previousMessage)
                Result.failure(err ?: IllegalStateException("Failed to update reaction"))
            }
        }
    }

    private suspend fun sendMessageViaRest(
        conversationId: String,
        content: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview?,
    ): Result<ChatMessage> {
        val result = safeApiCall(
            apiCall = {
                httpClient.post("v1/conversations/$conversationId/messages") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        SendMessageRestRequest(
                            content = content,
                            type = type.toDto(),
                            replyToMessageId = replyTo?.messageId,
                        )
                    )
                }
            },
            onSuccess = { response ->
                response.body<MessageDto>().toDomain(
                    clientMessageId = clientMessageId,
                    status = MessageStatus.SENT,
                ).let { msg ->
                    if (msg.replyTo == null && replyTo != null) msg.copy(replyTo = replyTo) else msg
                }
            },
        )

        result.onSuccess { confirmed ->
            reconcileConfirmedMessage(confirmed, clientMessageId)
        }.onFailure {
            markMessageFailed(conversationId, clientMessageId)
        }
        return result
    }

    override suspend fun uploadChatMedia(
        bytes: ByteArray,
        fileName: String,
    ): Result<String> {
        val contentType = inferImageContentType(fileName, bytes)
        return safeApiCall(
            apiCall = {
                httpClient.submitFormWithBinaryData(
                    url = "v1/media/upload",
                    formData = formData {
                        append(
                            key = "file",
                            value = bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, contentType)
                                append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                            },
                        )
                    },
                )
            },
            onSuccess = { response -> response.body<ChatUploadResponseDto>().url },
        )
    }

    override suspend fun sendTyping(conversationId: String, isTyping: Boolean) {
        webSocketClient.send(
            SocketCommand.Typing(
                conversationId = conversationId,
                isTyping = isTyping,
            )
        )
    }

    override suspend fun markAsRead(conversationId: String, messageId: String): Result<Unit> {
        clearUnreadCountLocally(conversationId)
        val sentViaSocket = webSocketClient.send(
            SocketCommand.MarkAsRead(
                conversationId = conversationId,
                messageId = messageId,
            )
        )
        if (sentViaSocket) {
            return Result.success(Unit)
        }
        return safeApiCall(
            apiCall = {
                httpClient.post("v1/conversations/$conversationId/read") {
                    contentType(ContentType.Application.Json)
                    setBody(MarkAsReadRequest(messageId = messageId))
                }
            },
            onSuccess = { },
        )
    }

    override suspend fun searchUsers(query: String): Result<List<ChatParticipant>> {
        val currentUserId = authStateManager.getUserId()
        return safeApiCall(
            apiCall = {
                httpClient.get("v1/search") {
                    parameter("q", query)
                    parameter("type", "users")
                }
            },
            onSuccess = { response ->
                val users = response.body<ChatSearchResponseDto>().users
                    .map { it.toParticipant() }
                    .filter { it.id != currentUserId }
                cacheParticipants(users)
                users
            },
        )
    }

    override suspend fun getParticipantInfo(userId: String): Result<ChatParticipant> {
        participantMutex.withLock { participantCache[userId] }?.let { return Result.success(it) }
        return safeApiCall(
            apiCall = { httpClient.get("v1/account/$userId") },
            onSuccess = { response ->
                val participant = response.body<ChatAccountResponseDto>().user.toParticipant()
                cacheParticipants(listOf(participant))
                participant
            },
        )
    }

    private suspend fun handleSocketEvent(event: SocketEvent) {
        when (event) {
            is SocketEvent.Connected -> Unit

            is SocketEvent.NewMessage -> {
                val message = event.message.toDomain(
                    clientMessageId = event.clientMessageId,
                    status = MessageStatus.SENT,
                )
                reconcileConfirmedMessage(message, event.clientMessageId)
                setTyping(message.conversationId, message.senderId, isTyping = false)
            }

            is SocketEvent.Typing -> {
                val currentUserId = authStateManager.getUserId()
                if (event.userId != currentUserId) {
                    setTyping(event.conversationId, event.userId, event.isTyping)
                }
            }

            is SocketEvent.ReadReceipt -> {
                val currentUserId = authStateManager.getUserId()
                if (event.userId == currentUserId) {
                    clearUnreadCountLocally(event.conversationId)
                } else {
                    _lastReadByOthers.update { it + (event.conversationId to event.messageId) }
                }
            }

            is SocketEvent.ConversationCreated -> {
                val resolved = resolveConversations(listOf(event.conversation)).first()
                upsertConversation(resolved)
            }

            is SocketEvent.Pong -> Unit

            is SocketEvent.Error -> {
                _socketErrors.tryEmit(SocketErrorEvent(code = event.code, message = event.message))
            }

            is SocketEvent.MessageEdited -> {
                applyUpdatedMessage(event.message.toDomain())
            }

            is SocketEvent.MessageDeleted -> {
                stateMutex.withLock {
                    val list = _messagesByConversation.value[event.conversationId].orEmpty()
                    val updatedList = list.map { msg ->
                        if (msg.id == event.messageId) {
                            val deleted = msg.copy(isDeleted = true, content = "", reactions = emptyList())
                            updateConversationLastMessageLocked(event.conversationId, event.messageId, deleted)
                            deleted
                        } else {
                            msg
                        }
                    }
                    _messagesByConversation.update { it + (event.conversationId to updatedList) }
                }
            }

            is SocketEvent.MessageReactionUpdated -> {
                val mappedReactions = event.reactions.map { it.toDomain() }
                stateMutex.withLock {
                    val list = _messagesByConversation.value[event.conversationId].orEmpty()
                    val updatedList = list.map { msg ->
                        if (msg.id == event.messageId) msg.copy(reactions = mappedReactions) else msg
                    }
                    _messagesByConversation.update { it + (event.conversationId to updatedList) }
                }
            }
        }
    }

    private suspend fun reconcileConfirmedMessage(
        confirmed: ChatMessage,
        clientMessageId: String?,
    ) {
        val currentUserId = authStateManager.getUserId()
        var conversationExists = false

        stateMutex.withLock {
            val pendingReply = clientMessageId?.let { pendingReplyByClientId.remove(it) }
            val effectiveConfirmed = if (confirmed.replyTo == null && pendingReply != null) {
                confirmed.copy(replyTo = pendingReply)
            } else {
                confirmed
            }

            val currentMessages = _messagesByConversation.value[effectiveConfirmed.conversationId].orEmpty()
            val filtered = currentMessages.filterNot { existing ->
                existing.id == effectiveConfirmed.id ||
                    (clientMessageId != null && (existing.id == clientMessageId || existing.clientMessageId == clientMessageId))
            }
            val nextMessages = sortMessagesNewestFirst(listOf(effectiveConfirmed) + filtered)
            _messagesByConversation.update { it + (effectiveConfirmed.conversationId to nextMessages) }

            val currentConversations = _conversations.value
            val index = currentConversations.indexOfFirst { it.id == effectiveConfirmed.conversationId }
            if (index >= 0) {
                conversationExists = true
                val existingConv = currentConversations[index]
                val shouldIncrementUnread = effectiveConfirmed.senderId != currentUserId &&
                    activeConversationId != effectiveConfirmed.conversationId
                val updatedConv = existingConv.copy(
                    lastMessage = effectiveConfirmed,
                    updatedAt = effectiveConfirmed.createdAt.ifBlank { existingConv.updatedAt },
                    updatedAtMillis = maxOf(existingConv.updatedAtMillis, effectiveConfirmed.createdAtMillis),
                    unreadCount = if (shouldIncrementUnread) existingConv.unreadCount + 1 else existingConv.unreadCount,
                )
                val nextConversations = currentConversations.toMutableList().apply {
                    set(index, updatedConv)
                }
                _conversations.value = sortConversations(nextConversations)
            }
        }

        if (!conversationExists) {
            getConversation(confirmed.conversationId)
        }
    }

    private suspend fun applyUpdatedMessage(updated: ChatMessage) {
        stateMutex.withLock {
            val list = _messagesByConversation.value[updated.conversationId].orEmpty()
            _messagesByConversation.update {
                it + (updated.conversationId to list.map { msg -> if (msg.id == updated.id) updated else msg })
            }
            updateConversationLastMessageLocked(updated.conversationId, updated.id, updated)
        }
    }

    private fun updateConversationLastMessageLocked(
        conversationId: String,
        messageId: String,
        updated: ChatMessage,
    ) {
        val current = _conversations.value
        val index = current.indexOfFirst { it.id == conversationId }
        if (index >= 0 && current[index].lastMessage?.id == messageId) {
            val next = current.toMutableList()
            next[index] = current[index].copy(lastMessage = updated)
            _conversations.value = next
        }
    }

    private fun toggleUserReaction(
        reactions: List<MessageReaction>,
        emoji: String,
        userId: String,
    ): List<MessageReaction> {
        if (userId.isBlank()) return reactions
        val existing = reactions.firstOrNull { it.emoji == emoji }
        return if (existing == null) {
            reactions + MessageReaction(emoji = emoji, userIds = listOf(userId))
        } else if (userId in existing.userIds) {
            reactions.mapNotNull { r ->
                if (r.emoji != emoji) r
                else {
                    val remaining = r.userIds.filterNot { it == userId }
                    if (remaining.isEmpty()) null else r.copy(userIds = remaining)
                }
            }
        } else {
            reactions.map { r ->
                if (r.emoji == emoji) r.copy(userIds = r.userIds + userId) else r
            }
        }
    }

    private suspend fun insertOrUpdateMessage(conversationId: String, message: ChatMessage) {
        stateMutex.withLock {
            val current = _messagesByConversation.value[conversationId].orEmpty()
            val filtered = current.filterNot {
                it.id == message.id ||
                    (message.clientMessageId != null && it.clientMessageId == message.clientMessageId)
            }
            _messagesByConversation.update {
                it + (conversationId to sortMessagesNewestFirst(listOf(message) + filtered))
            }
        }
    }

    private suspend fun markMessageFailed(conversationId: String, clientMessageId: String) {
        stateMutex.withLock {
            val current = _messagesByConversation.value[conversationId].orEmpty()
            val updated = current.map { msg ->
                if (msg.id == clientMessageId || msg.clientMessageId == clientMessageId) {
                    msg.copy(status = MessageStatus.FAILED)
                } else {
                    msg
                }
            }
            _messagesByConversation.update { it + (conversationId to updated) }
        }
    }

    private suspend fun upsertConversation(conversation: ChatConversation) {
        stateMutex.withLock {
            val current = _conversations.value.filterNot { it.id == conversation.id }
            _conversations.value = sortConversations(listOf(conversation) + current)
        }
    }

    private suspend fun clearUnreadCountLocally(conversationId: String) {
        stateMutex.withLock {
            val current = _conversations.value
            val updated = current.map { conv ->
                if (conv.id == conversationId && conv.unreadCount > 0) {
                    conv.copy(unreadCount = 0)
                } else {
                    conv
                }
            }
            _conversations.value = updated
        }
    }

    private suspend fun setTyping(conversationId: String, userId: String, isTyping: Boolean) {
        val key = conversationId to userId
        typingExpiryJobs.remove(key)?.cancel()
        if (isTyping) {
            _typingByConversation.update { current ->
                val set = current[conversationId].orEmpty() + userId
                current + (conversationId to set)
            }
            typingExpiryJobs[key] = appScope.launch {
                delay(TYPING_TTL_MS)
                _typingByConversation.update { current ->
                    val nextSet = current[conversationId].orEmpty() - userId
                    if (nextSet.isEmpty()) current - conversationId else current + (conversationId to nextSet)
                }
            }
        } else {
            _typingByConversation.update { current ->
                val nextSet = current[conversationId].orEmpty() - userId
                if (nextSet.isEmpty()) current - conversationId else current + (conversationId to nextSet)
            }
        }
    }

    private suspend fun resolveConversations(dtos: List<ConversationDto>): List<ChatConversation> {
        val currentUserId = authStateManager.getUserId()
        val neededIds = dtos
            .flatMap { it.participantIds }
            .distinct()
            .filter { it != currentUserId }

        val cachedSnapshot = participantMutex.withLock { participantCache.toMap() }
        val missingIds = neededIds.filter { it !in cachedSnapshot }

        if (missingIds.isNotEmpty()) {
            coroutineScope {
                missingIds.map { uid ->
                    async { getParticipantInfo(uid).getOrNull() }
                }.awaitAll()
            }
        }

        val finalCache = participantMutex.withLock { participantCache.toMap() }
        return dtos.map { dto ->
            val participants = dto.participantIds.mapNotNull { finalCache[it] }
            dto.toDomain(participants = participants)
        }
    }

    private suspend fun cacheParticipants(participants: List<ChatParticipant>) {
        if (participants.isEmpty()) return
        participantMutex.withLock {
            participants.forEach { participantCache[it.id] = it }
        }
    }

    private fun mergeMessages(
        existing: List<ChatMessage>,
        incoming: List<ChatMessage>,
        isInitialOrRefresh: Boolean,
    ): List<ChatMessage> {
        val existingById = existing.associateBy { it.id }
        val enrichedIncoming = incoming.map { msg ->
            val prev = existingById[msg.id] ?: return@map msg
            msg.copy(
                replyTo = msg.replyTo ?: prev.replyTo,
                reactions = msg.reactions.ifEmpty { prev.reactions },
                isEdited = msg.isEdited || prev.isEdited,
                content = if (prev.isDeleted) "" else if (prev.isEdited && !msg.isEdited) prev.content else msg.content,
                isDeleted = msg.isDeleted || prev.isDeleted,
            )
        }
        val pendingOrFailed = existing.filter { it.status != MessageStatus.SENT }
        val base = if (isInitialOrRefresh) {
            val incomingIds = enrichedIncoming.mapTo(HashSet()) { it.id }
            val olderExisting = existing.filter { it.status == MessageStatus.SENT && it.id !in incomingIds }
            enrichedIncoming + olderExisting
        } else {
            val existingIds = existing.mapTo(HashSet()) { it.id }
            existing.filter { it.status == MessageStatus.SENT } + enrichedIncoming.filterNot { it.id in existingIds }
        }
        val sentById = LinkedHashMap<String, ChatMessage>(base.size)
        base.forEach { sentById[it.id] = it }
        val pendingFiltered = pendingOrFailed.filterNot { p -> p.id in sentById }
        return sortMessagesNewestFirst(pendingFiltered + sentById.values)
    }

    private fun sortMessagesNewestFirst(messages: List<ChatMessage>): List<ChatMessage> =
        messages.sortedByDescending { it.createdAtMillis }

    private fun sortConversations(conversations: List<ChatConversation>): List<ChatConversation> =
        conversations.sortedByDescending { it.updatedAtMillis }

    private suspend fun clearSessionState() {
        stateMutex.withLock {
            _conversations.value = emptyList()
            _messagesByConversation.value = emptyMap()
            _typingByConversation.value = emptyMap()
            _lastReadByOthers.value = emptyMap()
        }
        participantMutex.withLock {
            participantCache.clear()
        }
        stateMutex.withLock {
            pendingReplyByClientId.clear()
        }
        typingExpiryJobs.values.forEach { it.cancel() }
        typingExpiryJobs.clear()
    }

    private companion object {
        const val TYPING_TTL_MS = 5_000L
    }
}
