package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.model.AuthToken
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.Serializable
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TokenRefreshFlowTest {

    private class FakeTokenProvider(
        private var accessToken: String?,
        private var refreshToken: String?,
    ) : TokenProvider {
        override suspend fun getAccessToken(): String? = accessToken
        override suspend fun getRefreshToken(): String? = refreshToken
        override suspend fun saveToken(accessToken: String, refreshToken: String) {
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }

        override suspend fun clearToken() {
            accessToken = null
            refreshToken = null
        }
    }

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

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private data class StubResponse(
        val statusCode: Int,
        val reason: String,
        val body: String = "",
    )

    @Serializable
    private data class ProtectedPayload(val message: String)

    private fun withStubServer(
        handler: (RecordedRequest) -> StubResponse,
        block: suspend (baseUrl: Url, requests: List<RecordedRequest>) -> Unit,
    ) = runBlocking {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val recorded = mutableListOf<RecordedRequest>()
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
                    val headerText = headerBytes.toByteArray().decodeToString()
                    val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
                    if (lines.isEmpty()) return@use
                    val parts = lines.first().split(" ")
                    val headers = linkedMapOf<String, String>()
                    lines.drop(1).forEach { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                        }
                    }
                    val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                    val bodyBuf = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val read = input.read(bodyBuf, readTotal, contentLength - readTotal)
                        if (read <= 0) break
                        readTotal += read
                    }
                    val req = RecordedRequest(
                        method = parts.getOrElse(0) { "" },
                        path = parts.getOrElse(1) { "" },
                        headers = headers,
                        body = bodyBuf.copyOf(readTotal).decodeToString(),
                    )
                    synchronized(recorded) { recorded.add(req) }
                    val res = handler(req)
                    val responseBytes = res.body.encodeToByteArray()
                    val http = buildString {
                        append("HTTP/1.1 ${res.statusCode} ${res.reason}\r\n")
                        append("Content-Type: application/json\r\n")
                        append("Content-Length: ${responseBytes.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    val out = client.getOutputStream()
                    out.write(http.encodeToByteArray())
                    out.write(responseBytes)
                    out.flush()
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
    fun `expired access token triggers json refresh and retries request seamlessly`(): Unit = withStubServer(
        handler = { req ->
            when (req.path) {
                "/v1/posts" -> {
                    if (req.headers["authorization"] == "Bearer fresh-access") {
                        StubResponse(200, "OK", """{"message":"ok"}""")
                    } else {
                        StubResponse(401, "Unauthorized", """{"message":"expired"}""")
                    }
                }
                "/auth/refresh" -> {
                    val ct = req.headers["content-type"].orEmpty()
                    if (ct.startsWith("application/json") && req.body.contains("valid-refresh")) {
                        StubResponse(200, "OK", """{"accessToken":"fresh-access","refreshToken":"fresh-refresh"}""")
                    } else {
                        StubResponse(400, "Bad Request", """{"message":"missing json content type or token"}""")
                    }
                }
                else -> StubResponse(404, "Not Found")
            }
        }
    ) { baseUrl, requests ->
        val tokenProvider = FakeTokenProvider(accessToken = "expired-access", refreshToken = "valid-refresh")
        val authStateManager = FakeAuthStateManager("user-1")
        val nonAuthClient = provideNonAuthHttpClient(baseUrl)
        val refresher = TokenRefresherImpl(
            tokenProvider = tokenProvider,
            sessionCleaner = SessionCleanerImpl(tokenProvider, authStateManager),
            refreshApi = KtorAuthRefreshApi(nonAuthClient),
        )
        val authClient = provideAuthHttpClient(tokenProvider, refresher, baseUrl)

        try {
            val result = safeApiCall<ProtectedPayload>(
                apiCall = { authClient.get("v1/posts") },
                onSuccess = { it.body() },
            )

            assertTrue(result.isSuccess, "Expected retry after refresh to succeed, got $result")
            assertEquals("ok", result.getOrThrow().message)
            assertEquals("fresh-access", tokenProvider.getAccessToken())
            assertEquals("fresh-refresh", tokenProvider.getRefreshToken())
            assertEquals("user-1", authStateManager.getUserId())

            val refreshReq = requests.firstOrNull { it.path == "/auth/refresh" }
            assertEquals("application/json", refreshReq?.headers?.get("content-type")?.substringBefore(";"))
        } finally {
            authClient.close()
            nonAuthClient.close()
        }
    }

    @Test
    fun `invalid refresh token clears session while transient 500 error preserves stored tokens`(): Unit = withStubServer(
        handler = { req ->
            when {
                req.path == "/v1/posts" -> StubResponse(401, "Unauthorized")
                req.path == "/auth/refresh" && req.body.contains("revoked-refresh") ->
                    StubResponse(401, "Unauthorized", """{"message":"expired"}""")
                req.path == "/auth/refresh" && req.body.contains("good-refresh") ->
                    StubResponse(500, "Internal Server Error", """{"message":"temporary outage"}""")
                else -> StubResponse(404, "Not Found")
            }
        }
    ) { baseUrl, requests ->
        val transientTokens = FakeTokenProvider(accessToken = "expired", refreshToken = "good-refresh")
        val transientAuth = FakeAuthStateManager("user-1")
        val nonAuthClient = provideNonAuthHttpClient(baseUrl)
        val transientRefresher = TokenRefresherImpl(
            tokenProvider = transientTokens,
            sessionCleaner = SessionCleanerImpl(transientTokens, transientAuth),
            refreshApi = KtorAuthRefreshApi(nonAuthClient),
        )
        val transientClient = provideAuthHttpClient(transientTokens, transientRefresher, baseUrl)

        val transientResult = safeApiCall<ProtectedPayload>(
            apiCall = { transientClient.get("v1/posts") },
            onSuccess = { it.body() },
        )
        assertTrue(transientResult.isFailure)
        assertEquals("good-refresh", transientTokens.getRefreshToken())
        assertEquals("user-1", transientAuth.getUserId())
        transientClient.close()

        val expiredTokens = FakeTokenProvider(accessToken = "expired", refreshToken = "revoked-refresh")
        val expiredAuth = FakeAuthStateManager("user-1")
        val expiredRefresher = TokenRefresherImpl(
            tokenProvider = expiredTokens,
            sessionCleaner = SessionCleanerImpl(expiredTokens, expiredAuth),
            refreshApi = KtorAuthRefreshApi(nonAuthClient),
        )
        val expiredClient = provideAuthHttpClient(expiredTokens, expiredRefresher, baseUrl)

        val expiredResult = safeApiCall<ProtectedPayload>(
            apiCall = { expiredClient.get("v1/posts") },
            onSuccess = { it.body() },
        )
        assertTrue(expiredResult.isFailure)
        assertNull(expiredTokens.getAccessToken())
        assertNull(expiredTokens.getRefreshToken())
        assertNull(expiredAuth.getUserId())

        val refreshCountAfterClear = requests.count { it.path == "/auth/refresh" }
        val postClearResult = safeApiCall<ProtectedPayload>(
            apiCall = { expiredClient.get("v1/posts") },
            onSuccess = { it.body() },
        )
        assertTrue(postClearResult.isFailure)
        assertEquals(refreshCountAfterClear, requests.count { it.path == "/auth/refresh" })
        assertNull(requests.last { it.path == "/v1/posts" }.headers["authorization"])

        expiredClient.close()
        nonAuthClient.close()
    }

    @Test
    fun `non-auth refresh failures preserve session while explicit auth failures clear session`(): Unit = runBlocking {
        val transientErrors = listOf(
            NetworkException.NoNetwork(),
            NetworkException.Timeout(),
            NetworkException.Generic("connection reset"),
            ApiException.ServerError(500),
            ApiException.ServerError(503),
            IllegalStateException("malformed response"),
        )
        transientErrors.forEach { error ->
            val tokens = FakeTokenProvider(accessToken = "expired", refreshToken = "valid-refresh")
            val auth = FakeAuthStateManager("user-1")
            val refresher = TokenRefresherImpl(
                tokenProvider = tokens,
                sessionCleaner = SessionCleanerImpl(tokens, auth),
                refreshApi = object : AuthRefreshApi {
                    override suspend fun refresh(refreshToken: String): Result<AuthToken> = Result.failure(error)
                },
            )

            assertEquals(RefreshResult.TransientFailure, refresher.tryRefresh(), "Expected TransientFailure for $error")
            assertEquals("valid-refresh", tokens.getRefreshToken())
            assertEquals("user-1", auth.getUserId())
        }

        val permanentErrors = listOf(
            ApiException.Unauthorized(),
            ApiException.ServerError(400),
            ApiException.ServerError(403),
        )
        permanentErrors.forEach { error ->
            val tokens = FakeTokenProvider(accessToken = "expired", refreshToken = "revoked-refresh")
            val auth = FakeAuthStateManager("user-1")
            val refresher = TokenRefresherImpl(
                tokenProvider = tokens,
                sessionCleaner = SessionCleanerImpl(tokens, auth),
                refreshApi = object : AuthRefreshApi {
                    override suspend fun refresh(refreshToken: String): Result<AuthToken> = Result.failure(error)
                },
            )

            assertEquals(RefreshResult.SessionCleared, refresher.tryRefresh(), "Expected SessionCleared for $error")
            assertNull(tokens.getAccessToken())
            assertNull(tokens.getRefreshToken())
            assertNull(auth.getUserId())
        }

        val blankTokens = FakeTokenProvider(accessToken = "expired", refreshToken = "   ")
        val blankAuth = FakeAuthStateManager("user-1")
        var refreshCalled = false
        val blankRefresher = TokenRefresherImpl(
            tokenProvider = blankTokens,
            sessionCleaner = SessionCleanerImpl(blankTokens, blankAuth),
            refreshApi = object : AuthRefreshApi {
                override suspend fun refresh(refreshToken: String): Result<AuthToken> {
                    refreshCalled = true
                    return Result.success(AuthToken("new-a", "new-r"))
                }
            },
        )
        assertEquals(RefreshResult.SessionCleared, blankRefresher.tryRefresh())
        assertEquals(false, refreshCalled)
        assertNull(blankTokens.getAccessToken())
        assertNull(blankAuth.getUserId())
    }

    @Test
    fun `isSameOrigin compares protocol host and port including default ports`() {
        val target = Url("http://localhost:9000")
        assertTrue(isSameOrigin("localhost", URLProtocol.HTTP, 9000, target))
        assertEquals(false, isSameOrigin("localhost", URLProtocol.HTTP, 3000, target))
        assertEquals(false, isSameOrigin("localhost", URLProtocol.HTTPS, 9000, target))
        assertEquals(false, isSameOrigin("other.host", URLProtocol.HTTP, 9000, target))

        val httpsTarget = Url("https://api.example.com")
        assertTrue(isSameOrigin("api.example.com", URLProtocol.HTTPS, 0, httpsTarget))
        assertTrue(isSameOrigin("api.example.com", URLProtocol.HTTPS, 443, httpsTarget))
        assertEquals(false, isSameOrigin("api.example.com", URLProtocol.HTTPS, 8443, httpsTarget))
    }

    @Test
    fun `concurrent tryRefresh calls are serialized by mutex`(): Unit = runBlocking {
        val activeCalls = AtomicInteger(0)
        val maxActiveCalls = AtomicInteger(0)
        val generation = AtomicInteger(1)
        val validRefreshTokens = mutableSetOf("r1")
        val tokens = FakeTokenProvider(accessToken = "a1", refreshToken = "r1")
        val auth = FakeAuthStateManager("user-1")

        val refresher = TokenRefresherImpl(
            tokenProvider = tokens,
            sessionCleaner = SessionCleanerImpl(tokens, auth),
            refreshApi = object : AuthRefreshApi {
                override suspend fun refresh(refreshToken: String): Result<AuthToken> {
                    val active = activeCalls.incrementAndGet()
                    maxActiveCalls.updateAndGet { maxOf(it, active) }
                    try {
                        delay(50)
                        if (!validRefreshTokens.remove(refreshToken)) {
                            return Result.failure(ApiException.Unauthorized())
                        }
                        val next = generation.incrementAndGet()
                        val nextToken = AuthToken("a$next", "r$next")
                        validRefreshTokens.add(nextToken.refreshToken)
                        return Result.success(nextToken)
                    } finally {
                        activeCalls.decrementAndGet()
                    }
                }
            },
        )

        val results = listOf(
            async { refresher.tryRefresh() },
            async { refresher.tryRefresh() },
        ).awaitAll()

        assertEquals(1, maxActiveCalls.get(), "Expected refreshes to run sequentially")
        assertTrue(results.all { it is RefreshResult.Success }, "Expected both refreshes to succeed, got $results")
        assertEquals("a3", tokens.getAccessToken())
        assertEquals("r3", tokens.getRefreshToken())
        assertEquals("user-1", auth.getUserId())
    }
}
