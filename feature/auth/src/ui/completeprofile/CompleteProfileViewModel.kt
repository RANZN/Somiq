package com.ranjan.somiq.auth.ui.completeprofile

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.auth.domain.model.AuthResult
import com.ranjan.somiq.auth.domain.usecase.CheckUserIdUseCase
import com.ranjan.somiq.auth.domain.usecase.CompleteSignupUseCase
import com.ranjan.somiq.auth.domain.usecase.UploadProfilePictureUseCase
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.Effect
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.Intent
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.UiState
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.error.toUiText
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.model.resolve
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.could_not_check_username
import com.ranjan.somiq.core.resources.email_already_in_use
import com.ranjan.somiq.core.resources.session_expired_start_again
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.isValidEmail
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CompleteProfileViewModel(
    private val signupToken: String,
    private val completeSignupUseCase: CompleteSignupUseCase,
    private val checkUserIdUseCase: CheckUserIdUseCase,
    private val uploadProfilePictureUseCase: UploadProfilePictureUseCase,
    private val mediaPicker: MediaPicker,
) : BaseViewModel<Intent, Effect>() {

    private sealed interface CheckOutcome {
        data object Available : CheckOutcome
        data object Unavailable : CheckOutcome
        data object Failed : CheckOutcome
    }

    private sealed interface UserIdCheckState {
        data object Idle : UserIdCheckState
        data class Checking(val userId: String, val job: Deferred<CheckOutcome>) : UserIdCheckState
        data class Completed(val userId: String, val outcome: CheckOutcome) : UserIdCheckState
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private var userIdDebounceJob: Job? = null
    private var userIdCheckJob: Job? = null
    private var lastCheckState: UserIdCheckState = UserIdCheckState.Idle
    private var isSubmitWaitingForCheck: Boolean = false

    override fun onIntent(intent: Intent) {
        viewModelScope.launch {
            when (intent) {
                is Intent.OnNameChange -> _uiState.update { it.copy(name = intent.name) }
                is Intent.OnUserIdChange -> handleUserIdChange(intent.userId)
                is Intent.OnUserIdFocusChanged -> handleUserIdFocus(intent.isFocused)
                is Intent.OnEmailChange -> _uiState.update { it.copy(email = intent.email) }
                Intent.AddPhotoClick -> {
                    viewModelScope.launch {
                        val uri = mediaPicker.pickMedia(MediaType.IMAGE)
                        if (uri != null) {
                            _uiState.update { it.copy(selectedLocalImageUri = uri, error = emptyList()) }
                        }
                    }
                }
                Intent.Submit -> handleSubmit()
            }
        }
    }

    private fun isValidUserIdForCheck(uid: String): Boolean =
        uid.length >= MIN_USERNAME_LEN_FOR_CHECK && validateUserIdOnly(uid).isEmpty()

    private fun handleUserIdChange(userId: String) {
        val previousUid = _uiState.value.userId.trim()
        val uid = userId.trim()
        val sameNormalizedUid = uid == previousUid && when (val state = lastCheckState) {
            is UserIdCheckState.Checking -> state.userId == uid
            is UserIdCheckState.Completed -> state.userId == uid
            UserIdCheckState.Idle -> false
        }
        if (sameNormalizedUid) {
            _uiState.update { it.copy(userId = userId) }
            return
        }

        userIdDebounceJob?.cancel()
        userIdCheckJob?.cancel()
        lastCheckState = UserIdCheckState.Idle
        _uiState.update { state ->
            state.copy(
                userId = userId,
                userIdAvailable = null,
                isCheckingUserId = false,
                error = state.error.filterNot { it is UiState.Error.UserId },
            )
        }
        if (!isValidUserIdForCheck(uid)) return

        userIdDebounceJob = viewModelScope.launch {
            delay(USERNAME_CHECK_DEBOUNCE_MS.milliseconds)
            ensureUserIdCheckStarted(uid)
        }
    }

    private fun handleUserIdFocus(isFocused: Boolean) {
        if (isFocused) return
        val uid = _uiState.value.userId.trim()
        if (!isValidUserIdForCheck(uid)) return

        val alreadyStartedOrDone = when (val state = lastCheckState) {
            is UserIdCheckState.Checking -> state.userId == uid && state.job.isActive
            is UserIdCheckState.Completed -> state.userId == uid
            UserIdCheckState.Idle -> false
        }
        if (alreadyStartedOrDone) return

        userIdDebounceJob?.cancel()
        ensureUserIdCheckStarted(uid)
    }

    private fun ensureUserIdCheckStarted(uid: String): Deferred<CheckOutcome> {
        when (val state = lastCheckState) {
            is UserIdCheckState.Completed -> if (state.userId == uid) {
                return CompletableDeferred(state.outcome)
            }
            is UserIdCheckState.Checking -> if (state.userId == uid && state.job.isActive) {
                return state.job
            }
            UserIdCheckState.Idle -> Unit
        }

        userIdDebounceJob?.cancel()
        userIdCheckJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isCheckingUserId = true,
                error = state.error.filterNot { it is UiState.Error.UserId },
            )
        }

        val deferred = viewModelScope.async(start = CoroutineStart.LAZY) {
            val result = checkUserIdUseCase(uid)
            currentCoroutineContext().ensureActive()
            if (_uiState.value.userId.trim() != uid) {
                throw CancellationException("Username changed during availability check")
            }
            result.fold(
                onSuccess = { available ->
                    val outcome = if (available) CheckOutcome.Available else CheckOutcome.Unavailable
                    lastCheckState = UserIdCheckState.Completed(uid, outcome)
                    _uiState.update { state ->
                        val withoutUserIdErrors = state.error.filterNot { it is UiState.Error.UserId }
                        state.copy(
                            isCheckingUserId = false,
                            userIdAvailable = available,
                            error = if (available) {
                                withoutUserIdErrors
                            } else {
                                withoutUserIdErrors + UiState.Error.UserId.Unavailable
                            },
                        )
                    }
                    outcome
                },
                onFailure = {
                    lastCheckState = UserIdCheckState.Completed(uid, CheckOutcome.Failed)
                    _uiState.update { state ->
                        state.copy(
                            isCheckingUserId = false,
                            userIdAvailable = null,
                        )
                    }
                    if (!isSubmitWaitingForCheck) {
                        showSnackbar(UiText.Resource(Res.string.could_not_check_username))
                    }
                    CheckOutcome.Failed
                },
            )
        }
        userIdCheckJob = deferred
        lastCheckState = UserIdCheckState.Checking(uid, deferred)
        deferred.start()
        return deferred
    }

    private fun validateUserIdOnly(userId: String): List<UiState.Error> {
        val errors = mutableListOf<UiState.Error>()
        if (userId.isEmpty()) errors.add(UiState.Error.UserId.Required)
        else if (userId.length < 3) errors.add(UiState.Error.UserId.TooShort)
        else if (!userId.matches(Regex("^[a-zA-Z0-9_]+$"))) errors.add(UiState.Error.UserId.InvalidFormat)
        return errors
    }

    private fun validateFormatFields(uiState: UiState, uid: String): List<UiState.Error> {
        val errors = mutableListOf<UiState.Error>()
        if (uiState.name.isBlank()) errors.add(UiState.Error.Name.Required)
        else if (uiState.name.length < 2) errors.add(UiState.Error.Name.TooShort)
        errors.addAll(validateUserIdOnly(uid))
        if (uiState.email.isNotBlank() && !uiState.email.isValidEmail()) {
            errors.add(UiState.Error.Email.InvalidFormat)
        }
        return errors
    }

    private suspend fun resolveUserIdCheckOutcome(uid: String): CheckOutcome? {
        when (val state = lastCheckState) {
            is UserIdCheckState.Completed -> if (state.userId == uid) return state.outcome
            is UserIdCheckState.Checking -> if (state.userId == uid && state.job.isActive) {
                return awaitUserIdCheck(uid, state.job)
            }
            UserIdCheckState.Idle -> Unit
        }
        val job = ensureUserIdCheckStarted(uid)
        return awaitUserIdCheck(uid, job)
    }

    private suspend fun awaitUserIdCheck(
        uid: String,
        job: Deferred<CheckOutcome>,
    ): CheckOutcome? {
        _uiState.update { it.copy(isLoading = true) }
        isSubmitWaitingForCheck = true
        return try {
            val outcome = job.await()
            if (_uiState.value.userId.trim() != uid) {
                _uiState.update { it.copy(isLoading = false) }
                null
            } else {
                outcome
            }
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e
            _uiState.update { it.copy(isLoading = false) }
            null
        } finally {
            isSubmitWaitingForCheck = false
        }
    }

    private suspend fun handleSubmit() {
        if (_uiState.value.isLoading) return

        val snapshot = _uiState.value
        val uid = snapshot.userId.trim()
        val formatErrors = validateFormatFields(snapshot, uid)
        if (formatErrors.isNotEmpty()) {
            val existingUnavailable = if (snapshot.userIdAvailable == false) {
                listOf(UiState.Error.UserId.Unavailable)
            } else {
                emptyList()
            }
            _uiState.update { it.copy(error = formatErrors + existingUnavailable) }
            formatErrors.firstOrNull()?.let { showSnackbar(it.getMessage()) }
            return
        }

        val outcome = resolveUserIdCheckOutcome(uid) ?: return
        when (outcome) {
            CheckOutcome.Available -> Unit
            CheckOutcome.Unavailable -> {
                val err = UiState.Error.UserId.Unavailable
                _uiState.update { it.copy(isLoading = false, error = listOf(err)) }
                showSnackbar(err.getMessage())
                return
            }
            CheckOutcome.Failed -> {
                val err = UiState.Error.UserId.CheckFailed
                _uiState.update { it.copy(isLoading = false, error = listOf(err)) }
                showSnackbar(err.getMessage())
                return
            }
        }

        _uiState.update { it.copy(isLoading = true, error = emptyList()) }
        // Step 1: Upload image if selected
        val localImageUri = uiState.value.selectedLocalImageUri
        var uploadedUrl = uiState.value.profilePictureUrl
        if (!localImageUri.isNullOrBlank()) {
            val bytes = readUriToBytes(localImageUri)
            if (bytes == null || bytes.isEmpty()) {
                val err = UiState.Error.GenericError("Could not read selected profile picture.")
                _uiState.update {it.copy(isLoading = false, error = listOf(err)) }
                showSnackbar(err.getMessage())
                return
            }
            val uploadResult = uploadProfilePictureUseCase(
                signupToken = signupToken,
                imageBytes = bytes,
                fileName = com.ranjan.somiq.core.util.buildUploadFileName(
                    prefix = "profile",
                    timestampMs = currentTimeMillis(),
                    sourceUri = localImageUri,
                    bytes = bytes,
                )
            )
            uploadResult.fold(
                onSuccess = { serverUrl ->
                    uploadedUrl = serverUrl
                    _uiState.update {it.copy(profilePictureUrl = serverUrl) }
                },
                onFailure = { error ->
                    val appError = error.toAppError(CompleteProfileContract.ScreenError.UploadImageFailed)
                    val err = UiState.Error.GenericError(appError.toUiText().resolve())
                    _uiState.update {it.copy(isLoading = false, error = listOf(err)) }
                    showSnackbar(err.getMessage())
                    return
                }
            )
        }
        // Step 2: Complete signup
        runCompleteSignup(uploadedUrl)
    }
    private suspend fun runCompleteSignup(profilePictureUrl: String?) {
        val s = uiState.value
        val result = completeSignupUseCase(
            signupToken = signupToken,
            name = s.name.trim(),
            userId = s.userId.trim(),
            email = s.email.trim().takeIf { it.isNotEmpty() },
            profilePictureUrl = profilePictureUrl,
        )
        when (result) {
            is AuthResult.Success -> {
                _uiState.update {it.copy(isLoading = false) }
                emitEffect(Effect.NavigateHome)
            }
            AuthResult.Failure.PhoneAlreadyInUse -> {
                _uiState.update {it.copy(isLoading = false) }
                showSnackbar(UiText.Resource(Res.string.session_expired_start_again))
            }
            AuthResult.Failure.UsernameAlreadyInUse -> {
                val err = UiState.Error.UserId.AlreadyInUse
                lastCheckState = UserIdCheckState.Completed(s.userId.trim(), CheckOutcome.Unavailable)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userIdAvailable = false,
                        error = listOf(err),
                    )
                }
                showSnackbar(err.getMessage())
            }
            AuthResult.Failure.EmailAlreadyInUse -> {
                _uiState.update {it.copy(isLoading = false) }
                showSnackbar(UiText.Resource(Res.string.email_already_in_use))
            }
            is AuthResult.Failure.Unknown -> {
                val err = UiState.Error.GenericError(result.message)
                _uiState.update {it.copy(isLoading = false, error = listOf(err)) }
                showSnackbar(err.getMessage())
            }
            else -> _uiState.update {it.copy(isLoading = false) }
        }
    }
    private companion object {
        const val USERNAME_CHECK_DEBOUNCE_MS = 500L
        /** Call check-user-id when username length is at least this (after trim). */
        const val MIN_USERNAME_LEN_FOR_CHECK = 3
    }
}
