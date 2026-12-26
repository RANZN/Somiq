package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.model.AuthToken

sealed interface RefreshResult {
    data class Success(val tokens: AuthToken) : RefreshResult
    data object SessionCleared : RefreshResult
    data object TransientFailure : RefreshResult
}

interface TokenRefresher {
    suspend fun tryRefresh(): RefreshResult
}
