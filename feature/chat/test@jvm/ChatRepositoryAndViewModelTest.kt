package com.ranjan.somiq.chat

import com.ranjan.somiq.chat.data.local.InMemoryChatLocalDataSource
import com.ranjan.somiq.chat.data.model.ConversationDto
import com.ranjan.somiq.chat.data.model.ConversationTypeDto
import com.ranjan.somiq.chat.data.model.MessageDto
import com.ranjan.somiq.chat.data.model.MessageTypeDto
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.data.remote.ChatWebSocketClient
import com.ranjan.somiq.chat.data.repository.ChatRepositoryImpl
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.domain.usecase.ChatRealtimeUseCase
import com.ranjan.somiq.chat.domain.usecase.CreateConversationUseCase
import com.ranjan.somiq.chat.domain.usecase.DeleteMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.EditMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.GetConversationsUseCase
import com.ranjan.somiq.chat.domain.usecase.GetMessagesUseCase
import com.ranjan.somiq.chat.domain.usecase.MarkAsReadUseCase
import com.ranjan.somiq.chat.domain.usecase.SearchChatUsersUseCase
import com.ranjan.somiq.chat.domain.usecase.SendMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.ToggleReactionUseCase
import com.ranjan.somiq.chat.domain.usecase.UploadChatMediaUseCase
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.chat.ui.conversation.ConversationContract
import com.ranjan.somiq.chat.ui.conversation.ConversationViewModel
import com.ranjan.somiq.chat.ui.newchat.NewChatContract
import com.ranjan.somiq.chat.ui.newchat.NewChatViewModel
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.network.provideNonAuthHttpClient
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ChatRepositoryAndViewModelTest {

    private class FakeAuthStateManager(initialUserId: String? = "user-1") : AuthStateManager {
        private val _userId = MutableStateFlow(initialUserId)
        override val userId: Flow<String?> = _userId
        override suspend fun setUserId(userId: String) {
            _userId.value = userId
        }
        override suspend fun clearUserId() {
            _userId.value = null
        }
    }

    private class FakeWebSocketClient : ChatWebSocketClient {
        private val _connectionState = MutableStateFlow(SocketConnectionState.CONNECTED)
        override val connectionState: StateFlow<SocketConnectionState> = _connectionState.asStateFlow()

        fun setConnectionState(state: SocketConnectionState) {
            _connectionState.value = state
        }

        private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 64)
        override val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

        private val _reconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        override val reconnected: SharedFlow<Unit> = _reconnected.asSharedFlow()

        var socketOnline: Boolean = true
        val sentCommands = mutableListOf<SocketCommand>()

        override fun start() = Unit

        override suspend fun connectNow() {
            _connectionState.value = SocketConnectionState.CONNECTED
        }

        override suspend fun send(command: SocketCommand): Boolean {
            if (!socketOnline) return false
            sentCommands.add(command)
            return true
        }

        fun emitEvent(event: SocketEvent) {
            _events.tryEmit(event)
        }
    }

    private class FakeMediaPicker(
        private val multiMedia: List<String> = emptyList(),
    ) : MediaPicker {
        override suspend fun pickMedia(type: MediaType): String? = multiMedia.firstOrNull()
        override suspend fun pickMultipleMedia(maxCount: Int): List<String> = multiMedia.take(maxCount)
    }

    private data class StubHttpRequest(val method: String, val path: String, val body: String)
    private data class StubHttpResponse(val status: Int, val reason: String, val body: String)

    private fun withStubHttpServer(
        handler: (StubHttpRequest) -> StubHttpResponse,
        block: suspend (baseUrl: Url, requests: MutableList<StubHttpRequest>) -> Unit,
    ) = runBlocking {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val recorded = mutableListOf<StubHttpRequest>()
        val worker = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                socket.use { client ->
                    val input = BufferedInputStream(client.getInputStream())
                    val headerBytes = ArrayList<Byte>(512)
                    while (true) {
                        val b = input.read()
                        if (b == -1) break
                        headerBytes.add(b.toByte())
                        val n = headerBytes.size
                        if (n >= 4 &&
                            headerBytes[n - 4] == '\r'.code.toByte() &&
                            headerBytes[n - 3] == '\n'.code.toByte() &&
                            headerBytes[n - 2] == '\r'.code.toByte() &&
                            headerBytes[n - 1] == '\n'.code.toByte()
                        ) {
                            break
                        }
                    }
                    val lines = headerBytes.toByteArray().decodeToString().split("\r\n").filter { it.isNotEmpty() }
                    if (lines.isEmpty()) return@use
                    val parts = lines.first().split(" ")
                    var contentLength = 0
                    lines.drop(1).forEach { line ->
                        if (line.lowercase().startsWith("content-length:")) {
                            contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    val bodyBuf = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val r = input.read(bodyBuf, readTotal, contentLength - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    val req = StubHttpRequest(
                        method = parts.getOrElse(0) { "" },
                        path = parts.getOrElse(1) { "" },
                        body = bodyBuf.copyOf(readTotal).decodeToString(),
                    )
                    synchronized(recorded) { recorded.add(req) }
                    val res = handler(req)
                    val resBytes = res.body.encodeToByteArray()
                    val http = buildString {
                        append("HTTP/1.1 ${res.status} ${res.reason}\r\n")
                        append("Content-Type: application/json\r\n")
                        append("Content-Length: ${resBytes.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    client.getOutputStream().apply {
                        write(http.encodeToByteArray())
                        write(resBytes)
                        flush()
                    }
                }
            }
        }
        try {
            block(Url("http://127.0.0.1:${server.localPort}"), recorded)
        } finally {
            server.close()
            worker.join(1_000)
        }
    }

    @Test
    fun `repository sends optimistic message via websocket, reconciles echo, and falls back to REST when offline`(): Unit =
        withStubHttpServer(
            handler = { req ->
                when {
                    req.method == "GET" && req.path.startsWith("/v1/conversations?") -> StubHttpResponse(
                        200, "OK",
                        """
                        {
                          "data": [
                            {
                              "id": "conv-1",
                              "type": "DIRECT",
                              "title": null,
                              "createdAt": "2026-12-12T03:00:00Z",
                              "updatedAt": "2026-12-12T03:05:00Z",
                              "participantIds": ["user-1", "user-2"],
                              "lastMessage": null,
                              "unreadCount": 2
                            }
                          ],
                          "nextCursor": null
                        }
                        """.trimIndent()
                    )
                    req.method == "GET" && req.path == "/v1/account/user-2" -> StubHttpResponse(
                        200, "OK",
                        """{"user":{"userId":"user-2","name":"Maya","username":"maya","profilePictureUrl":null}}"""
                    )
                    req.method == "POST" && req.path == "/v1/conversations/conv-1/messages" -> StubHttpResponse(
                        201, "Created",
                        """{"id":"srv-msg-2","conversationId":"conv-1","senderId":"user-1","content":"Fallback msg","type":"TEXT","createdAt":"2026-12-12T03:07:00Z"}"""
                    )
                    else -> StubHttpResponse(404, "Not Found", """{"message":"not found"}""")
                }
            }
        ) { baseUrl, requests ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient()
            val auth = FakeAuthStateManager("user-1")
            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope)

            try {
                val convPage = repo.getConversations(limit = 20, refresh = true).getOrThrow()
                assertEquals(1, convPage.data.size)
                assertEquals("Maya", convPage.data.first().displayTitle("user-1"))

                // 1. Send via WebSocket -> optimistic SENDING message created immediately
                val optResult = repo.sendMessage("conv-1", "Hello WS", MessageType.TEXT, "tmp-1")
                assertTrue(optResult.isSuccess)
                assertEquals(MessageStatus.SENDING, repo.observeMessages("conv-1").first().first().status)
                assertIs<SocketCommand.SendMessage>(ws.sentCommands.last())

                // 2. Echo arrives from server -> reconciles optimistic entry with server ID and SENT status
                ws.emitEvent(
                    SocketEvent.NewMessage(
                        message = MessageDto(
                            id = "srv-msg-1",
                            conversationId = "conv-1",
                            senderId = "user-1",
                            content = "Hello WS",
                            type = MessageTypeDto.TEXT,
                            createdAt = "2026-12-12T03:06:00Z",
                        ),
                        clientMessageId = "tmp-1",
                    )
                )
                withTimeout(2_000) {
                    while (repo.observeMessages("conv-1").first().firstOrNull()?.id != "srv-msg-1") {
                        delay(20)
                    }
                }
                val reconciled = repo.observeMessages("conv-1").first()
                assertEquals(1, reconciled.size)
                assertEquals(MessageStatus.SENT, reconciled.first().status)
                assertEquals("srv-msg-1", repo.conversations.value.first().lastMessage?.id)

                // 3. Typing and read receipt events update reactive state
                ws.emitEvent(SocketEvent.Typing(userId = "user-2", conversationId = "conv-1", isTyping = true))
                withTimeout(2_000) {
                    while ("user-2" !in repo.observeTypingUsers("conv-1").first()) {
                        delay(20)
                    }
                }
                ws.emitEvent(SocketEvent.ReadReceipt(userId = "user-1", conversationId = "conv-1", messageId = "srv-msg-1"))
                withTimeout(2_000) {
                    while (repo.conversations.value.first().unreadCount != 0) {
                        delay(20)
                    }
                }

                // 4. New conversation created event
                ws.emitEvent(
                    SocketEvent.ConversationCreated(
                        ConversationDto(
                            id = "conv-2",
                            type = ConversationTypeDto.GROUP,
                            title = "Design",
                            createdAt = "2026-12-12T03:08:00Z",
                            updatedAt = "2026-12-12T03:08:00Z",
                            participantIds = listOf("user-1", "user-2"),
                        )
                    )
                )
                withTimeout(2_000) {
                    while (repo.conversations.value.size < 2) {
                        delay(20)
                    }
                }

                // 5. Socket offline -> REST fallback sends message and reconciles
                ws.socketOnline = false
                val restSent = repo.sendMessage("conv-1", "Fallback msg", MessageType.TEXT, "tmp-2").getOrThrow()
                assertEquals("srv-msg-2", restSent.id)
                assertEquals(MessageStatus.SENT, restSent.status)
                assertTrue(requests.any { it.method == "POST" && it.path == "/v1/conversations/conv-1/messages" })
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }

    @Test
    fun `ConversationViewModel resolves direct conversation, sends message, and marks incoming read`(): Unit =
        withStubHttpServer(
            handler = { req ->
                when {
                    req.method == "POST" && req.path == "/v1/conversations" -> StubHttpResponse(
                        201, "Created",
                        """
                        {
                          "id": "conv-dm",
                          "type": "DIRECT",
                          "title": null,
                          "createdAt": "2026-12-12T03:00:00Z",
                          "updatedAt": "2026-12-12T03:05:00Z",
                          "participantIds": ["user-1", "user-2"],
                          "lastMessage": null,
                          "unreadCount": 1
                        }
                        """.trimIndent()
                    )
                    req.method == "GET" && req.path == "/v1/account/user-2" -> StubHttpResponse(
                        200, "OK",
                        """{"user":{"userId":"user-2","name":"Alex","username":"alex","profilePictureUrl":null}}"""
                    )
                    req.method == "GET" && req.path.startsWith("/v1/conversations/conv-dm/messages") -> StubHttpResponse(
                        200, "OK",
                        """
                        {
                          "data": [
                            {
                              "id": "m-in-1",
                              "conversationId": "conv-dm",
                              "senderId": "user-2",
                              "content": "Welcome!",
                              "type": "TEXT",
                              "createdAt": "2026-12-12T03:05:00Z"
                            }
                          ],
                          "nextCursor": null
                        }
                        """.trimIndent()
                    )
                    else -> StubHttpResponse(404, "Not Found", """{"message":"not found"}""")
                }
            }
        ) { baseUrl, _ ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient()
            val auth = FakeAuthStateManager("user-1")
            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope)

            try {
                val vm = ConversationViewModel(
                    initialConversationId = null,
                    targetUserId = "user-2",
                    initialTitle = "Alex",
                    chatRealtimeUseCase = ChatRealtimeUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getMessagesUseCase = GetMessagesUseCase(repo),
                    sendMessageUseCase = SendMessageUseCase(repo),
                    editMessageUseCase = EditMessageUseCase(repo),
                    deleteMessageUseCase = DeleteMessageUseCase(repo),
                    toggleReactionUseCase = ToggleReactionUseCase(repo),
                    markAsReadUseCase = MarkAsReadUseCase(repo),
                    uploadChatMediaUseCase = UploadChatMediaUseCase(repo),
                    authStateManager = auth,
                    mediaPicker = FakeMediaPicker(),
                )

                withTimeout(3_000) {
                    while (vm.uiState.value.messages.isEmpty()) {
                        delay(20)
                    }
                }
                assertEquals("conv-dm", vm.uiState.value.conversationId)
                val incomingMsg = vm.uiState.value.messages.first()
                assertEquals("m-in-1", incomingMsg.id)

                // Should automatically send mark_as_read for latest incoming message
                withTimeout(2_000) {
                    while (ws.sentCommands.none { it is SocketCommand.MarkAsRead }) {
                        delay(20)
                    }
                }
                val markReadCmd = ws.sentCommands.filterIsInstance<SocketCommand.MarkAsRead>().last()
                assertEquals("m-in-1", markReadCmd.messageId)

                // Reply/tag incoming message and send
                vm.handleIntent(ConversationContract.Intent.StartReply(incomingMsg))
                withTimeout(2_000) {
                    while (vm.uiState.value.replyingTo?.id != "m-in-1") {
                        delay(10)
                    }
                }
                assertEquals("m-in-1", vm.uiState.value.replyingTo?.id)

                vm.handleIntent(ConversationContract.Intent.MessageTextChange("Hey Alex"))
                vm.handleIntent(ConversationContract.Intent.SendMessage)
                withTimeout(2_000) {
                    while (
                        ws.sentCommands.none { it is SocketCommand.SendMessage } ||
                        vm.uiState.value.messageText.isNotEmpty() ||
                        vm.uiState.value.replyingTo != null
                    ) {
                        delay(20)
                    }
                }
                assertEquals("", vm.uiState.value.messageText)
                assertEquals(null, vm.uiState.value.replyingTo)
                val sendCmd = ws.sentCommands.filterIsInstance<SocketCommand.SendMessage>().last()
                assertEquals("Hey Alex", sendCmd.content)
                assertEquals("m-in-1", sendCmd.replyToMessageId)

                // Reconcile echo from server -> keeps replyTo preview
                ws.emitEvent(
                    SocketEvent.NewMessage(
                        message = MessageDto(
                            id = "m-out-1",
                            conversationId = "conv-dm",
                            senderId = "user-1",
                            content = "Hey Alex",
                            type = MessageTypeDto.TEXT,
                            createdAt = "2026-12-12T03:06:00Z",
                        ),
                        clientMessageId = sendCmd.clientMessageId,
                    )
                )
                withTimeout(2_000) {
                    while (vm.uiState.value.messages.firstOrNull()?.id != "m-out-1") {
                        delay(20)
                    }
                }
                val ownSent = vm.uiState.value.messages.first()
                assertEquals("m-in-1", ownSent.replyTo?.messageId)

                // Reaction toggle on message
                vm.handleIntent(ConversationContract.Intent.ToggleReaction("m-in-1", "❤️"))
                withTimeout(2_000) {
                    while (vm.uiState.value.messages.first { it.id == "m-in-1" }.reactions.isEmpty()) {
                        delay(20)
                    }
                }
                assertEquals("❤️", vm.uiState.value.messages.first { it.id == "m-in-1" }.reactions.first().emoji)

                // Edit own message
                vm.handleIntent(ConversationContract.Intent.StartEdit(ownSent))
                withTimeout(2_000) {
                    while (vm.uiState.value.messageText != "Hey Alex") {
                        delay(10)
                    }
                }
                assertEquals("Hey Alex", vm.uiState.value.messageText)
                vm.handleIntent(ConversationContract.Intent.MessageTextChange("Hey Alex!"))
                vm.handleIntent(ConversationContract.Intent.SendMessage)
                withTimeout(2_000) {
                    while (!vm.uiState.value.messages.first { it.id == "m-out-1" }.isEdited) {
                        delay(20)
                    }
                }
                assertEquals("Hey Alex!", vm.uiState.value.messages.first { it.id == "m-out-1" }.content)

                // Delete own message
                val editedMsg = vm.uiState.value.messages.first { it.id == "m-out-1" }
                vm.handleIntent(ConversationContract.Intent.DeleteMessage(editedMsg))
                withTimeout(2_000) {
                    while (!vm.uiState.value.messages.first { it.id == "m-out-1" }.isDeleted) {
                        delay(20)
                    }
                }
                assertEquals("", vm.uiState.value.messages.first { it.id == "m-out-1" }.content)
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }

    @Test
    fun `NewChatViewModel searches users and opens direct or group conversations`(): Unit =
        withStubHttpServer(
            handler = { req ->
                when {
                    req.method == "GET" && req.path.startsWith("/v1/search") -> StubHttpResponse(
                        200, "OK",
                        """{"users":[{"userId":"user-2","name":"Alex","username":"alex","profilePictureUrl":null}]}"""
                    )
                    req.method == "POST" && req.path == "/v1/conversations" -> StubHttpResponse(
                        201, "Created",
                        """
                        {
                          "id": "conv-new",
                          "type": "DIRECT",
                          "title": null,
                          "createdAt": "2026-12-12T03:00:00Z",
                          "participantIds": ["user-1", "user-2"]
                        }
                        """.trimIndent()
                    )
                    req.method == "GET" && req.path == "/v1/account/user-2" -> StubHttpResponse(
                        200, "OK",
                        """{"user":{"userId":"user-2","name":"Alex","username":"alex","profilePictureUrl":null}}"""
                    )
                    else -> StubHttpResponse(404, "Not Found", """{"message":"not found"}""")
                }
            }
        ) { baseUrl, _ ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient()
            val auth = FakeAuthStateManager("user-1")
            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope)

            try {
                val vm = NewChatViewModel(
                    searchChatUsersUseCase = SearchChatUsersUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    authStateManager = auth,
                )

                vm.handleIntent(NewChatContract.Intent.OnQueryChange("alex"))
                withTimeout(3_000) {
                    while (vm.uiState.value.users.isEmpty()) {
                        delay(30)
                    }
                }
                val alex = vm.uiState.value.users.first()
                assertEquals("Alex", alex.name)

                vm.handleIntent(NewChatContract.Intent.OnUserClick(alex))
                val effect = withTimeout(2_000) { vm.effect.first() }
                assertIs<NewChatContract.Effect.NavigateToConversation>(effect)
                assertEquals("conv-new", effect.conversationId)

                // ChatListViewModel also sees the created conversation in reactive list
                val listVm = ChatListViewModel(GetConversationsUseCase(repo), ChatRealtimeUseCase(repo), auth)
                withTimeout(2_000) {
                    while (listVm.uiState.value.conversations.isEmpty()) {
                        delay(20)
                    }
                }
                assertEquals("conv-new", listVm.uiState.value.conversations.first().id)
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }

    @Test
    fun `offline-first loads cached conversations and messages immediately even when API fails`(): Unit =
        withStubHttpServer(
            handler = { StubHttpResponse(500, "Internal Server Error", """{"message":"offline"}""") }
        ) { baseUrl, _ ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient().apply { socketOnline = false }
            val auth = FakeAuthStateManager("user-1")
            val local = InMemoryChatLocalDataSource()
            local.upsertConversation(
                ChatConversation(
                    id = "cached-conv",
                    type = ConversationType.DIRECT,
                    createdAt = "2026-12-26T10:00:00Z",
                    updatedAt = "2026-12-26T10:00:00Z",
                    updatedAtMillis = 1_000L,
                    participantIds = listOf("user-1", "user-2"),
                    participants = listOf(ChatParticipant("user-2", "Cached User", "cached")),
                )
            )
            local.upsertMessage(
                ChatMessage(
                    id = "cached-msg",
                    conversationId = "cached-conv",
                    senderId = "user-2",
                    content = "Cached offline message",
                    type = MessageType.TEXT,
                    createdAt = "2026-12-26T10:00:00Z",
                    createdAtMillis = 1_000L,
                )
            )

            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope, local)
            try {
                val listVm = ChatListViewModel(GetConversationsUseCase(repo), ChatRealtimeUseCase(repo), auth)
                withTimeout(2_000) {
                    while (listVm.uiState.value.conversations.isEmpty() || listVm.uiState.value.isLoading) {
                        delay(20)
                    }
                }
                assertEquals(1, listVm.uiState.value.conversations.size)
                assertEquals(null, listVm.uiState.value.error)

                val convVm = ConversationViewModel(
                    initialConversationId = null,
                    targetUserId = "user-2",
                    initialTitle = null,
                    chatRealtimeUseCase = ChatRealtimeUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getMessagesUseCase = GetMessagesUseCase(repo),
                    sendMessageUseCase = SendMessageUseCase(repo),
                    editMessageUseCase = EditMessageUseCase(repo),
                    deleteMessageUseCase = DeleteMessageUseCase(repo),
                    toggleReactionUseCase = ToggleReactionUseCase(repo),
                    markAsReadUseCase = MarkAsReadUseCase(repo),
                    uploadChatMediaUseCase = UploadChatMediaUseCase(repo),
                    authStateManager = auth,
                    mediaPicker = FakeMediaPicker(),
                )
                withTimeout(2_000) {
                    while (convVm.uiState.value.messages.isEmpty() || convVm.uiState.value.isLoading) {
                        delay(20)
                    }
                }
                assertEquals("cached-conv", convVm.uiState.value.conversationId)
                assertEquals("Cached offline message", convVm.uiState.value.messages.first().content)
                assertEquals(null, convVm.uiState.value.error)

                // Reconnecting with only conversation lastMessage cached shows it immediately
                ws.setConnectionState(SocketConnectionState.RECONNECTING)
                local.upsertConversation(
                    ChatConversation(
                        id = "cached-conv-last-only",
                        type = ConversationType.DIRECT,
                        createdAt = "2026-12-26T11:00:00Z",
                        updatedAt = "2026-12-26T11:00:00Z",
                        updatedAtMillis = 2_000L,
                        participantIds = listOf("user-1", "user-3"),
                        participants = listOf(ChatParticipant("user-3", "Sam", "sam")),
                        lastMessage = ChatMessage(
                            id = "last-msg-3",
                            conversationId = "cached-conv-last-only",
                            senderId = "user-3",
                            content = "Last cached ping",
                            type = MessageType.TEXT,
                            createdAt = "2026-12-26T11:00:00Z",
                            createdAtMillis = 2_000L,
                        ),
                    )
                )
                val lastOnlyVm = ConversationViewModel(
                    initialConversationId = "cached-conv-last-only",
                    targetUserId = "user-3",
                    initialTitle = "Sam",
                    chatRealtimeUseCase = ChatRealtimeUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getMessagesUseCase = GetMessagesUseCase(repo),
                    sendMessageUseCase = SendMessageUseCase(repo),
                    editMessageUseCase = EditMessageUseCase(repo),
                    deleteMessageUseCase = DeleteMessageUseCase(repo),
                    toggleReactionUseCase = ToggleReactionUseCase(repo),
                    markAsReadUseCase = MarkAsReadUseCase(repo),
                    uploadChatMediaUseCase = UploadChatMediaUseCase(repo),
                    authStateManager = auth,
                    mediaPicker = FakeMediaPicker(),
                )
                withTimeout(2_000) {
                    while (lastOnlyVm.uiState.value.messages.isEmpty()) {
                        delay(20)
                    }
                }
                assertEquals(SocketConnectionState.RECONNECTING, lastOnlyVm.uiState.value.connectionState)
                assertEquals("Last cached ping", lastOnlyVm.uiState.value.messages.first().content)
                assertEquals(false, lastOnlyVm.uiState.value.isLoading)
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }

    @Test
    fun `ConversationViewModel stages selected image and video immediately then uploads or retries`(): Unit {
        val imgFile = java.io.File.createTempFile("somiq_test_img", ".png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            deleteOnExit()
        }
        val vidFile = java.io.File.createTempFile("somiq_test_vid", ".mp4").apply {
            writeBytes(
                byteArrayOf(
                    0x00, 0x00, 0x00, 0x18,
                    'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
                    'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
                )
            )
            deleteOnExit()
        }
        var failUploads = true

        withStubHttpServer(
            handler = { req ->
                when {
                    req.method == "POST" && req.path.startsWith("/v1/media/upload") -> {
                        if (failUploads) {
                            StubHttpResponse(503, "Service Unavailable", """{"message":"upload failed"}""")
                        } else {
                            Thread.sleep(60)
                            val url = if (req.body.contains("chat_") && req.body.contains(".mp4")) {
                                "/uploads/u1/chat/clip.mp4"
                            } else {
                                "/uploads/u1/chat/photo.png"
                            }
                            StubHttpResponse(201, "Created", """{"url":"$url"}""")
                        }
                    }
                    else -> StubHttpResponse(404, "Not Found", """{"message":"not found"}""")
                }
            }
        ) { baseUrl, _ ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient()
            val auth = FakeAuthStateManager("user-1")
            val local = InMemoryChatLocalDataSource()
            local.upsertConversation(
                ChatConversation(
                    id = "conv-media",
                    type = ConversationType.DIRECT,
                    createdAt = "2026-12-26T10:00:00Z",
                    updatedAt = "2026-12-26T10:00:00Z",
                    updatedAtMillis = 1_000L,
                    participantIds = listOf("user-1", "user-2"),
                    participants = listOf(ChatParticipant("user-2", "Alex", "alex")),
                )
            )
            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope, local)
            val imgUri = imgFile.toURI().toString()
            val vidUri = vidFile.toURI().toString()

            try {
                val vm = ConversationViewModel(
                    initialConversationId = "conv-media",
                    targetUserId = "user-2",
                    initialTitle = "Alex",
                    chatRealtimeUseCase = ChatRealtimeUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getMessagesUseCase = GetMessagesUseCase(repo),
                    sendMessageUseCase = SendMessageUseCase(repo),
                    editMessageUseCase = EditMessageUseCase(repo),
                    deleteMessageUseCase = DeleteMessageUseCase(repo),
                    toggleReactionUseCase = ToggleReactionUseCase(repo),
                    markAsReadUseCase = MarkAsReadUseCase(repo),
                    uploadChatMediaUseCase = UploadChatMediaUseCase(repo),
                    authStateManager = auth,
                    mediaPicker = FakeMediaPicker(listOf(imgUri, vidUri)),
                )

                vm.handleIntent(ConversationContract.Intent.AttachImage)

                // Both media items are staged immediately as bubbles with local URIs and mark FAILED when upload fails
                withTimeout(2_000) {
                    while (vm.uiState.value.messages.count { it.status == MessageStatus.FAILED } < 2) {
                        delay(20)
                    }
                }
                val failedMsgs = vm.uiState.value.messages
                assertEquals(2, failedMsgs.size)
                assertTrue(failedMsgs.any { it.type == MessageType.IMAGE && it.content == imgUri })
                assertTrue(failedMsgs.any { it.type == MessageType.VIDEO && it.content == vidUri })
                assertTrue(ws.sentCommands.none { it is SocketCommand.SendMessage })

                // Retrying when upload succeeds sends both via WebSocket with IMAGE and VIDEO types
                failUploads = false
                failedMsgs.forEach { msg ->
                    vm.handleIntent(ConversationContract.Intent.RetryMessage(msg.clientMessageId ?: msg.id))
                }
                withTimeout(2_000) {
                    while (ws.sentCommands.filterIsInstance<SocketCommand.SendMessage>().size < 2) {
                        delay(20)
                    }
                }
                val sentTypes = ws.sentCommands.filterIsInstance<SocketCommand.SendMessage>().map { it.messageType }.toSet()
                assertEquals(setOf(MessageTypeDto.IMAGE, MessageTypeDto.VIDEO), sentTypes)
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }
    }

    @Test
    fun `ConversationViewModel cancels ongoing media upload and removes pending bubble`(): Unit {
        val imgFile = java.io.File.createTempFile("somiq_cancel_img", ".png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            deleteOnExit()
        }

        withStubHttpServer(
            handler = { req ->
                when {
                    req.method == "POST" && req.path.startsWith("/v1/media/upload") -> {
                        Thread.sleep(600)
                        StubHttpResponse(201, "Created", """{"url":"/uploads/u1/chat/cancelled.png"}""")
                    }
                    else -> StubHttpResponse(404, "Not Found", """{"message":"not found"}""")
                }
            }
        ) { baseUrl, _ ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val httpClient = provideNonAuthHttpClient(baseUrl)
            val ws = FakeWebSocketClient()
            val auth = FakeAuthStateManager("user-1")
            val local = InMemoryChatLocalDataSource()
            local.upsertConversation(
                ChatConversation(
                    id = "conv-cancel",
                    type = ConversationType.DIRECT,
                    createdAt = "2026-12-26T10:00:00Z",
                    updatedAt = "2026-12-26T10:00:00Z",
                    updatedAtMillis = 1_000L,
                    participantIds = listOf("user-1", "user-2"),
                    participants = listOf(ChatParticipant("user-2", "Alex", "alex")),
                )
            )
            val repo = ChatRepositoryImpl(httpClient, ws, auth, scope, local)
            val imgUri = imgFile.toURI().toString()

            try {
                val vm = ConversationViewModel(
                    initialConversationId = "conv-cancel",
                    targetUserId = "user-2",
                    initialTitle = "Alex",
                    chatRealtimeUseCase = ChatRealtimeUseCase(repo),
                    getConversationsUseCase = GetConversationsUseCase(repo),
                    createConversationUseCase = CreateConversationUseCase(repo),
                    getMessagesUseCase = GetMessagesUseCase(repo),
                    sendMessageUseCase = SendMessageUseCase(repo),
                    editMessageUseCase = EditMessageUseCase(repo),
                    deleteMessageUseCase = DeleteMessageUseCase(repo),
                    toggleReactionUseCase = ToggleReactionUseCase(repo),
                    markAsReadUseCase = MarkAsReadUseCase(repo),
                    uploadChatMediaUseCase = UploadChatMediaUseCase(repo),
                    authStateManager = auth,
                    mediaPicker = FakeMediaPicker(listOf(imgUri)),
                )

                vm.handleIntent(ConversationContract.Intent.AttachImage)
                withTimeout(2_000) {
                    while (vm.uiState.value.messages.none { it.status == MessageStatus.SENDING }) {
                        delay(10)
                    }
                }
                val pending = vm.uiState.value.messages.first { it.status == MessageStatus.SENDING }
                vm.handleIntent(
                    ConversationContract.Intent.CancelMediaUpload(pending.clientMessageId ?: pending.id)
                )

                withTimeout(2_000) {
                    while (vm.uiState.value.messages.isNotEmpty()) {
                        delay(10)
                    }
                }
                delay(700)
                assertTrue(vm.uiState.value.messages.isEmpty())
                assertTrue(ws.sentCommands.none { it is SocketCommand.SendMessage })
            } finally {
                httpClient.close()
                scope.cancel()
            }
        }
    }
}
