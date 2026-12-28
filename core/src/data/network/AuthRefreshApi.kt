package com.ranjan.somiq.core.data.network

import com.ranjan.somiq.core.data.model.AuthToken
import com.ranjan.somiq.core.data.model.RefreshTokenRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

interface AuthRefreshApi {
    suspend fun refresh(refreshToken: String): Result<AuthToken>
}

class KtorAuthRefreshApi(
    private val nonAuthHttpClient: HttpClient,
) : AuthRefreshApi {
    override suspend fun refresh(refreshToken: String): Result<AuthToken> =
        safeApiCall(
            apiCall = {
                nonAuthHttpClient.post("auth/refresh") {
                    contentType(ContentType.Application.Json)
                    setBody(RefreshTokenRequest(refreshToken))
                }
            }
        )
}
