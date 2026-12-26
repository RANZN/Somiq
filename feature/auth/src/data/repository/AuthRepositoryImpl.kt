package com.ranjan.somiq.auth.data.repository

import com.ranjan.somiq.auth.data.model.AuthResponse
import com.ranjan.somiq.auth.data.model.CheckUserIdRequest
import com.ranjan.somiq.auth.data.model.CheckUserIdResponse
import com.ranjan.somiq.auth.data.model.CompleteSignupRequest
import com.ranjan.somiq.auth.data.model.ErrorResponse
import com.ranjan.somiq.auth.data.model.OtpVerifyStatusDto
import com.ranjan.somiq.auth.data.model.VerifyOtpRequest
import com.ranjan.somiq.auth.data.model.VerifyOtpResponse
import com.ranjan.somiq.auth.domain.model.AuthResult
import com.ranjan.somiq.auth.domain.model.VerifyOtpResult
import com.ranjan.somiq.auth.domain.repository.AuthRepository
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.local.DeviceIdProvider
import com.ranjan.somiq.core.data.network.NetworkException
import com.ranjan.somiq.core.data.network.SessionCleaner
import com.ranjan.somiq.core.data.network.TokenProvider
import com.ranjan.somiq.core.data.network.clearCachedAuthTokens
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.auth.data.model.UploadResponse
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.contentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class AuthRepositoryImpl(
    private val nonAuthHttpClient: HttpClient,
    private val authHttpClient: HttpClient,
    private val tokenProvider: TokenProvider,
    private val authStateManager: AuthStateManager,
    private val sessionCleaner: SessionCleaner,
    private val deviceIdProvider: DeviceIdProvider,
) : AuthRepository {

    override suspend fun verifyOtp(phone: String, otp: String): VerifyOtpResult {
        return try {
            val deviceId = deviceIdProvider.getDeviceId()
            val response = nonAuthHttpClient.post("auth/verify-otp") {
                contentType(ContentType.Application.Json)
                setBody(
                    VerifyOtpRequest(
                        phone = phone,
                        otp = otp,
                        deviceId = deviceId,
                    )
                )
            }

            when (response.status) {
                HttpStatusCode.OK -> {
                    val body = response.body<VerifyOtpResponse>()
                    when (body.status) {
                        OtpVerifyStatusDto.LOGGED_IN -> {
                            val token = body.token ?: return VerifyOtpResult.Failure.ServerError
                            val user = body.user ?: return VerifyOtpResult.Failure.ServerError
                            tokenProvider.saveToken(
                                accessToken = token.accessToken,
                                refreshToken = token.refreshToken
                            )
                            authHttpClient.clearCachedAuthTokens()
                            authStateManager.setUserId(user.id)
                            VerifyOtpResult.LoggedIn(user)
                        }

                        OtpVerifyStatusDto.SIGNUP_REQUIRED -> {
                            val st = body.signupToken ?: return VerifyOtpResult.Failure.ServerError
                            VerifyOtpResult.SignupRequired(st)
                        }
                    }
                }

                HttpStatusCode.Unauthorized -> {
                    val msg = try {
                        response.body<ErrorResponse>().message
                    } catch (_: Exception) {
                        currentCoroutineContext().ensureActive()
                        null
                    }
                    when (msg) {
                        "ACCOUNT_NOT_FOUND" -> VerifyOtpResult.Failure.AccountNotFound
                        "INVALID_OTP" -> VerifyOtpResult.Failure.InvalidOtp
                        else -> VerifyOtpResult.Failure.InvalidOtp
                    }
                }

                HttpStatusCode.NotFound -> VerifyOtpResult.Failure.AccountNotFound

                HttpStatusCode.Conflict -> {
                    val msg = try {
                        response.body<ErrorResponse>().message
                    } catch (_: Exception) {
                        currentCoroutineContext().ensureActive()
                        null
                    }
                    if (msg == "PHONE_ALREADY_REGISTERED") {
                        VerifyOtpResult.Failure.PhoneAlreadyRegistered
                    } else {
                        VerifyOtpResult.Failure.ServerError
                    }
                }

                else -> VerifyOtpResult.Failure.ServerError
            }
        } catch (_: NetworkException.NoNetwork) {
            VerifyOtpResult.Failure.NoNetwork
        } catch (e: Exception) {
            if (e is CancellationException) currentCoroutineContext().ensureActive()
            VerifyOtpResult.Failure.Unknown(e.message)
        }
    }

    override suspend fun completeSignup(
        signupToken: String,
        name: String,
        userId: String,
        email: String?,
        profilePictureUrl: String?,
    ): AuthResult {
        return try {
            val response = nonAuthHttpClient.post("auth/complete-signup") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $signupToken")
                setBody(
                    CompleteSignupRequest(
                        name = name,
                        userId = userId,
                        email = email?.takeIf { it.isNotBlank() },
                        profilePictureUrl = profilePictureUrl?.takeIf { it.isNotBlank() },
                    )
                )
            }

            when (response.status) {
                HttpStatusCode.OK, HttpStatusCode.Created -> {
                    val authResponse = response.body<AuthResponse>()
                    tokenProvider.saveToken(
                        accessToken = authResponse.token.accessToken,
                        refreshToken = authResponse.token.refreshToken
                    )
                    authHttpClient.clearCachedAuthTokens()
                    authStateManager.setUserId(authResponse.user.id)
                    AuthResult.Success(authResponse.user)
                }

                HttpStatusCode.Conflict -> {
                    val errorResponse = try {
                        response.body<ErrorResponse>()
                    } catch (_: Exception) {
                        currentCoroutineContext().ensureActive()
                        null
                    }
                    when (errorResponse?.message) {
                        "USERNAME_ALREADY_IN_USE" -> AuthResult.Failure.UsernameAlreadyInUse
                        "PHONE_ALREADY_IN_USE" -> AuthResult.Failure.PhoneAlreadyInUse
                        "EMAIL_ALREADY_IN_USE" -> AuthResult.Failure.EmailAlreadyInUse
                        else -> AuthResult.Failure.ServerError
                    }
                }
                else -> AuthResult.Failure.ServerError
            }
        } catch (_: NetworkException.NoNetwork) {
            AuthResult.Failure.NoNetwork
        } catch (e: Exception) {
            if (e is CancellationException) currentCoroutineContext().ensureActive()
            AuthResult.Failure.Unknown(e.message)
        }
    }

    override suspend fun checkUserIdAvailable(userId: String): Result<Boolean> = runCatching {
        val response = nonAuthHttpClient.post("auth/check-user-id") {
            contentType(ContentType.Application.Json)
            setBody(CheckUserIdRequest(userId))
        }
        require(response.status == HttpStatusCode.OK) { "Server error" }
        response.body<CheckUserIdResponse>().available
    }

    override suspend fun uploadProfilePicture(
        signupToken: String,
        imageBytes: ByteArray,
        fileName: String
    ): Result<String> {
        val contentType = com.ranjan.somiq.core.util.inferImageContentType(fileName, imageBytes)
        return safeApiCall(
            apiCall = {
                nonAuthHttpClient.submitFormWithBinaryData(
                    url = "v1/media/upload?type=profile_pic",
                    formData = formData {
                        append(
                            key = "file",
                            value = imageBytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, contentType)
                                append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                            }
                        )
                    }
                ) {
                    header(HttpHeaders.Authorization, "Bearer $signupToken")
                }
            },
            onSuccess = { response -> response.body<UploadResponse>().url }
        )
    }

    override suspend fun logoutUser(): Boolean {
        val refreshToken = tokenProvider.getRefreshToken()

        sessionCleaner.clear()
        authHttpClient.clearCachedAuthTokens()

        refreshToken?.takeIf { it.isNotBlank() }?.let {
            try {
                // Use non-auth client so Ktor's Bearer Auth plugin neither overrides the header
                // nor triggers a token refresh during logout.
                nonAuthHttpClient.post("auth/logout") {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Local session is already cleared; ignore remote logout failures.
            }
        }

        return true
    }

    override suspend fun isUserLoggedIn(): Boolean {
        if (!authStateManager.isLoggedIn()) return false

        val hasToken = !tokenProvider.getAccessToken().isNullOrBlank() ||
            !tokenProvider.getRefreshToken().isNullOrBlank()

        if (!hasToken) {
            authStateManager.clearUserId()
            return false
        }

        return true
    }

    override fun observeLoginStatus(): Flow<Boolean> =
        authStateManager.userId
            .map { it != null }
            .distinctUntilChanged()
}
