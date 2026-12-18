package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.consts.BASE_URL
import io.ktor.client.*
import io.ktor.client.network.sockets.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.auth.*
import io.ktor.client.plugins.auth.providers.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.plugins.websocket.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.util.network.*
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

expect fun createHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient

expect fun createRawHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient

private fun createBaseHttpClient(
    baseApiUrl: Url = baseUrl,
    config: HttpClientConfig<*>.() -> Unit = {}
): HttpClient = createHttpClient {
    install(ContentNegotiation) {
        json(apiJson, contentType = ContentType.Application.Json)
    }

    defaultRequest {
        url {
            takeFrom(baseApiUrl)
            protocol = baseApiUrl.protocol
        }
    }

    install(Logging) {
        logger = Logger.DEFAULT
        level = LogLevel.ALL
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
                throw when (response.status) {
                    HttpStatusCode.Unauthorized -> ApiException.Unauthorized()
                    HttpStatusCode.NotFound -> ApiException.NotFound()
                    else -> ApiException.ServerError(response.status.value)
                }
            }
        }
    }
    config()
}

fun provideNonAuthHttpClient(baseApiUrl: Url = baseUrl): HttpClient = createBaseHttpClient(baseApiUrl)

/**
 * Dedicated HttpClient for image loading (Coil).
 * Omits ContentNegotiation, API defaultRequest base URL, Bearer Auth, full-body Logging,
 * and ApiException validators so CDN/Stratus signed redirects work cleanly and errors surface to Coil.
 */
fun provideImageHttpClient(): HttpClient = createRawHttpClient {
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
fun provideWebSocketHttpClient(): HttpClient = createRawHttpClient {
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
): HttpClient = createBaseHttpClient(baseApiUrl) {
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
                if (!isSameOrigin(requestUrl.host, requestUrl.protocol, baseApiUrl)) {
                    return@refreshTokens null
                }

                val refreshToken = oldTokens?.refreshToken ?: tokenProvider.getRefreshToken()
                val newTokens = tokenRefresher.tryRefresh(refreshToken)
                if (newTokens == null) {
                    if (tokenProvider.getRefreshToken().isNullOrBlank()) {
                        response.call.client.clearCachedAuthTokens()
                    }
                    return@refreshTokens null
                }
                BearerTokens(newTokens.accessToken, newTokens.refreshToken)
            }

            sendWithoutRequest { request ->
                isSameOrigin(request.url.host, request.url.protocol, baseApiUrl)
            }
        }
    }
}

private fun isSameOrigin(host: String, protocol: URLProtocol, target: Url): Boolean =
    host == target.host && protocol == target.protocol
