package com.ranjan.somiq.app.postDetail.ui

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.Effect
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.Intent
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.UiState
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.feed.data.cache.PostCacheEvent
import com.ranjan.somiq.feed.domain.repository.FeedRepository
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
    private val feedRepository: FeedRepository,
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
            feedRepository.postEvents.collect { event ->
                when (event) {
                    is PostCacheEvent.Created -> Unit
                    is PostCacheEvent.Updated -> if (event.post.id == postId) {
                        _uiState.update { it.copy(post = event.post) }
                    }
                    is PostCacheEvent.Deleted -> if (event.postId == postId) {
                        emitEffect(Effect.PostDeleted)
                    }
                }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        viewModelScope.launch {
            when (intent) {
                is Intent.Initialize -> {
                    launch { loadPost() }
                    launch { loadComments() }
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
                    val jobs = listOf(launch { loadPost() }, launch { loadComments() })
                    jobs.joinAll()
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    private suspend fun loadPost() {
        _uiState.update { it.copy(isLoading = it.post == null, error = null) }
        getPostUseCase(postId).fold(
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
        _uiState.update {
            it.copy(showLikesSheet = true, isLoadingLikes = true)
        }
        getPostLikesUseCase(postId).fold(
            onSuccess = { likers ->
                _uiState.update { it.copy(postLikers = likers, isLoadingLikes = false) }
            },
            onFailure = {
                _uiState.update { it.copy(isLoadingLikes = false) }
            }
        )
    }

    private suspend fun toggleLike() {
        val existingPost = uiState.value.post ?: return
        val wasLiked = existingPost.isLiked
        _uiState.update {
            it.copy(
                post = existingPost.copy(
                    isLiked = !wasLiked,
                    likesCount = (existingPost.likesCount + if (wasLiked) -1 else 1).coerceAtLeast(0),
                )
            )
        }
        toggleLikeUseCase(postId).fold(
            onSuccess = { toggleResponse ->
                _uiState.update { state ->
                    state.copy(
                        post = state.post?.copy(
                            isLiked = toggleResponse.isLiked,
                            likesCount = toggleResponse.likesCount
                        )
                    )
                }
            },
            onFailure = { error ->
                _uiState.update { it.copy(post = existingPost) }
                showSnackbar(error.toAppError(PostDetailContract.ScreenError.LoadPostFailed))
            }
        )
    }

    private suspend fun toggleBookmark() {
        val existingPost = uiState.value.post ?: return
        val wasBookmarked = existingPost.isBookmarked
        _uiState.update {
            it.copy(
                post = existingPost.copy(
                    isBookmarked = !wasBookmarked,
                    bookmarksCount = (existingPost.bookmarksCount + if (wasBookmarked) -1 else 1).coerceAtLeast(0),
                )
            )
        }
        toggleBookmarkUseCase(postId).fold(
            onSuccess = { toggleResponse ->
                _uiState.update { state ->
                    state.copy(
                        post = state.post?.copy(
                            isBookmarked = toggleResponse.isBookmarked,
                            bookmarksCount = toggleResponse.bookmarksCount
                        )
                    )
                }
            },
            onFailure = { error ->
                _uiState.update { it.copy(post = existingPost) }
                showSnackbar(error.toAppError(PostDetailContract.ScreenError.LoadPostFailed))
            }
        )
    }

    private suspend fun loadComments() {
        _uiState.update { it.copy(isLoadingComments = true) }
        getCommentsUseCase(postId = postId).fold(
            onSuccess = { comments ->
                _uiState.update { it.copy(comments = comments, isLoadingComments = false) }
            },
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
            onSuccess = { created ->
                _uiState.update {
                    it.copy(
                        commentText = "",
                        comments = it.comments + created,
                        isPostingComment = false,
                    )
                }
                emitEffect(Effect.CommentPosted)
            },
            onFailure = { error ->
                _uiState.update { it.copy(isPostingComment = false) }
                showSnackbar(
                    error.toAppError(PostDetailContract.ScreenError.PostCommentFailed),
                )
            }
        )
    }

    private suspend fun toggleCommentLike(commentId: String) {
        _uiState.update { state ->
            state.copy(
                comments = state.comments.map { comment ->
                    if (comment.id == commentId) {
                        val nextLiked = !comment.isLiked
                        comment.copy(
                            isLiked = nextLiked,
                            likesCount = (comment.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0),
                        )
                    } else {
                        comment
                    }
                }
            )
        }
        toggleCommentLikeUseCase(commentId).fold(
            onSuccess = {
                loadComments()
            },
            onFailure = { error ->
                showSnackbar(
                    error.toAppError(PostDetailContract.ScreenError.ToggleCommentLikeFailed),
                )
                loadComments()
            }
        )
    }
}
