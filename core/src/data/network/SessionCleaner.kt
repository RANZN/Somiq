package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.local.AuthStateManager

interface SessionCleaner {
    suspend fun clear()
}

class SessionCleanerImpl(
    private val tokenProvider: TokenProvider,
    private val authStateManager: AuthStateManager,
) : SessionCleaner {
    override suspend fun clear() {
        tokenProvider.clearToken()
        authStateManager.clearUserId()
    }
}
