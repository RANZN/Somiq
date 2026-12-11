package com.ranjan.somiq.auth.ui.completeprofile

import com.ranjan.somiq.auth.data.model.User
import com.ranjan.somiq.auth.domain.model.AuthResult
import com.ranjan.somiq.auth.domain.model.VerifyOtpResult
import com.ranjan.somiq.auth.domain.repository.AuthRepository
import com.ranjan.somiq.auth.domain.usecase.CheckUserIdUseCase
import com.ranjan.somiq.auth.domain.usecase.CompleteSignupUseCase
import com.ranjan.somiq.auth.domain.usecase.UploadProfilePictureUseCase
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.Effect
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.Intent
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.UiState
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CompleteProfileViewModelTest {

    private class FakeAuthRepository : AuthRepository {
        var checkHandler: suspend (String) -> Result<Boolean> = { Result.success(true) }
        var checkCalls = mutableListOf<String>()
        var completeSignupCalls = mutableListOf<String>()

        override suspend fun verifyOtp(phone: String, otp: String): VerifyOtpResult =
            VerifyOtpResult.Failure.ServerError

        override suspend fun completeSignup(
            signupToken: String,
            name: String,
            userId: String,
            email: String?,
            profilePictureUrl: String?,
        ): AuthResult {
            completeSignupCalls.add(userId)
            return AuthResult.Success(
                User(
                    id = "user-1",
                    name = name,
                    username = userId,
                )
            )
        }

        override suspend fun checkUserIdAvailable(userId: String): Result<Boolean> {
            checkCalls.add(userId)
            return checkHandler(userId)
        }

        override suspend fun uploadProfilePicture(
            signupToken: String,
            imageBytes: ByteArray,
            fileName: String,
        ): Result<String> = Result.success("https://example.com/pic.jpg")

        override suspend fun logoutUser(): Boolean = true
        override suspend fun isUserLoggedIn(): Boolean = false
        override fun observeLoginStatus(): Flow<Boolean> = emptyFlow()
    }

    private class FakeMediaPicker : MediaPicker {
        override suspend fun pickMedia(type: MediaType): String? = null
    }

    private fun createViewModel(repo: FakeAuthRepository): CompleteProfileViewModel =
        CompleteProfileViewModel(
            signupToken = "token-123",
            completeSignupUseCase = CompleteSignupUseCase(repo),
            checkUserIdUseCase = CheckUserIdUseCase(repo),
            uploadProfilePictureUseCase = UploadProfilePictureUseCase(repo),
            mediaPicker = FakeMediaPicker(),
        )

    private suspend fun awaitUntil(timeoutMs: Long = 3_000, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                delay(15)
            }
        }
    }

    @Test
    fun `available username check is reused on focus lost and submit without calling API again`() = runBlocking {
        val repo = FakeAuthRepository()
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnNameChange("Ranjan"))
        vm.handleIntent(Intent.OnUserIdChange("ranjan_1"))

        awaitUntil { vm.uiState.value.userIdAvailable == true }
        assertEquals(listOf("ranjan_1"), repo.checkCalls)
        assertTrue(vm.uiState.value.error.isEmpty())

        // Losing focus after check completed should not re-call API
        vm.handleIntent(Intent.OnUserIdFocusChanged(false))
        delay(100)
        assertEquals(listOf("ranjan_1"), repo.checkCalls)

        // Submit should use cached result without calling checkUserIdAvailable again
        vm.handleIntent(Intent.Submit)
        val effect = withTimeout(2_000) { vm.effect.first() }
        assertEquals(Effect.NavigateHome, effect)
        assertEquals(listOf("ranjan_1"), repo.checkCalls)
        assertEquals(listOf("ranjan_1"), repo.completeSignupCalls)
    }

    @Test
    fun `unavailable username shows error and submit reuses last response without calling API again`() = runBlocking {
        val repo = FakeAuthRepository().apply {
            checkHandler = { Result.success(false) }
        }
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnNameChange("Ranjan"))
        vm.handleIntent(Intent.OnUserIdChange("taken_name"))

        awaitUntil { vm.uiState.value.userIdAvailable == false }
        assertEquals(listOf("taken_name"), repo.checkCalls)
        assertTrue(vm.uiState.value.error.contains(UiState.Error.UserId.Unavailable))

        vm.handleIntent(Intent.Submit)
        val snackbar = withTimeout(2_000) { vm.commonEffect.first() }
        assertTrue(snackbar is BaseUiEffect.Common.ShowSnackbar)
        assertEquals(listOf("taken_name"), repo.checkCalls)
        assertTrue(repo.completeSignupCalls.isEmpty())
    }

    @Test
    fun `submit waits for in-flight availability check and completes signup when available`() = runBlocking {
        val gate = CompletableDeferred<Result<Boolean>>()
        val repo = FakeAuthRepository().apply {
            checkHandler = { gate.await() }
        }
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnNameChange("Ranjan"))
        vm.handleIntent(Intent.OnUserIdChange("pending_user"))
        vm.handleIntent(Intent.OnUserIdFocusChanged(false))

        awaitUntil { vm.uiState.value.isCheckingUserId }
        assertEquals(listOf("pending_user"), repo.checkCalls)

        // Focus lost again while in-flight should not start a second API call
        vm.handleIntent(Intent.OnUserIdFocusChanged(false))
        assertEquals(listOf("pending_user"), repo.checkCalls)

        // Click submit while API is still triggering
        vm.handleIntent(Intent.Submit)
        awaitUntil { vm.uiState.value.isLoading }
        assertEquals(listOf("pending_user"), repo.checkCalls)
        assertTrue(repo.completeSignupCalls.isEmpty())

        // Resolve the in-flight check as available
        gate.complete(Result.success(true))
        val effect = withTimeout(2_000) { vm.effect.first() }
        assertEquals(Effect.NavigateHome, effect)
        assertEquals(listOf("pending_user"), repo.checkCalls)
        assertEquals(listOf("pending_user"), repo.completeSignupCalls)
    }

    @Test
    fun `submit waits for in-flight availability check and shows error when API fails`() = runBlocking {
        val gate = CompletableDeferred<Result<Boolean>>()
        val repo = FakeAuthRepository().apply {
            checkHandler = { gate.await() }
        }
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnNameChange("Ranjan"))
        vm.handleIntent(Intent.OnUserIdChange("error_user"))
        vm.handleIntent(Intent.OnUserIdFocusChanged(false))
        awaitUntil { vm.uiState.value.isCheckingUserId }

        vm.handleIntent(Intent.Submit)
        awaitUntil { vm.uiState.value.isLoading }

        gate.complete(Result.failure(RuntimeException("network error")))
        awaitUntil { !vm.uiState.value.isLoading }

        assertNull(vm.uiState.value.userIdAvailable)
        assertTrue(vm.uiState.value.error.contains(UiState.Error.UserId.CheckFailed))
        assertTrue(repo.completeSignupCalls.isEmpty())
        assertEquals(listOf("error_user"), repo.checkCalls)

        val snackbar = withTimeout(2_000) { vm.commonEffect.first() }
        assertTrue(snackbar is BaseUiEffect.Common.ShowSnackbar)

        // Clicking submit again after error checks last response only and does not trigger a new API
        vm.handleIntent(Intent.Submit)
        val secondSnackbar = withTimeout(2_000) { vm.commonEffect.first() }
        assertTrue(secondSnackbar is BaseUiEffect.Common.ShowSnackbar)
        assertEquals(listOf("error_user"), repo.checkCalls)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `submit during debounce runs single check and completes signup when available`() = runBlocking {
        val repo = FakeAuthRepository()
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnNameChange("Ranjan"))
        vm.handleIntent(Intent.OnUserIdChange("fast_submit"))
        vm.handleIntent(Intent.Submit)

        val effect = withTimeout(2_000) { vm.effect.first() }
        assertEquals(Effect.NavigateHome, effect)
        assertEquals(listOf("fast_submit"), repo.checkCalls)
        assertEquals(listOf("fast_submit"), repo.completeSignupCalls)
    }

    @Test
    fun `editing username mid-flight cancels old check and checks new username`() = runBlocking {
        val oldGate = CompletableDeferred<Result<Boolean>>()
        val repo = FakeAuthRepository().apply {
            checkHandler = { uid ->
                if (uid == "old_name") oldGate.await() else Result.success(true)
            }
        }
        val vm = createViewModel(repo)

        vm.handleIntent(Intent.OnUserIdChange("old_name"))
        vm.handleIntent(Intent.OnUserIdFocusChanged(false))
        awaitUntil { vm.uiState.value.isCheckingUserId }

        vm.handleIntent(Intent.OnUserIdChange("new_name"))
        awaitUntil { vm.uiState.value.userId == "new_name" }
        assertNull(vm.uiState.value.userIdAvailable)
        assertFalse(vm.uiState.value.isCheckingUserId)

        // Completing old gate late must not corrupt new_name
        oldGate.complete(Result.success(false))

        awaitUntil { vm.uiState.value.userIdAvailable == true }
        assertEquals(listOf("old_name", "new_name"), repo.checkCalls)
        assertTrue(vm.uiState.value.error.isEmpty())
    }
}
