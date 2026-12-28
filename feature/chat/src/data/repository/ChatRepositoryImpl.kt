package com.ranjan.somiq.chat.data.repository

import com.ranjan.somiq.chat.data.local.ChatLocalDataSource
import com.ranjan.somiq.chat.data.local.InMemoryChatLocalDataSource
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
import com.ranjan.somiq.core.util.inferMediaContentType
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
    private val localDataSource: ChatLocalDataSource = InMemoryChatLocalDataSource(),
) : ChatRepository {

    private val stateMutex = Mutex()
    private val participantMutex = Mutex()
    private val prefetchMutex = Mutex()

    private val participantCache = mutableMapOf<String, ChatParticipant>()
    private val typingExpiryJobs = mutableMapOf<Pair<String, String>, Job>()
    private val pendingReplyByClientId = mutableMapOf<String, ReplyPreview>()
    private val prefetchedConversationIds = mutableSetOf<String>()

    override val conversations: StateFlow<List<ChatConversation>> =
        localDataSource.observeConversations()
            .stateIn(appScope, SharingStarted.Eagerly, emptyList())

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
            val cached = localDataSource.getCachedParticipants()
            if (cached.isNotEmpty()) {
                participantMutex.withLock { participantCache.putAll(cached) }
            }
        }
        appScope.launch {
            webSocketClient.events.collect { event ->
                handleSocketEvent(event)
            }
        }
        appScope.launch {
            webSocketClient.reconnected.collect {
                flushPendingOutgoingMessages()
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
        localDataSource.observeMessages(conversationId)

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

    override suspend fun findLocalDirectConversation(targetUserId: String): ChatConversation? =
        localDataSource.findDirectConversationWithUser(targetUserId)

    override suspend fun getLocalConversations(): List<ChatConversation> =
        localDataSource.getConversationsSnapshot()

    override suspend fun getLocalConversation(conversationId: String): ChatConversation? =
        localDataSource.getConversation(conversationId)

    override suspend fun getLocalMessages(conversationId: String): List<ChatMessage> =
        localDataSource.getMessagesSnapshot(conversationId)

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
            localDataSource.upsertConversations(
                conversations = resolved,
                replaceFromTopPage = after.isNullOrBlank() || refresh,
            )
            seedAndPrefetchMessages(resolved, prefetch = after.isNullOrBlank() || refresh)
            PaginationResult(data = resolved, nextCursor = dtoPage.nextCursor)
        },
    )

    override suspend fun getConversation(conversationId: String): Result<ChatConversation> = safeApiCall(
        apiCall = { httpClient.get("v1/conversations/$conversationId") },
        onSuccess = { response ->
            val dto = response.body<ConversationDto>()
            val resolved = resolveConversations(listOf(dto)).first()
            localDataSource.upsertConversation(resolved)
            resolved
        },
    )

    override suspend fun createOrGetDirectConversation(targetUserId: String): Result<ChatConversation> {
        localDataSource.findDirectConversationWithUser(targetUserId)?.let { localConv ->
            return Result.success(localConv)
        }
        return safeApiCall(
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
                localDataSource.upsertConversation(resolved)
                resolved
            },
        )
    }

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
            localDataSource.upsertConversation(resolved)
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
            val existingById = localDataSource.getMessagesSnapshot(conversationId).associateBy { it.id }
            val enriched = fetched.map { msg ->
                val prev = existingById[msg.id] ?: return@map msg
                msg.copy(
                    replyTo = msg.replyTo ?: prev.replyTo,
                    reactions = msg.reactions.ifEmpty { prev.reactions },
                    isEdited = msg.isEdited || prev.isEdited,
                    content = if (prev.isDeleted) "" else if (prev.isEdited && !msg.isEdited) prev.content else msg.content,
                    isDeleted = msg.isDeleted || prev.isDeleted,
                )
            }
            localDataSource.upsertMessages(conversationId, enriched)
            PaginationResult(data = enriched, nextCursor = dtoPage.nextCursor)
        },
    )

    override suspend fun stageLocalMediaMessage(
        conversationId: String,
        localUri: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview?,
    ): ChatMessage = upsertOptimisticMessage(
        conversationId = conversationId,
        localDisplayContent = localUri,
        type = type,
        clientMessageId = clientMessageId,
        replyTo = replyTo,
    )

    override suspend fun markLocalMessageFailed(
        conversationId: String,
        clientMessageId: String,
    ) {
        val failed = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.id == clientMessageId || it.clientMessageId == clientMessageId }
            ?.copy(status = MessageStatus.FAILED)
            ?: return
        localDataSource.upsertMessage(failed)
        updateConversationLastMessageIfMatching(conversationId, failed.id, failed)
    }

    override suspend fun cancelLocalMessage(
        conversationId: String,
        clientMessageId: String,
    ) {
        stateMutex.withLock { pendingReplyByClientId.remove(clientMessageId) }
        localDataSource.deleteLocalMessage(conversationId, clientMessageId)
        val existing = localDataSource.getConversation(conversationId) ?: return
        if (existing.lastMessage?.id == clientMessageId || existing.lastMessage?.clientMessageId == clientMessageId) {
            val latestRemaining = localDataSource.getMessagesSnapshot(conversationId).firstOrNull()
            localDataSource.upsertConversation(
                existing.copy(
                    lastMessage = latestRemaining,
                    updatedAt = latestRemaining?.createdAt?.ifBlank { existing.updatedAt } ?: existing.updatedAt,
                    updatedAtMillis = latestRemaining?.createdAtMillis ?: existing.updatedAtMillis,
                )
            )
        }
    }

    override suspend fun sendMessage(
        conversationId: String,
        content: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview?,
    ): Result<ChatMessage> {
        val optimistic = upsertOptimisticMessage(
            conversationId = conversationId,
            localDisplayContent = content,
            type = type,
            clientMessageId = clientMessageId,
            replyTo = replyTo,
            preserveExistingLocalUri = true,
        )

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

    private suspend fun upsertOptimisticMessage(
        conversationId: String,
        localDisplayContent: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview?,
        preserveExistingLocalUri: Boolean = false,
    ): ChatMessage {
        val currentUserId = authStateManager.getUserId().orEmpty()
        val existing = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.id == clientMessageId || it.clientMessageId == clientMessageId }
        val resolvedReply = replyTo ?: existing?.replyTo
        if (resolvedReply != null) {
            stateMutex.withLock { pendingReplyByClientId[clientMessageId] = resolvedReply }
        }
        val effectiveContent = if (
            preserveExistingLocalUri &&
            existing != null &&
            existing.type != MessageType.TEXT &&
            isLocalMediaUri(existing.content)
        ) {
            existing.content
        } else {
            localDisplayContent
        }
        val optimistic = ChatMessage(
            id = clientMessageId,
            clientMessageId = clientMessageId,
            conversationId = conversationId,
            senderId = currentUserId,
            content = effectiveContent,
            type = type,
            createdAt = "",
            createdAtMillis = existing?.createdAtMillis ?: currentTimeMillis(),
            status = MessageStatus.SENDING,
            replyTo = resolvedReply,
        )
        localDataSource.upsertMessage(optimistic)
        updateConversationLastMessage(conversationId, optimistic, incrementUnread = false)
        return optimistic
    }

    private fun isLocalMediaUri(uri: String): Boolean =
        uri.startsWith("file:", ignoreCase = true) || uri.startsWith("content:", ignoreCase = true)

    override suspend fun retryFailedMessage(
        conversationId: String,
        clientMessageId: String,
    ): Result<ChatMessage> {
        val existing = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.clientMessageId == clientMessageId || it.id == clientMessageId }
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

        val previousMessage = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.id == messageId }
            ?: return Result.failure(NoSuchElementException("Message not found"))

        val optimistic = previousMessage.copy(content = trimmed, isEdited = true)
        localDataSource.upsertMessage(optimistic)
        updateConversationLastMessageIfMatching(conversationId, messageId, optimistic)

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
                localDataSource.upsertMessage(confirmed)
                updateConversationLastMessageIfMatching(conversationId, messageId, confirmed)
                Result.success(confirmed)
            }
            err is ApiException.NotFound -> Result.success(optimistic)
            else -> {
                localDataSource.upsertMessage(previousMessage)
                updateConversationLastMessageIfMatching(conversationId, messageId, previousMessage)
                Result.failure(err ?: IllegalStateException("Failed to edit message"))
            }
        }
    }

    override suspend fun deleteMessage(
        conversationId: String,
        messageId: String,
    ): Result<Unit> {
        val previousMessage = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.id == messageId }
            ?: return Result.failure(NoSuchElementException("Message not found"))

        val deleted = previousMessage.copy(isDeleted = true, content = "", reactions = emptyList())
        localDataSource.upsertMessage(deleted)
        updateConversationLastMessageIfMatching(conversationId, messageId, deleted)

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
                localDataSource.upsertMessage(previousMessage)
                updateConversationLastMessageIfMatching(conversationId, messageId, previousMessage)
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
        val previousMessage = localDataSource.getMessagesSnapshot(conversationId)
            .firstOrNull { it.id == messageId }
            ?: return Result.failure(NoSuchElementException("Message not found"))

        val updated = previousMessage.copy(
            reactions = toggleUserReaction(previousMessage.reactions, emoji, currentUserId),
        )
        localDataSource.upsertMessage(updated)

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
                localDataSource.upsertMessage(previousMessage)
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
            val failed = localDataSource.getMessagesSnapshot(conversationId)
                .firstOrNull { it.id == clientMessageId || it.clientMessageId == clientMessageId }
                ?.copy(status = MessageStatus.FAILED)
            if (failed != null) {
                localDataSource.upsertMessage(failed)
                updateConversationLastMessageIfMatching(conversationId, failed.id, failed)
            }
        }
        return result
    }

    private suspend fun flushPendingOutgoingMessages() {
        val pending = localDataSource.getPendingOutgoingMessages()
        pending.forEach { msg ->
            if (msg.status == MessageStatus.FAILED || msg.status == MessageStatus.SENDING) {
                if (msg.type != MessageType.TEXT && isLocalMediaUri(msg.content)) {
                    return@forEach
                }
                val clientId = msg.clientMessageId ?: msg.id
                sendMessage(
                    conversationId = msg.conversationId,
                    content = msg.content,
                    type = msg.type,
                    clientMessageId = clientId,
                    replyTo = msg.replyTo,
                )
            }
        }
    }

    override suspend fun uploadChatMedia(
        bytes: ByteArray,
        fileName: String,
    ): Result<String> {
        val contentType = inferMediaContentType(fileName, bytes)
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
                ) {
                    parameter("type", "chat")
                }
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
        localDataSource.clearUnreadCount(conversationId)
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
        val remoteResult = safeApiCall(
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
        if (remoteResult.isSuccess) return remoteResult

        // Offline fallback: search locally cached participants
        val localMatches = localDataSource.searchCachedParticipants(query)
            .filter { it.id != currentUserId }
        return if (localMatches.isNotEmpty()) Result.success(localMatches) else remoteResult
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
                    localDataSource.clearUnreadCount(event.conversationId)
                } else {
                    _lastReadByOthers.update { it + (event.conversationId to event.messageId) }
                }
            }

            is SocketEvent.ConversationCreated -> {
                val resolved = resolveConversations(listOf(event.conversation)).first()
                localDataSource.upsertConversation(resolved)
            }

            is SocketEvent.Pong -> Unit

            is SocketEvent.Error -> {
                _socketErrors.tryEmit(SocketErrorEvent(code = event.code, message = event.message))
            }

            is SocketEvent.MessageEdited -> {
                val updated = event.message.toDomain()
                localDataSource.upsertMessage(updated)
                updateConversationLastMessageIfMatching(updated.conversationId, updated.id, updated)
            }

            is SocketEvent.MessageDeleted -> {
                val existing = localDataSource.getMessagesSnapshot(event.conversationId)
                    .firstOrNull { it.id == event.messageId }
                if (existing != null) {
                    val deleted = existing.copy(isDeleted = true, content = "", reactions = emptyList())
                    localDataSource.upsertMessage(deleted)
                    updateConversationLastMessageIfMatching(event.conversationId, event.messageId, deleted)
                }
            }

            is SocketEvent.MessageReactionUpdated -> {
                val existing = localDataSource.getMessagesSnapshot(event.conversationId)
                    .firstOrNull { it.id == event.messageId }
                if (existing != null) {
                    localDataSource.upsertMessage(
                        existing.copy(reactions = event.reactions.map { it.toDomain() })
                    )
                }
            }
        }
    }

    private suspend fun reconcileConfirmedMessage(
        confirmed: ChatMessage,
        clientMessageId: String?,
    ) {
        val currentUserId = authStateManager.getUserId()
        val pendingReply = clientMessageId?.let {
            stateMutex.withLock { pendingReplyByClientId.remove(it) }
        }
        val effectiveConfirmed = if (confirmed.replyTo == null && pendingReply != null) {
            confirmed.copy(replyTo = pendingReply)
        } else {
            confirmed
        }

        val keyToReplace = clientMessageId ?: effectiveConfirmed.id
        localDataSource.replaceOptimisticMessage(keyToReplace, effectiveConfirmed)

        val shouldIncrementUnread = effectiveConfirmed.senderId != currentUserId &&
            activeConversationId != effectiveConfirmed.conversationId
        val updatedExisting = updateConversationLastMessage(
            conversationId = effectiveConfirmed.conversationId,
            message = effectiveConfirmed,
            incrementUnread = shouldIncrementUnread,
        )
        if (!updatedExisting) {
            getConversation(effectiveConfirmed.conversationId)
        }
    }

    private suspend fun updateConversationLastMessage(
        conversationId: String,
        message: ChatMessage,
        incrementUnread: Boolean,
    ): Boolean {
        val existing = localDataSource.getConversation(conversationId) ?: return false
        val updated = existing.copy(
            lastMessage = message,
            updatedAt = message.createdAt.ifBlank { existing.updatedAt },
            updatedAtMillis = maxOf(existing.updatedAtMillis, message.createdAtMillis),
            unreadCount = if (incrementUnread) existing.unreadCount + 1 else existing.unreadCount,
        )
        localDataSource.upsertConversation(updated)
        return true
    }

    private suspend fun updateConversationLastMessageIfMatching(
        conversationId: String,
        messageId: String,
        updatedMessage: ChatMessage,
    ) {
        val existing = localDataSource.getConversation(conversationId) ?: return
        if (existing.lastMessage?.id == messageId || existing.lastMessage?.clientMessageId == messageId) {
            localDataSource.upsertConversation(existing.copy(lastMessage = updatedMessage))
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
        localDataSource.upsertParticipants(participants)
    }

    private suspend fun seedAndPrefetchMessages(
        conversations: List<ChatConversation>,
        prefetch: Boolean,
    ) {
        val toPrefetch = mutableListOf<String>()
        for (conv in conversations.take(PREFETCH_CONVERSATION_LIMIT)) {
            val hasCachedMessages = localDataSource.getMessagesSnapshot(conv.id).isNotEmpty()
            if (!hasCachedMessages) {
                conv.lastMessage?.let { localDataSource.upsertMessage(it) }
                if (prefetch) {
                    val shouldPrefetch = prefetchMutex.withLock { prefetchedConversationIds.add(conv.id) }
                    if (shouldPrefetch) {
                        toPrefetch.add(conv.id)
                    }
                }
            }
        }
        if (toPrefetch.isNotEmpty()) {
            appScope.launch {
                for (convId in toPrefetch) {
                    getMessages(conversationId = convId, limit = PREFETCH_MESSAGE_LIMIT, after = null, refresh = true)
                }
            }
        }
    }

    private suspend fun clearSessionState() {
        localDataSource.clearAll()
        _typingByConversation.value = emptyMap()
        _lastReadByOthers.value = emptyMap()
        participantMutex.withLock {
            participantCache.clear()
        }
        stateMutex.withLock {
            pendingReplyByClientId.clear()
        }
        prefetchMutex.withLock {
            prefetchedConversationIds.clear()
        }
        typingExpiryJobs.values.forEach { it.cancel() }
        typingExpiryJobs.clear()
    }

    private companion object {
        const val TYPING_TTL_MS = 5_000L
        const val PREFETCH_CONVERSATION_LIMIT = 5
        const val PREFETCH_MESSAGE_LIMIT = 20
    }
}
