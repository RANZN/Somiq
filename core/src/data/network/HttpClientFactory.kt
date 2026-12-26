package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.consts.BASE_URL
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.clearAuthTokens
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.DEFAULT
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.network.UnresolvedAddressException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

private val baseUrl by lazy { Url(BASE_URL) }

private val apiJson by lazy {
    Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
    }
}

private fun createBaseHttpClient(
    baseApiUrl: Url = baseUrl,
    enableLogging: Boolean = false,
    engineFactory: HttpClientEngineFactory = defaultHttpClientEngineFactory(),
    config: HttpClientConfig<*>.() -> Unit = {},
): HttpClient = engineFactory.createApiClient {
    install(ContentNegotiation) {
        json(apiJson, contentType = ContentType.Application.Json)
    }

    defaultRequest {
        url {
            takeFrom(baseApiUrl)
            protocol = baseApiUrl.protocol
        }
    }

    if (enableLogging) {
        install(Logging) {
            logger = Logger.DEFAULT
            level = LogLevel.ALL
            sanitizeHeader { header -> header.equals(HttpHeaders.Authorization, ignoreCase = true) }
        }
    }

    expectSuccess = false

    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            throw when (cause) {
                is CancellationException -> cause
                is ApiException -> cause
                is NetworkException -> cause
                is UnresolvedAddressException -> NetworkException.NoNetwork()
                is ConnectTimeoutException -> NetworkException.Timeout()
                is SocketTimeoutException -> NetworkException.Timeout()
                is IOException -> NetworkException.Generic(cause.message)
                else -> NetworkException.Unknown(cause.message)
            }
        }

        validateResponse { response ->
            if (response.status.value >= 400) {
                throw response.status.toApiException()
            }
        }
    }
    config()
}

fun provideNonAuthHttpClient(
    baseApiUrl: Url = baseUrl,
    enableLogging: Boolean = false,
    engineFactory: HttpClientEngineFactory = defaultHttpClientEngineFactory(),
): HttpClient = createBaseHttpClient(
    baseApiUrl = baseApiUrl,
    enableLogging = enableLogging,
    engineFactory = engineFactory,
)

/**
 * Dedicated HttpClient for image loading (Coil).
 * Omits ContentNegotiation, API defaultRequest base URL, Bearer Auth, full-body Logging,
 * and ApiException validators so CDN/Stratus signed redirects work cleanly and errors surface to Coil.
 */
fun provideImageHttpClient(
    engineFactory: HttpClientEngineFactory = defaultHttpClientEngineFactory(),
): HttpClient = engineFactory.createRawClient {
    followRedirects = true
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
        socketTimeoutMillis = 30_000
    }
}

/**
 * Dedicated HttpClient for WebSocket connections (e.g. `/v1/chat/ws`).
 * Omits ContentNegotiation, API error validators, and Chucker so the 101 Switching Protocols
 * upgrade and long-lived frames work cleanly across OkHttp, CIO, and Darwin.
 */
fun provideWebSocketHttpClient(
    engineFactory: HttpClientEngineFactory = defaultHttpClientEngineFactory(),
): HttpClient = engineFactory.createRawClient {
    expectSuccess = false
    install(WebSockets) {
        pingIntervalMillis = 15_000
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
    }
}

fun HttpClient.clearCachedAuthTokens() = clearAuthTokens()

fun provideAuthHttpClient(
    tokenProvider: TokenProvider,
    tokenRefresher: TokenRefresher,
    baseApiUrl: Url = baseUrl,
    enableLogging: Boolean = false,
    engineFactory: HttpClientEngineFactory = defaultHttpClientEngineFactory(),
): HttpClient = createBaseHttpClient(
    baseApiUrl = baseApiUrl,
    enableLogging = enableLogging,
    engineFactory = engineFactory,
) {
    install(Auth) {
        bearer {
            loadTokens {
                val accessToken = tokenProvider.getAccessToken()
                val refreshToken = tokenProvider.getRefreshToken()

                if (accessToken.isNullOrBlank() && refreshToken.isNullOrBlank()) {
                    return@loadTokens null
                }
                BearerTokens(accessToken.orEmpty(), refreshToken)
            }

            refreshTokens {
                val requestUrl = response.request.url
                if (!isSameOrigin(requestUrl.host, requestUrl.protocol, requestUrl.port, baseApiUrl)) {
                    return@refreshTokens null
                }

                when (val result = tokenRefresher.tryRefresh()) {
                    is RefreshResult.Success ->
                        BearerTokens(result.tokens.accessToken, result.tokens.refreshToken)
                    RefreshResult.SessionCleared -> {
                        response.call.client.clearCachedAuthTokens()
                        null
                    }
                    RefreshResult.TransientFailure -> null
                }
            }

            sendWithoutRequest { request ->
                isSameOrigin(request.url.host, request.url.protocol, request.url.port, baseApiUrl)
            }
        }
    }
}

internal fun isSameOrigin(
    host: String,
    protocol: URLProtocol,
    port: Int,
    target: Url,
): Boolean {
    val resolvedPort = port.takeIf { it != 0 } ?: protocol.defaultPort
    return host == target.host &&
        protocol == target.protocol &&
        resolvedPort == target.port
}
