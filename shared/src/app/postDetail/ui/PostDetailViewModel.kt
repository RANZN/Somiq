package com.ranjan.somiq.app.postDetail.ui

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.Effect
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.Intent
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.UiState
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.feed.domain.usecase.CreateCommentUseCase
import com.ranjan.somiq.feed.domain.usecase.DeletePostUseCase
import com.ranjan.somiq.feed.domain.usecase.GetCommentsUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostLikesUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleBookmarkUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleCommentLikeUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleLikeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

class PostDetailViewModel(
    private val postId: String,
    private val getPostUseCase: GetPostUseCase,
    private val getPostLikesUseCase: GetPostLikesUseCase,
    private val toggleLikeUseCase: ToggleLikeUseCase,
    private val toggleBookmarkUseCase: ToggleBookmarkUseCase,
    private val getCommentsUseCase: GetCommentsUseCase,
    private val createCommentUseCase: CreateCommentUseCase,
    private val toggleCommentLikeUseCase: ToggleCommentLikeUseCase,
    private val deletePostUseCase: DeletePostUseCase,
    private val authStateManager: AuthStateManager,
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authStateManager.userId.collect { uid ->
                _uiState.update { it.copy(currentUserId = uid) }
            }
        }
        viewModelScope.launch {
            getPostUseCase.observe(postId).collect { syncedPost ->
                if (syncedPost != null) {
                    _uiState.update { it.copy(post = syncedPost, isLoading = false) }
                }
            }
        }
        viewModelScope.launch {
            getPostUseCase.events.collect { event ->
                if (event is EntityEvent.Deleted && event.id == postId) {
                    emitEffect(Effect.PostDeleted)
                }
            }
        }
        viewModelScope.launch {
            getCommentsUseCase.observe(postId).collect { syncedComments ->
                _uiState.update { it.copy(comments = syncedComments) }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        viewModelScope.launch {
            when (intent) {
                is Intent.Initialize -> {
                    launch { loadPost(forceRefresh = false) }
                    launch { loadComments(forceRefresh = false) }
                }
                is Intent.UpdateCommentText -> {
                    _uiState.update { it.copy(commentText = intent.text) }
                }
                is Intent.PostComment -> postComment()
                is Intent.ToggleCommentLike -> toggleCommentLike(intent.commentId)
                is Intent.ToggleLike -> toggleLike()
                is Intent.ToggleBookmark -> toggleBookmark()
                is Intent.OpenLikesSheet -> openLikesSheet()
                is Intent.DismissLikesSheet -> _uiState.update {
                    it.copy(showLikesSheet = false, isLoadingLikes = false)
                }
                is Intent.OnUserClick -> emitEffect(Effect.NavigateToUser(intent.userId))
                is Intent.ShowMoreOptions -> _uiState.update { it.copy(showOptionsSheet = true) }
                is Intent.DismissMoreOptions -> _uiState.update { it.copy(showOptionsSheet = false) }
                is Intent.EditPost -> {
                    _uiState.update { it.copy(showOptionsSheet = false) }
                    emitEffect(Effect.NavigateToEditPost(postId))
                }
                is Intent.RequestDeletePost -> _uiState.update {
                    it.copy(showOptionsSheet = false, showDeleteDialog = true)
                }
                is Intent.DismissDeleteDialog -> _uiState.update { it.copy(showDeleteDialog = false) }
                is Intent.ConfirmDeletePost -> {
                    _uiState.update { it.copy(showDeleteDialog = false) }
                    deletePostUseCase(postId).onFailure { error ->
                        showSnackbar(error.toAppError(PostDetailContract.ScreenError.DeletePostFailed))
                    }
                }
                is Intent.Refresh -> {
                    _uiState.update { it.copy(isRefreshing = true) }
                    listOf(
                        launch { loadPost(forceRefresh = true) },
                        launch { loadComments(forceRefresh = true) },
                    ).joinAll()
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    private suspend fun loadPost(forceRefresh: Boolean = false) {
        _uiState.update { it.copy(isLoading = it.post == null, error = null) }
        val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.CacheFirst()
        getPostUseCase(postId, policy = policy).fold(
            onSuccess = { post ->
                _uiState.update { it.copy(post = post, isLoading = false) }
            },
            onFailure = { error ->
                val appError = error.toAppError(PostDetailContract.ScreenError.LoadPostFailed)
                _uiState.update { it.copy(isLoading = false, error = appError) }
                showSnackbar(appError)
            }
        )
    }

    private suspend fun openLikesSheet() {
        _uiState.update { it.copy(showLikesSheet = true, isLoadingLikes = true) }
        getPostLikesUseCase(postId).fold(
            onSuccess = { likers -> _uiState.update { it.copy(postLikers = likers, isLoadingLikes = false) } },
            onFailure = { _uiState.update { it.copy(isLoadingLikes = false) } }
        )
    }

    private suspend fun toggleLike() {
        if (uiState.value.post == null) return
        toggleLikeUseCase(postId).onFailure { error ->
            showSnackbar(error.toAppError(PostDetailContract.ScreenError.LoadPostFailed))
        }
    }

    private suspend fun toggleBookmark() {
        if (uiState.value.post == null) return
        toggleBookmarkUseCase(postId).onFailure { error ->
            showSnackbar(error.toAppError(PostDetailContract.ScreenError.LoadPostFailed))
        }
    }

    private suspend fun loadComments(forceRefresh: Boolean = false) {
        _uiState.update { it.copy(isLoadingComments = true) }
        val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.CacheFirst()
        getCommentsUseCase(postId = postId, policy = policy).fold(
            onSuccess = { _uiState.update { it.copy(isLoadingComments = false) } },
            onFailure = { error ->
                val appError = error.toAppError(PostDetailContract.ScreenError.LoadCommentsFailed)
                _uiState.update { it.copy(isLoadingComments = false, error = appError) }
                showSnackbar(appError)
            }
        )
    }

    private suspend fun postComment() {
        val commentText = uiState.value.commentText.trim()
        if (commentText.isEmpty() || uiState.value.isPostingComment) return
        _uiState.update { it.copy(isPostingComment = true) }
        createCommentUseCase(postId = postId, content = commentText).fold(
            onSuccess = {
                _uiState.update { it.copy(commentText = "", isPostingComment = false) }
                emitEffect(Effect.CommentPosted)
            },
            onFailure = { error ->
                _uiState.update { it.copy(isPostingComment = false) }
                showSnackbar(error.toAppError(PostDetailContract.ScreenError.PostCommentFailed))
            }
        )
    }

    private suspend fun toggleCommentLike(commentId: String) {
        toggleCommentLikeUseCase(commentId).fold(
            onSuccess = { likedOk ->
                if (!likedOk) {
                    showSnackbar(PostDetailContract.ScreenError.ToggleCommentLikeFailed)
                }
            },
            onFailure = { error ->
                showSnackbar(error.toAppError(PostDetailContract.ScreenError.ToggleCommentLikeFailed))
            }
        )
    }
}
