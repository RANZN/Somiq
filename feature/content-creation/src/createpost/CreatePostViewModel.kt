package com.ranjan.somiq.createpost

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.domain.PostUploadService
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.createpost.CreatePostContract.Effect
import com.ranjan.somiq.createpost.CreatePostContract.Intent
import com.ranjan.somiq.createpost.CreatePostContract.MAX_CAPTION_LENGTH
import com.ranjan.somiq.createpost.CreatePostContract.MAX_IMAGES
import com.ranjan.somiq.createpost.CreatePostContract.MAX_TAGS
import com.ranjan.somiq.createpost.CreatePostContract.SelectedMediaItem
import com.ranjan.somiq.createpost.CreatePostContract.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CreatePostViewModel(
    private val postUploadManager: PostUploadService,
    private val mediaPicker: MediaPicker,
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private var nextMediaId = 1

    override fun onIntent(intent: Intent) {
        when (intent) {
            is Intent.CaptionChange -> _uiState.update {
                it.copy(
                    caption = intent.value.take(MAX_CAPTION_LENGTH),
                    error = null,
                )
            }
            is Intent.AppendHashtag -> appendHashtag(intent.hashtag)
            is Intent.ImagesPicked -> addImages(intent.uris)
            is Intent.RemoveImage -> removeImage(intent.index)
            is Intent.MoveImage -> moveImage(intent.fromIndex, intent.toIndex)
            is Intent.SelectPreviewIndex -> _uiState.update { state ->
                if (intent.index in state.selectedMedia.indices) {
                    state.copy(focusedMediaIndex = intent.index)
                } else {
                    state
                }
            }
            is Intent.OpenEditor -> _uiState.update { state ->
                if (intent.index in state.selectedMedia.indices) {
                    state.copy(editingMediaIndex = intent.index)
                } else {
                    state
                }
            }
            Intent.DismissEditor -> _uiState.update { it.copy(editingMediaIndex = null) }
            is Intent.SaveEditedMedia -> _uiState.update { state ->
                if (intent.index !in state.selectedMedia.indices) {
                    state.copy(editingMediaIndex = null)
                } else {
                    val updated = state.selectedMedia.toMutableList()
                    val current = updated[intent.index]
                    updated[intent.index] = current.copy(
                        editedUri = intent.editedUri,
                        editConfig = intent.editConfig,
                    )
                    state.copy(
                        selectedMedia = updated,
                        editingMediaIndex = null,
                        error = null,
                    )
                }
            }
            is Intent.LocationChange -> _uiState.update { it.copy(location = intent.value.take(100)) }
            is Intent.TagInputChange -> _uiState.update { it.copy(tagInput = intent.value.take(40)) }
            Intent.AddTag -> addTag()
            is Intent.RemoveTag -> _uiState.update { state ->
                state.copy(tags = state.tags.filterNot { it == intent.tag })
            }
            is Intent.ToggleCommentsDisabled -> _uiState.update {
                it.copy(commentsDisabled = intent.disabled)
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
                val remaining = (MAX_IMAGES - _uiState.value.selectedMedia.size).coerceAtLeast(0)
                if (remaining == 0) return
                viewModelScope.launch {
                    val uris = mediaPicker.pickMultipleImages(remaining)
                    if (uris.isNotEmpty()) {
                        onIntent(Intent.ImagesPicked(uris))
                    }
                }
            }
            Intent.Post -> post()
        }
    }

    private fun addImages(uris: List<String>) {
        if (uris.isEmpty()) return
        _uiState.update { state ->
            val remaining = (MAX_IMAGES - state.selectedMedia.size).coerceAtLeast(0)
            val newItems = uris.take(remaining).map { uri ->
                SelectedMediaItem(
                    id = "media_${nextMediaId++}",
                    originalUri = uri,
                    editedUri = uri,
                )
            }
            val updated = state.selectedMedia + newItems
            val newFocus = if (state.selectedMedia.isEmpty() && updated.isNotEmpty()) {
                0
            } else {
                state.focusedMediaIndex.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
            }
            state.copy(
                selectedMedia = updated,
                focusedMediaIndex = newFocus,
                error = null,
            )
        }
    }

    private fun removeImage(index: Int) {
        _uiState.update { state ->
            if (index !in state.selectedMedia.indices) return@update state
            val updated = state.selectedMedia.toMutableList().apply { removeAt(index) }
            val nextFocus = if (updated.isEmpty()) {
                0
            } else {
                state.focusedMediaIndex.coerceIn(0, updated.lastIndex)
            }
            state.copy(
                selectedMedia = updated,
                focusedMediaIndex = nextFocus,
                error = null,
            )
        }
    }

    private fun moveImage(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            if (fromIndex !in state.selectedMedia.indices ||
                toIndex !in state.selectedMedia.indices ||
                fromIndex == toIndex
            ) {
                return@update state
            }
            val updated = state.selectedMedia.toMutableList()
            val item = updated.removeAt(fromIndex)
            updated.add(toIndex, item)
            state.copy(
                selectedMedia = updated,
                focusedMediaIndex = toIndex,
            )
        }
    }

    private fun appendHashtag(rawTag: String) {
        val tag = if (rawTag.startsWith("#")) rawTag else "#$rawTag"
        _uiState.update { state ->
            val current = state.caption
            if (current.contains(tag, ignoreCase = true)) return@update state
            val separator = if (current.isBlank() || current.endsWith(" ") || current.endsWith("\n")) "" else " "
            val nextCaption = (current + separator + tag).take(MAX_CAPTION_LENGTH)
            state.copy(caption = nextCaption, error = null)
        }
    }

    private fun addTag() {
        _uiState.update { state ->
            val cleaned = state.tagInput.trim().removePrefix("#").removePrefix("@")
            if (cleaned.isBlank() || state.tags.size >= MAX_TAGS || state.tags.any { it.equals(cleaned, ignoreCase = true) }) {
                return@update state.copy(tagInput = "")
            }
            state.copy(
                tags = state.tags + cleaned,
                tagInput = "",
            )
        }
    }

    private fun post() {
        val state = uiState.value
        val uris = state.selectedImageUris
        val caption = state.caption.trim()
        if (uris.isEmpty()) {
            val appError = AppError.Custom(CreatePostContract.ScreenError.PleaseSelectImage)
            _uiState.update { it.copy(error = appError) }
            showSnackbar(appError)
            return
        }
        postUploadManager.uploadPost(
            caption = caption,
            imageUris = uris,
            location = state.location.trim().takeIf { it.isNotEmpty() },
            tags = state.tags,
            commentsDisabled = state.commentsDisabled,
        )
        emitEffect(Effect.PostSuccess)
    }
}
