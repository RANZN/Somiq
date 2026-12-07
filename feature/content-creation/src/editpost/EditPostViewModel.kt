package com.ranjan.somiq.editpost

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.createpost.CreatePostContract
import com.ranjan.somiq.editpost.EditPostContract.Effect
import com.ranjan.somiq.editpost.EditPostContract.Intent
import com.ranjan.somiq.editpost.EditPostContract.ScreenError
import com.ranjan.somiq.editpost.EditPostContract.UiState
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import com.ranjan.somiq.feed.domain.usecase.DeletePostUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostUseCase
import com.ranjan.somiq.feed.domain.usecase.UpdatePostUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditPostViewModel(
    private val postId: String,
    private val feedRepository: FeedRepository,
    private val getPostUseCase: GetPostUseCase,
    private val updatePostUseCase: UpdatePostUseCase,
    private val deletePostUseCase: DeletePostUseCase,
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState(postId = postId))
    val uiState = _uiState.asStateFlow()

    override fun onIntent(intent: Intent) {
        when (intent) {
            Intent.Load -> loadPost()
            is Intent.CaptionChange -> _uiState.update {
                it.copy(caption = intent.value.take(CreatePostContract.MAX_CAPTION_LENGTH), error = null)
            }
            is Intent.AppendHashtag -> appendHashtag(intent.hashtag)
            is Intent.RemoveMediaAt -> _uiState.update { state ->
                if (state.mediaUrls.size <= 1 || intent.index !in state.mediaUrls.indices) {
                    state
                } else {
                    val updated = state.mediaUrls.toMutableList().apply { removeAt(intent.index) }
                    state.copy(mediaUrls = updated)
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
            Intent.Save -> savePost()
            Intent.RequestDelete -> _uiState.update { it.copy(showDeleteDialog = true) }
            Intent.DismissDeleteDialog -> _uiState.update { it.copy(showDeleteDialog = false) }
            Intent.ConfirmDelete -> deletePost()
            Intent.RequestBack -> {
                if (_uiState.value.hasChanges) {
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
        }
    }

    private fun loadPost() {
        viewModelScope.launch {
            val cached = feedRepository.getCachedPost(postId)
            if (cached != null) {
                applyLoadedPost(cached)
                return@launch
            }
            _uiState.update { it.copy(isLoading = true, error = null) }
            getPostUseCase(postId).fold(
                onSuccess = { post -> applyLoadedPost(post) },
                onFailure = { error ->
                    val appError = error.toAppError(ScreenError.LoadPostFailed)
                    _uiState.update { it.copy(isLoading = false, error = appError) }
                    showSnackbar(appError)
                },
            )
        }
    }

    private fun applyLoadedPost(post: Post) {
        val loc = post.location.orEmpty()
        _uiState.update {
            it.copy(
                isLoading = false,
                error = null,
                mediaUrls = post.mediaUrls,
                initialMediaUrls = post.mediaUrls,
                caption = post.caption,
                initialCaption = post.caption,
                location = loc,
                initialLocation = loc,
                tags = post.tags,
                initialTags = post.tags,
                commentsDisabled = post.commentsDisabled,
                initialCommentsDisabled = post.commentsDisabled,
            )
        }
    }

    private fun appendHashtag(rawTag: String) {
        val tag = if (rawTag.startsWith("#")) rawTag else "#$rawTag"
        _uiState.update { state ->
            val current = state.caption
            if (current.contains(tag, ignoreCase = true)) return@update state
            val separator = if (current.isBlank() || current.endsWith(" ") || current.endsWith("\n")) "" else " "
            state.copy(
                caption = (current + separator + tag).take(CreatePostContract.MAX_CAPTION_LENGTH),
                error = null,
            )
        }
    }

    private fun addTag() {
        _uiState.update { state ->
            val cleaned = state.tagInput.trim().removePrefix("#").removePrefix("@")
            if (cleaned.isBlank() ||
                state.tags.size >= CreatePostContract.MAX_TAGS ||
                state.tags.any { it.equals(cleaned, ignoreCase = true) }
            ) {
                return@update state.copy(tagInput = "")
            }
            state.copy(tags = state.tags + cleaned, tagInput = "")
        }
    }

    private fun savePost() {
        val state = uiState.value
        if (!state.canSave) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            val keepMedia = if (state.mediaUrls != state.initialMediaUrls) {
                state.mediaUrls
            } else {
                null
            }
            val request = UpdatePostRequest(
                caption = state.caption.trim(),
                location = state.location.trim().takeIf { it.isNotEmpty() },
                tags = state.tags,
                commentsDisabled = state.commentsDisabled,
                keepMediaUrls = keepMedia,
            )
            updatePostUseCase(postId, request).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false) }
                    emitEffect(Effect.EditSuccess)
                },
                onFailure = { error ->
                    val appError = error.toAppError(ScreenError.UpdatePostFailed)
                    _uiState.update { it.copy(isSaving = false, error = appError) }
                    showSnackbar(appError)
                },
            )
        }
    }

    private fun deletePost() {
        viewModelScope.launch {
            _uiState.update { it.copy(showDeleteDialog = false, isDeleting = true, error = null) }
            deletePostUseCase(postId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isDeleting = false) }
                    emitEffect(Effect.DeleteSuccess)
                },
                onFailure = { error ->
                    val appError = error.toAppError(ScreenError.DeletePostFailed)
                    _uiState.update { it.copy(isDeleting = false, error = appError) }
                    showSnackbar(appError)
                },
            )
        }
    }
}
