package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.consts.BASE_HOST
import io.ktor.client.*
import io.ktor.client.network.sockets.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.auth.*
import io.ktor.client.plugins.auth.providers.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.util.network.*
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

expect fun createHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient

expect fun createRawHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient

fun createBaseHttpClient(
    config: HttpClientConfig<*>.() -> Unit = {}
): HttpClient = createHttpClient {
    setupCommonPlugins()
    config()
}

fun HttpClientConfig<*>.setupCommonPlugins() {
    install(ContentNegotiation) {
        json(
            Json {
                prettyPrint = true
                isLenient = true
                ignoreUnknownKeys = true
            },
            contentType = ContentType.Application.Json
        )
    }

    defaultRequest {
        url {
            protocol = URLProtocol.HTTPS
            host = BASE_HOST
        }
        contentType(ContentType.Application.Json)
    }

    install(Logging) {
        logger = Logger.DEFAULT
        level = LogLevel.ALL

        filter {
            it.method == HttpMethod.Post
        }
    }

    expectSuccess = false

    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            throw when (cause) {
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
}

fun provideNonAuthHttpClient(): HttpClient = createBaseHttpClient()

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

fun provideAuthHttpClient(
    tokenProvider: TokenProvider,
    tokenRefresher: TokenRefresher
): HttpClient = createBaseHttpClient {
    install(Auth) {
        bearer {
            loadTokens {
                val accessToken = tokenProvider.getAccessToken()
                val refreshToken = tokenProvider.getRefreshToken()

                if (accessToken == null) return@loadTokens null
                BearerTokens(accessToken, refreshToken)
            }

            refreshTokens {
                val requestHost = response.request.url.host
                if (BASE_HOST != requestHost) return@refreshTokens null

                val newTokens =
                    tokenRefresher.tryRefresh(oldTokens?.refreshToken) ?: return@refreshTokens null
                BearerTokens(newTokens.accessToken, newTokens.refreshToken)
            }
            sendWithoutRequest { request ->
                request.url.host == BASE_HOST && request.url.protocol == URLProtocol.HTTPS
            }
        }
    }
}