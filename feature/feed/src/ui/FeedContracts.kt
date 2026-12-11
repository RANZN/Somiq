package com.ranjan.somiq.feed.ui

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.domain.UploadState
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_delete_post
import com.ranjan.somiq.core.resources.error_failed_to_load_comments
import com.ranjan.somiq.core.resources.error_failed_to_load_feed
import com.ranjan.somiq.core.resources.error_failed_to_load_more
import com.ranjan.somiq.core.resources.error_failed_to_post_comment
import com.ranjan.somiq.core.resources.error_failed_to_refresh_feed
import com.ranjan.somiq.core.resources.error_failed_to_toggle_comment_like
import com.ranjan.somiq.core.resources.error_failed_to_update_bookmark
import com.ranjan.somiq.core.resources.error_failed_to_update_like
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.model.Story

object FeedContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadFeedFailed : ScreenError()
        data object RefreshFeedFailed : ScreenError()
        data object LoadMoreFailed : ScreenError()
        data object ToggleLikeFailed : ScreenError()
        data object ToggleBookmarkFailed : ScreenError()
        data object DeletePostFailed : ScreenError()
        data object LoadCommentsFailed : ScreenError()
        data object PostCommentFailed : ScreenError()
        data object ToggleCommentLikeFailed : ScreenError()
        override fun toUiText(): UiText = when (this) {
            LoadFeedFailed -> UiText.Resource(Res.string.error_failed_to_load_feed)
            RefreshFeedFailed -> UiText.Resource(Res.string.error_failed_to_refresh_feed)
            LoadMoreFailed -> UiText.Resource(Res.string.error_failed_to_load_more)
            ToggleLikeFailed -> UiText.Resource(Res.string.error_failed_to_update_like)
            ToggleBookmarkFailed -> UiText.Resource(Res.string.error_failed_to_update_bookmark)
            DeletePostFailed -> UiText.Resource(Res.string.error_failed_to_delete_post)
            LoadCommentsFailed -> UiText.Resource(Res.string.error_failed_to_load_comments)
            PostCommentFailed -> UiText.Resource(Res.string.error_failed_to_post_comment)
            ToggleCommentLikeFailed -> UiText.Resource(Res.string.error_failed_to_toggle_comment_like)
        }
    }

    @Stable
    data class UiState(
        val posts: List<Post> = emptyList(),
        val stories: List<Story> = emptyList(),
        val currentUserId: String? = null,
        val optionsPost: Post? = null,
        val deleteConfirmPostId: String? = null,
        val commentsSheetPost: Post? = null,
        val comments: List<CommentResponse> = emptyList(),
        val isLoadingComments: Boolean = false,
        val isPostingComment: Boolean = false,
        val commentDraft: String = "",
        val commentsLoadError: AppError? = null,
        val commentsActionError: AppError? = null,
        val likesSheetPost: Post? = null,
        val postLikers: List<PostLiker> = emptyList(),
        val isLoadingLikes: Boolean = false,
        val nextCursor: String? = null,
        val loading: Boolean = false,
        val loadingMore: Boolean = false,
        val error: AppError? = null,
        val refreshing: Boolean = false,
        val uploadState: UploadState = UploadState.Idle
    ) {
        val hasMore: Boolean
            get() = nextCursor != null
        val showLoading get() = loading && posts.isEmpty()
        val showError get() = error != null && posts.isEmpty()
    }

    sealed interface Intent : BaseUiIntent {
        object LoadFeed : Intent
        object LoadMore : Intent
        object RefreshFeed : Intent
        object LoadStories : Intent
        data class ToggleLike(val postId: String) : Intent
        data class ToggleBookmark(val postId: String) : Intent
        data class OnPostClick(val postId: String) : Intent
        data class OnCommentClick(val postId: String) : Intent
        object DismissCommentsSheet : Intent
        object RetryComments : Intent
        object DismissCommentsError : Intent
        data class UpdateCommentDraft(val text: String) : Intent
        object SubmitComment : Intent
        data class ToggleCommentLike(val commentId: String) : Intent
        data class OnLikesClick(val postId: String) : Intent
        object DismissLikesSheet : Intent
        data class OnShareClick(val postId: String) : Intent
        data class OnMoreClick(val postId: String) : Intent
        object DismissPostOptions : Intent
        data class OnEditPostClick(val postId: String) : Intent
        data class RequestDeletePost(val postId: String) : Intent
        object DismissDeleteConfirmation : Intent
        object ConfirmDeletePost : Intent
        data class OnUserClick(val userId: String) : Intent
        data class OnStoryClick(val storyId: String) : Intent
        object OnCreatePostClick : Intent
        object OnNotificationsClick : Intent
        object OnChatClick : Intent
        object OnAddStoryClick : Intent
        object ClearError : Intent
        object Retry : Intent
        object RetryUpload : Intent
        object DismissUploadProgress : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data class NavigateToPost(val postId: String) : Effect
        data class NavigateToEditPost(val postId: String) : Effect
        data class NavigateToUser(val userId: String) : Effect
        data class NavigateToComments(val postId: String) : Effect
        data class ShowShareDialog(val postId: String) : Effect
        data class ShowMoreOptions(val postId: String) : Effect
        data class NavigateToStory(val storyId: String) : Effect
        object NavigateToCreatePost : Effect
        object NavigateToNotifications : Effect
        object NavigateToChat : Effect
        object NavigateToCreateStory : Effect
    }
}
