package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.model.AuthToken

interface TokenRefresher {
    suspend fun tryRefresh(oldRefreshToken: String?): AuthToken?
}
