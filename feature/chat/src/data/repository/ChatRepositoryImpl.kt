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
import com.ranjan.somiq.chat.data.model.MarkAsReadRequest
import com.ranjan.somiq.chat.data.model.MessageDto
import com.ranjan.somiq.chat.data.model.SendMessageRestRequest
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.data.remote.ChatWebSocketClient
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.domain.model.SocketErrorEvent
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.inferImageContentType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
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

    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    override val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _messagesByConversation = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val _typingByConversation = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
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
    ): Result<ChatMessage> {
        val currentUserId = authStateManager.getUserId().orEmpty()
        val nowMs = currentTimeMillis()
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
        )
        insertOrUpdateMessage(conversationId, optimistic)

        val sentViaSocket = webSocketClient.send(
            SocketCommand.SendMessage(
                conversationId = conversationId,
                content = content,
                messageType = type.toDto(),
                clientMessageId = clientMessageId,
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
        )
    }

    private suspend fun sendMessageViaRest(
        conversationId: String,
        content: String,
        type: MessageType,
        clientMessageId: String,
    ): Result<ChatMessage> {
        val result = safeApiCall(
            apiCall = {
                httpClient.post("v1/conversations/$conversationId/messages") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        SendMessageRestRequest(
                            content = content,
                            type = type.toDto(),
                        )
                    )
                }
            },
            onSuccess = { response ->
                response.body<MessageDto>().toDomain(
                    clientMessageId = clientMessageId,
                    status = MessageStatus.SENT,
                )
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
        }
    }

    private suspend fun reconcileConfirmedMessage(
        confirmed: ChatMessage,
        clientMessageId: String?,
    ) {
        val currentUserId = authStateManager.getUserId()
        var conversationExists = false

        stateMutex.withLock {
            val currentMessages = _messagesByConversation.value[confirmed.conversationId].orEmpty()
            val filtered = currentMessages.filterNot { existing ->
                existing.id == confirmed.id ||
                    (clientMessageId != null && (existing.id == clientMessageId || existing.clientMessageId == clientMessageId))
            }
            val nextMessages = sortMessagesNewestFirst(listOf(confirmed) + filtered)
            _messagesByConversation.update { it + (confirmed.conversationId to nextMessages) }

            val currentConversations = _conversations.value
            val index = currentConversations.indexOfFirst { it.id == confirmed.conversationId }
            if (index >= 0) {
                conversationExists = true
                val existingConv = currentConversations[index]
                val shouldIncrementUnread = confirmed.senderId != currentUserId &&
                    activeConversationId != confirmed.conversationId
                val updatedConv = existingConv.copy(
                    lastMessage = confirmed,
                    updatedAt = confirmed.createdAt.ifBlank { existingConv.updatedAt },
                    updatedAtMillis = maxOf(existingConv.updatedAtMillis, confirmed.createdAtMillis),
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
        val pendingOrFailed = existing.filter { it.status != MessageStatus.SENT }
        val base = if (isInitialOrRefresh) {
            val incomingIds = incoming.mapTo(HashSet()) { it.id }
            val olderExisting = existing.filter { it.status == MessageStatus.SENT && it.id !in incomingIds }
            incoming + olderExisting
        } else {
            val existingIds = existing.mapTo(HashSet()) { it.id }
            existing.filter { it.status == MessageStatus.SENT } + incoming.filterNot { it.id in existingIds }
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
        typingExpiryJobs.values.forEach { it.cancel() }
        typingExpiryJobs.clear()
    }

    private companion object {
        const val TYPING_TTL_MS = 5_000L
    }
}
