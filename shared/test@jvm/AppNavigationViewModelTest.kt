package com.ranjan.somiq.navigation

import com.ranjan.somiq.auth.data.model.User
import com.ranjan.somiq.auth.domain.model.AuthResult
import com.ranjan.somiq.auth.domain.model.VerifyOtpResult
import com.ranjan.somiq.auth.domain.repository.AuthRepository
import com.ranjan.somiq.auth.domain.usecase.ObserveLoginStatusUseCase
import com.ranjan.somiq.navigation.AppNavigationContract.Effect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppNavigationViewModelTest {

    private class FakeAuthRepository(initialLoggedIn: Boolean) : AuthRepository {
        val loggedInFlow = MutableStateFlow(initialLoggedIn)

        override suspend fun verifyOtp(phone: String, otp: String): VerifyOtpResult =
            VerifyOtpResult.Failure.ServerError

        override suspend fun completeSignup(
            signupToken: String,
            name: String,
            userId: String,
            email: String?,
            profilePictureUrl: String?,
        ): AuthResult = AuthResult.Success(User(id = "user-1", name = name, username = userId))

        override suspend fun checkUserIdAvailable(userId: String): Result<Boolean> = Result.success(true)
        override suspend fun uploadProfilePicture(
            signupToken: String,
            imageBytes: ByteArray,
            fileName: String,
        ): Result<String> = Result.success("")

        override suspend fun logoutUser(): Boolean {
            loggedInFlow.value = false
            return true
        }

        override suspend fun isUserLoggedIn(): Boolean = loggedInFlow.value
        override fun observeLoginStatus(): Flow<Boolean> = loggedInFlow
    }

    @Test
    fun `initial logged out state does not emit NavigateToLogin`() = runBlocking {
        val repo = FakeAuthRepository(initialLoggedIn = false)
        val viewModel = AppNavigationViewModel(ObserveLoginStatusUseCase(repo))

        val effect = withTimeoutOrNull(100) { viewModel.effect.first() }
        assertNull(effect)
    }

    @Test
    fun `transition from logged in to logged out emits NavigateToLogin repeatedly`() = runBlocking {
        val repo = FakeAuthRepository(initialLoggedIn = true)
        val viewModel = AppNavigationViewModel(ObserveLoginStatusUseCase(repo))

        assertNull(withTimeoutOrNull(100) { viewModel.effect.first() })

        repo.loggedInFlow.value = false
        assertEquals(Effect.NavigateToLogin, withTimeout(1_000) { viewModel.effect.first() })

        repo.loggedInFlow.value = true
        assertNull(withTimeoutOrNull(100) { viewModel.effect.first() })

        repo.loggedInFlow.value = false
        assertEquals(Effect.NavigateToLogin, withTimeout(1_000) { viewModel.effect.first() })
    }
}
