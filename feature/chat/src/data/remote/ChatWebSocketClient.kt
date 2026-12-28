package com.ranjan.somiq.chat.data.remote

import com.ranjan.somiq.chat.data.model.ChatSocketSerializer
import com.ranjan.somiq.chat.data.model.SocketCommand
import com.ranjan.somiq.chat.data.model.SocketEvent
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.core.consts.BASE_URL
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.network.RefreshResult
import com.ranjan.somiq.core.data.network.TokenProvider
import com.ranjan.somiq.core.data.network.TokenRefresher
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

interface ChatWebSocketClient {
    val connectionState: StateFlow<SocketConnectionState>
    val events: SharedFlow<SocketEvent>
    val reconnected: SharedFlow<Unit>

    fun start()
    suspend fun connectNow()
    suspend fun send(command: SocketCommand): Boolean
}

internal fun buildChatWebSocketUrl(baseUrl: String = BASE_URL): String {
    val parsed = Url(baseUrl)
    val wsScheme = if (parsed.protocol == URLProtocol.HTTPS || parsed.protocol == URLProtocol.WSS) {
        "wss"
    } else {
        "ws"
    }
    val portPart = if (parsed.specifiedPort != 0 && parsed.specifiedPort != parsed.protocol.defaultPort) {
        ":${parsed.specifiedPort}"
    } else {
        ""
    }
    val basePath = parsed.encodedPath.trimEnd('/')
    return "$wsScheme://${parsed.host}$portPart$basePath/v1/chat/ws"
}

class KtorChatWebSocketClient(
    private val wsHttpClient: HttpClient,
    private val tokenProvider: TokenProvider,
    private val tokenRefresher: TokenRefresher,
    private val authStateManager: AuthStateManager,
    private val appScope: CoroutineScope,
    private val baseUrl: String = BASE_URL,
) : ChatWebSocketClient {

    private val _connectionState = MutableStateFlow(SocketConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<SocketConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    private val _reconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    override val reconnected: SharedFlow<Unit> = _reconnected.asSharedFlow()

    private val sendMutex = Mutex()
    private val lifecycleMutex = Mutex()
    private var started = false
    private var connectionJob: Job? = null

    @Volatile
    private var activeSession: DefaultClientWebSocketSession? = null

    @Volatile
    private var hasConnectedOnce = false

    override fun start() {
        appScope.launch {
            lifecycleMutex.withLock {
                if (started) return@launch
                started = true
            }
            authStateManager.userId
                .map { !it.isNullOrBlank() }
                .distinctUntilChanged()
                .collect { isLoggedIn ->
                    lifecycleMutex.withLock {
                        if (isLoggedIn) {
                            launchSingleConnectionLoop()
                        } else {
                            hasConnectedOnce = false
                            connectionJob?.cancel()
                            connectionJob = null
                            closeActiveSession()
                            _connectionState.value = SocketConnectionState.DISCONNECTED
                        }
                    }
                }
        }
    }

    override suspend fun connectNow() {
        start()
        val state = _connectionState.value
        if (state == SocketConnectionState.CONNECTED || state == SocketConnectionState.CONNECTING) {
            return
        }
        val userId = authStateManager.getUserId()
        if (!userId.isNullOrBlank()) {
            lifecycleMutex.withLock {
                launchSingleConnectionLoop()
            }
        }
    }

    private fun launchSingleConnectionLoop() {
        connectionJob?.cancel()
        connectionJob = appScope.launch {
            runConnectionLoop()
        }
    }

    override suspend fun send(command: SocketCommand): Boolean {
        val session = activeSession ?: return false
        val payload = ChatSocketSerializer.encodeCommand(command)
        return sendMutex.withLock {
            runCatching {
                session.send(Frame.Text(payload))
                true
            }.getOrElse { false }
        }
    }

    private suspend fun runConnectionLoop() {
        var attempt = 0
        while (appScope.isActive && !authStateManager.getUserId().isNullOrBlank()) {
            _connectionState.value = if (attempt == 0 && !hasConnectedOnce) {
                SocketConnectionState.CONNECTING
            } else {
                SocketConnectionState.RECONNECTING
            }

            var reachedConnected = false
            try {
                var accessToken = tokenProvider.getAccessToken()
                if (accessToken.isNullOrBlank()) {
                    val refreshed = tokenRefresher.tryRefresh()
                    accessToken = (refreshed as? RefreshResult.Success)?.tokens?.accessToken
                }

                if (!accessToken.isNullOrBlank()) {
                    val wsUrl = buildChatWebSocketUrl(baseUrl)
                    wsHttpClient.webSocket(
                        urlString = wsUrl,
                        request = {
                            header(HttpHeaders.Authorization, "Bearer $accessToken")
                        },
                    ) {
                        activeSession = this
                        try {
                            for (frame in incoming) {
                                if (frame is Frame.Text) {
                                    val event = ChatSocketSerializer.decodeEvent(frame.readText()) ?: continue
                                    if (event is SocketEvent.Connected) {
                                        reachedConnected = true
                                        attempt = 0
                                        val isReconnect = hasConnectedOnce
                                        hasConnectedOnce = true
                                        _connectionState.value = SocketConnectionState.CONNECTED
                                        if (isReconnect) {
                                            _reconnected.tryEmit(Unit)
                                        }
                                    }
                                    _events.tryEmit(event)
                                }
                            }
                        } finally {
                            if (activeSession === this) {
                                activeSession = null
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!reachedConnected) {
                    runCatching {
                        tokenRefresher.tryRefresh()
                    }.onFailure {
                        if (it is CancellationException) {
                            currentCoroutineContext().ensureActive()
                        }
                    }
                }
            } finally {
                activeSession = null
            }

            if (authStateManager.getUserId().isNullOrBlank()) {
                _connectionState.value = SocketConnectionState.DISCONNECTED
                break
            }

            _connectionState.value = SocketConnectionState.RECONNECTING
            attempt++
            val backoffMs = (1_000L shl (attempt - 1).coerceAtMost(5)).coerceAtMost(30_000L)
            delay(backoffMs)
        }
    }

    private suspend fun closeActiveSession() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching {
                session.close(CloseReason(CloseReason.Codes.NORMAL, "User logged out"))
            }
        }
    }
}
