package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.model.AuthToken
import com.ranjan.somiq.core.data.model.RefreshTokenRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TokenRefresherImpl(
    private val tokenProvider: TokenProvider,
    private val authStateManager: AuthStateManager,
    private val nonAuthHttpClient: HttpClient,
) : TokenRefresher {
    private val mutex = Mutex()

    override suspend fun tryRefresh(oldRefreshToken: String?): AuthToken? = mutex.withLock {
        val currentAccessToken = tokenProvider.getAccessToken()
        val currentRefreshToken = tokenProvider.getRefreshToken()

        // Another concurrent request already rotated the refresh token.
        if (oldRefreshToken != null &&
            currentRefreshToken != null &&
            currentRefreshToken != oldRefreshToken &&
            !currentAccessToken.isNullOrBlank()
        ) {
            return@withLock AuthToken(currentAccessToken, currentRefreshToken)
        }

        val refreshToken = (currentRefreshToken ?: oldRefreshToken)?.takeIf { it.isNotBlank() }
        if (refreshToken == null) {
            clearSession()
            return@withLock null
        }

        requestNewTokens(refreshToken).fold(
            onSuccess = { tokens ->
                tokenProvider.saveToken(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                )
                tokens
            },
            onFailure = { error ->
                if (error.isPermanentRefreshFailure()) {
                    clearSession()
                }
                null
            },
        )
    }

    private suspend fun requestNewTokens(refreshToken: String): Result<AuthToken> =
        safeApiCall(
            apiCall = {
                // Use non-auth client to avoid circular Bearer Auth dependency.
                nonAuthHttpClient.post("auth/refresh") {
                    contentType(ContentType.Application.Json)
                    setBody(RefreshTokenRequest(refreshToken))
                }
            },
        )

    private suspend fun clearSession() {
        tokenProvider.clearToken()
        authStateManager.clearUserId()
    }

    private fun Throwable.isPermanentRefreshFailure(): Boolean = when (this) {
        is ApiException.Unauthorized -> true
        is ApiException.ServerError ->
            code == HttpStatusCode.BadRequest.value || code == HttpStatusCode.Forbidden.value
        else -> false
    }
}
