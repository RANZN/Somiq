package com.ranjan.somiq.feed.ui

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.domain.PostUploadService
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.usecase.CreateCommentUseCase
import com.ranjan.somiq.feed.domain.usecase.DeletePostUseCase
import com.ranjan.somiq.feed.domain.usecase.GetCommentsUseCase
import com.ranjan.somiq.feed.domain.usecase.GetFeedPageUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostLikesUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostUseCase
import com.ranjan.somiq.feed.domain.usecase.GetStoriesUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleBookmarkUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleCommentLikeUseCase
import com.ranjan.somiq.feed.domain.usecase.ToggleLikeUseCase
import com.ranjan.somiq.feed.ui.FeedContract.Effect
import com.ranjan.somiq.feed.ui.FeedContract.Intent
import com.ranjan.somiq.feed.ui.FeedContract.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class FeedViewModel(
    private val getFeedPageUseCase: GetFeedPageUseCase,
    private val getStoriesUseCase: GetStoriesUseCase,
    private val toggleLikeUseCase: ToggleLikeUseCase,
    private val toggleBookmarkUseCase: ToggleBookmarkUseCase,
    private val deletePostUseCase: DeletePostUseCase,
    private val getCommentsUseCase: GetCommentsUseCase,
    private val createCommentUseCase: CreateCommentUseCase,
    private val toggleCommentLikeUseCase: ToggleCommentLikeUseCase,
    private val getPostLikesUseCase: GetPostLikesUseCase,
    private val getPostUseCase: GetPostUseCase,
    private val authStateManager: AuthStateManager,
    private val postUploadService: PostUploadService
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private var commentsObserverJob: Job? = null
    init {
        handleIntent(Intent.LoadFeed)
        handleIntent(Intent.LoadStories)
        observeUploadState()
        observeCurrentUser()
        observePostEvents()
    }
    private fun observeCurrentUser() {
        viewModelScope.launch {
            authStateManager.userId.collect { uid ->
                _uiState.update { it.copy(currentUserId = uid) }
            }
        }
    }
    private fun observePostEvents() {
        viewModelScope.launch {
            getPostUseCase.events.collect { event ->
                when (event) {
                    is EntityEvent.Created -> _uiState.update { state ->
                        state.copy(
                            posts = listOf(event.entity) + state.posts.filterNot { it.id == event.entity.id }
                        )
                    }
                    is EntityEvent.Updated -> updatePostInState(event.entity)
                    is EntityEvent.Deleted -> _uiState.update { state ->
                        state.copy(
                            posts = state.posts.filterNot { it.id == event.id },
                            commentsSheetPost = if (state.commentsSheetPost?.id == event.id) null else state.commentsSheetPost,
                            likesSheetPost = if (state.likesSheetPost?.id == event.id) null else state.likesSheetPost,
                            optionsPost = if (state.optionsPost?.id == event.id) null else state.optionsPost,
                        )
                    }
                }
            }
        }
    }
    private fun updatePostInState(updatedPost: Post) {
        _uiState.update { state ->
            state.copy(
                posts = state.posts.map { if (it.id == updatedPost.id) updatedPost else it },
                commentsSheetPost = if (state.commentsSheetPost?.id == updatedPost.id) updatedPost else state.commentsSheetPost,
                likesSheetPost = if (state.likesSheetPost?.id == updatedPost.id) updatedPost else state.likesSheetPost,
                optionsPost = if (state.optionsPost?.id == updatedPost.id) updatedPost else state.optionsPost,
            )
        }
    }
    private fun observeUploadState() {
        viewModelScope.launch {
            postUploadService.uploadState.collect { uploadState ->
                _uiState.update { it.copy(uploadState = uploadState) }
            }
        }
    }
    override fun onIntent(intent: Intent) {
        viewModelScope.launch {
            when (intent) {
                is Intent.LoadFeed -> loadFeed()
                is Intent.LoadMore -> loadMore()
                is Intent.RefreshFeed -> refreshFeed()
                is Intent.LoadStories -> loadStories()
                is Intent.ToggleLike -> toggleLike(intent.postId)
                is Intent.ToggleBookmark -> toggleBookmark(intent.postId)
                is Intent.OnPostClick -> emitEffect(Effect.NavigateToPost(intent.postId))
                is Intent.OnCommentClick -> openComments(intent.postId)
                is Intent.DismissCommentsSheet -> {
                    commentsObserverJob?.cancel()
                    commentsObserverJob = null
                    _uiState.update {
                        it.copy(
                            commentsSheetPost = null,
                            comments = emptyList(),
                            commentDraft = "",
                            isLoadingComments = false,
                            isPostingComment = false,
                            commentsLoadError = null,
                            commentsActionError = null,
                        )
                    }
                }
                is Intent.RetryComments -> {
                    val postId = uiState.value.commentsSheetPost?.id
                    if (postId != null) {
                        loadCommentsForSheet(postId, forceRefresh = true)
                    }
                }
                is Intent.DismissCommentsError -> _uiState.update {
                    it.copy(commentsLoadError = null, commentsActionError = null)
                }
                is Intent.UpdateCommentDraft -> _uiState.update {
                    it.copy(commentDraft = intent.text, commentsActionError = null)
                }
                is Intent.SubmitComment -> submitComment()
                is Intent.ToggleCommentLike -> toggleCommentLike(intent.commentId)
                is Intent.OnLikesClick -> openLikes(intent.postId)
                is Intent.DismissLikesSheet -> _uiState.update {
                    it.copy(likesSheetPost = null, postLikers = emptyList(), isLoadingLikes = false)
                }
                is Intent.OnShareClick -> emitEffect(Effect.ShowShareDialog(intent.postId))
                is Intent.OnMoreClick -> {
                    val targetPost = uiState.value.posts.find { it.id == intent.postId }
                    if (targetPost != null) {
                        _uiState.update { it.copy(optionsPost = targetPost) }
                    } else {
                        emitEffect(Effect.ShowMoreOptions(intent.postId))
                    }
                }
                is Intent.DismissPostOptions -> _uiState.update { it.copy(optionsPost = null) }
                is Intent.OnEditPostClick -> {
                    _uiState.update { it.copy(optionsPost = null) }
                    emitEffect(Effect.NavigateToEditPost(intent.postId))
                }
                is Intent.RequestDeletePost -> _uiState.update {
                    it.copy(optionsPost = null, deleteConfirmPostId = intent.postId)
                }
                is Intent.DismissDeleteConfirmation -> _uiState.update {
                    it.copy(deleteConfirmPostId = null)
                }
                is Intent.ConfirmDeletePost -> deleteSelectedPost()
                is Intent.OnUserClick -> emitEffect(Effect.NavigateToUser(intent.userId))
                is Intent.OnStoryClick -> emitEffect(Effect.NavigateToStory(intent.storyId))
                is Intent.OnCreatePostClick -> emitEffect(Effect.NavigateToCreatePost)
                is Intent.OnNotificationsClick -> emitEffect(Effect.NavigateToNotifications)
                is Intent.OnChatClick -> emitEffect(Effect.NavigateToChat)
                is Intent.OnAddStoryClick -> emitEffect(Effect.NavigateToCreateStory)
                is Intent.ClearError -> _uiState.update {it.copy(error = null) }
                is Intent.RetryUpload -> postUploadService.retryUpload()
                is Intent.DismissUploadProgress -> postUploadService.cancelUpload()
                is Intent.Retry -> {
                    _uiState.update {it.copy(error = null) }
                    loadFeed()
                    loadStories()
                }
            }
        }
    }
    private suspend fun deleteSelectedPost() {
        val postId = uiState.value.deleteConfirmPostId ?: return
        _uiState.update { it.copy(deleteConfirmPostId = null) }
        deletePostUseCase(postId).onFailure { error ->
            showSnackbar(error.toAppError(FeedContract.ScreenError.DeletePostFailed))
        }
    }
    private suspend fun loadFeed() {
        _uiState.update {it.copy(loading = true, error = null) }
        getFeedPageUseCase().getOrElse { error ->
            _uiState.update {it.copy(
                    loading = false,
                    error = error.toAppError(FeedContract.ScreenError.LoadFeedFailed)
                )
            }
            return
        }.let { result ->
            _uiState.update {it.copy(
                    posts = result.data,
                    nextCursor = result.nextCursor,
                    loading = false,
                    error = null
                )
            }
        }
    }
    private suspend fun loadMore() {
        val cursor = uiState.value.nextCursor ?: return
        if (uiState.value.loadingMore) return
        _uiState.update {it.copy(loadingMore = true) }
        getFeedPageUseCase(after = cursor).getOrElse { error ->
            _uiState.update {it.copy(loadingMore = false) }
            showSnackbar(error.toAppError(FeedContract.ScreenError.LoadMoreFailed))
            return
        }.let { result ->
            _uiState.update {it.copy(
                    posts = it.posts + result.data,
                    nextCursor = result.nextCursor,
                    loadingMore = false
                )
            }
        }
    }
    private suspend fun refreshFeed() {
        _uiState.update {it.copy(refreshing = true, error = null) }
        getFeedPageUseCase(after = null).getOrElse { error ->
            val appError = error.toAppError(FeedContract.ScreenError.RefreshFeedFailed)
            _uiState.update {it.copy(refreshing = false, error = appError) }
            showSnackbar(appError)
            return
        }.let { result ->
            _uiState.update {it.copy(
                    posts = result.data,
                    nextCursor = result.nextCursor,
                    error = null
                )
            }
        }
        loadStories()
        _uiState.update {it.copy(refreshing = false) }
    }
    private suspend fun loadStories() {
        getStoriesUseCase().getOrElse {
            // Stories are optional, don't show error
            return
        }.let { stories ->
            _uiState.update {it.copy(stories = stories) }
        }
    }
    private suspend fun toggleLike(postId: String) {
        if (uiState.value.posts.none { it.id == postId }) return
        toggleLikeUseCase(postId).onFailure { error ->
            showSnackbar(error.toAppError(FeedContract.ScreenError.ToggleLikeFailed))
        }
    }
    private suspend fun toggleBookmark(postId: String) {
        if (uiState.value.posts.none { it.id == postId }) return
        toggleBookmarkUseCase(postId).onFailure { error ->
            showSnackbar(error.toAppError(FeedContract.ScreenError.ToggleBookmarkFailed))
        }
    }

    private suspend fun openComments(postId: String) {
        val targetPost = uiState.value.posts.find { it.id == postId } ?: return
        commentsObserverJob?.cancel()
        _uiState.update {
            it.copy(
                commentsSheetPost = targetPost,
                comments = emptyList(),
                isLoadingComments = true,
                commentDraft = "",
                commentsLoadError = null,
                commentsActionError = null,
            )
        }
        commentsObserverJob = viewModelScope.launch {
            getCommentsUseCase.observe(postId).collect { syncedComments ->
                _uiState.update { state ->
                    if (state.commentsSheetPost?.id == postId) {
                        state.copy(
                            comments = syncedComments,
                            commentsLoadError = if (syncedComments.isNotEmpty()) null else state.commentsLoadError,
                        )
                    } else {
                        state
                    }
                }
            }
        }
        loadCommentsForSheet(postId)
    }

    private suspend fun loadCommentsForSheet(postId: String, forceRefresh: Boolean = false) {
        _uiState.update {
            it.copy(
                isLoadingComments = true,
                commentsLoadError = null,
                commentsActionError = null,
            )
        }
        val policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.CacheFirst()
        getCommentsUseCase(postId = postId, policy = policy).fold(
            onSuccess = {
                _uiState.update { state ->
                    if (state.commentsSheetPost?.id == postId) {
                        state.copy(isLoadingComments = false, commentsLoadError = null)
                    } else {
                        state
                    }
                }
            },
            onFailure = { error ->
                val appError = error.toAppError(FeedContract.ScreenError.LoadCommentsFailed)
                _uiState.update { state ->
                    if (state.commentsSheetPost?.id == postId) {
                        if (state.comments.isEmpty()) {
                            state.copy(isLoadingComments = false, commentsLoadError = appError)
                        } else {
                            state.copy(isLoadingComments = false, commentsActionError = appError)
                        }
                    } else {
                        state
                    }
                }
            }
        )
    }

    private suspend fun submitComment() {
        val postId = uiState.value.commentsSheetPost?.id ?: return
        val content = uiState.value.commentDraft.trim()
        if (content.isEmpty() || uiState.value.isPostingComment) return

        _uiState.update { it.copy(isPostingComment = true, commentsActionError = null) }
        createCommentUseCase(postId = postId, content = content).fold(
            onSuccess = {
                _uiState.update { state ->
                    if (state.commentsSheetPost?.id == postId) {
                        state.copy(
                            commentDraft = "",
                            isPostingComment = false,
                            commentsLoadError = null,
                            commentsActionError = null,
                        )
                    } else {
                        state.copy(isPostingComment = false)
                    }
                }
            },
            onFailure = { error ->
                setCommentSheetActionError(postId, error.toAppError(FeedContract.ScreenError.PostCommentFailed), stopPosting = true)
            }
        )
    }

    private suspend fun toggleCommentLike(commentId: String) {
        val postId = uiState.value.commentsSheetPost?.id ?: return
        _uiState.update { it.copy(commentsActionError = null) }
        toggleCommentLikeUseCase(commentId).fold(
            onSuccess = { likedOk ->
                if (!likedOk) {
                    setCommentSheetActionError(
                        postId,
                        com.ranjan.somiq.core.presentation.error.AppError.Custom(
                            FeedContract.ScreenError.ToggleCommentLikeFailed
                        )
                    )
                }
            },
            onFailure = { error ->
                setCommentSheetActionError(postId, error.toAppError(FeedContract.ScreenError.ToggleCommentLikeFailed))
            }
        )
    }

    private fun setCommentSheetActionError(
        postId: String,
        appError: com.ranjan.somiq.core.presentation.error.AppError,
        stopPosting: Boolean = false,
    ) {
        _uiState.update { state ->
            state.copy(
                isPostingComment = if (stopPosting) false else state.isPostingComment,
                commentsActionError = if (state.commentsSheetPost?.id == postId) appError else state.commentsActionError,
            )
        }
    }

    private suspend fun openLikes(postId: String) {
        val targetPost = uiState.value.posts.find { it.id == postId } ?: return
        _uiState.update {
            it.copy(
                likesSheetPost = targetPost,
                postLikers = emptyList(),
                isLoadingLikes = true,
            )
        }
        getPostLikesUseCase(postId).fold(
            onSuccess = { likers ->
                _uiState.update { state ->
                    if (state.likesSheetPost?.id == postId) {
                        state.copy(postLikers = likers, isLoadingLikes = false)
                    } else {
                        state
                    }
                }
            },
            onFailure = {
                _uiState.update { it.copy(isLoadingLikes = false) }
            }
        )
    }
}
