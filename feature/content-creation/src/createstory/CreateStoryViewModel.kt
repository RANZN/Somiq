package com.ranjan.somiq.createstory

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType as PickerMediaType
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.createstory.CreateStoryContract.Effect
import com.ranjan.somiq.createstory.CreateStoryContract.Intent
import com.ranjan.somiq.createstory.CreateStoryContract.UiState
import com.ranjan.somiq.feed.domain.model.CreateStoryRequest
import com.ranjan.somiq.feed.domain.model.MediaType
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import com.ranjan.somiq.feed.domain.repository.StoryRepository
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CreateStoryViewModel(
    private val feedRepository: FeedRepository,
    private val storyRepository: StoryRepository,
    private val mediaPicker: MediaPicker,
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()

    override fun onIntent(intent: Intent) {
        when (intent) {
            is Intent.ImagePicked -> _uiState.update {
                it.copy(
                    originalImageUri = intent.uri,
                    editedImageUri = intent.uri,
                    editConfig = MediaEditConfig(),
                    error = null,
                )
            }
            Intent.OpenEditor -> _uiState.update { state ->
                if (state.originalImageUri != null) state.copy(showEditor = true) else state
            }
            Intent.DismissEditor -> _uiState.update { it.copy(showEditor = false) }
            is Intent.SaveEditedMedia -> _uiState.update {
                it.copy(
                    editedImageUri = intent.editedUri,
                    editConfig = intent.editConfig,
                    showEditor = false,
                    error = null,
                )
            }
            Intent.ClearImage -> _uiState.update {
                it.copy(
                    originalImageUri = null,
                    editedImageUri = null,
                    editConfig = MediaEditConfig(),
                    error = null,
                )
            }
            Intent.RequestBack -> {
                if (_uiState.value.hasUnsavedChanges) {
                    _uiState.update { it.copy(showDiscardDialog = true) }
                } else {
                    emitEffect(Effect.NavigateBack)
                }
            }
            Intent.DismissDiscardDialog -> _uiState.update { it.copy(showDiscardDialog = false) }
            Intent.ConfirmDiscard -> {
                _uiState.update { it.copy(showDiscardDialog = false) }
                emitEffect(Effect.NavigateBack)
            }
            Intent.ClearError -> _uiState.update { it.copy(error = null) }
            Intent.PickImage -> {
                viewModelScope.launch {
                    val uri = mediaPicker.pickMedia(PickerMediaType.IMAGE)
                    if (uri != null) {
                        onIntent(Intent.ImagePicked(uri))
                    }
                }
            }
            Intent.Post -> post()
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun post() {
        val uri = uiState.value.selectedImageUri
        if (uri.isNullOrBlank()) {
            val appError = AppError.Custom(CreateStoryContract.ScreenError.PleaseSelectImage)
            _uiState.update { it.copy(error = appError) }
            showSnackbar(appError)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val bytes = readUriToBytes(uri)
            if (bytes == null || bytes.isEmpty()) {
                val appError = AppError.Custom(CreateStoryContract.ScreenError.CouldNotReadImage)
                _uiState.update { it.copy(isLoading = false, error = appError) }
                showSnackbar(appError)
                return@launch
            }
            val fileName = com.ranjan.somiq.core.util.buildUploadFileName(
                prefix = "story",
                timestampMs = Clock.System.now().toEpochMilliseconds(),
                sourceUri = uri,
                bytes = bytes,
            )
            feedRepository.uploadImage(bytes, fileName).fold(
                onSuccess = { mediaUrl ->
                    val request = CreateStoryRequest(mediaUrl = mediaUrl, mediaType = MediaType.IMAGE)
                    storyRepository.createStory(request).fold(
                        onSuccess = {
                            _uiState.update { it.copy(isLoading = false) }
                            emitEffect(Effect.StorySuccess)
                        },
                        onFailure = { e ->
                            val appError = e.toAppError(CreateStoryContract.ScreenError.CreateStoryFailed)
                            _uiState.update { it.copy(isLoading = false, error = appError) }
                            showSnackbar(appError)
                        },
                    )
                },
                onFailure = { e ->
                    val appError = e.toAppError(CreateStoryContract.ScreenError.UploadImageFailed)
                    _uiState.update { it.copy(isLoading = false, error = appError) }
                    showSnackbar(appError)
                },
            )
        }
    }
}
