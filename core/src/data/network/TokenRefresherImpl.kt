package com.ranjan.somiq.core.data.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val HTTP_BAD_REQUEST = 400
private const val HTTP_FORBIDDEN = 403

class TokenRefresherImpl(
    private val tokenProvider: TokenProvider,
    private val sessionCleaner: SessionCleaner,
    private val refreshApi: AuthRefreshApi,
    private val isPermanentFailure: (Throwable) -> Boolean = ::defaultIsPermanentRefreshFailure,
) : TokenRefresher {

    private val mutex = Mutex()

    override suspend fun tryRefresh(): RefreshResult = mutex.withLock {
        val refreshToken = tokenProvider.getRefreshToken()?.takeIf { it.isNotBlank() }
        if (refreshToken == null) {
            sessionCleaner.clear()
            return@withLock RefreshResult.SessionCleared
        }

        refreshApi.refresh(refreshToken).fold(
            onSuccess = { tokens ->
                tokenProvider.saveToken(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                )
                RefreshResult.Success(tokens)
            },
            onFailure = { error ->
                if (isPermanentFailure(error)) {
                    sessionCleaner.clear()
                    RefreshResult.SessionCleared
                } else {
                    RefreshResult.TransientFailure
                }
            },
        )
    }
}

internal fun defaultIsPermanentRefreshFailure(error: Throwable): Boolean = when (error) {
    is ApiException.Unauthorized -> true
    is ApiException.ServerError ->
        error.code == HTTP_BAD_REQUEST || error.code == HTTP_FORBIDDEN
    else -> false
}
