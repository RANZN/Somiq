package com.ranjan.somiq.app.postDetail.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_delete_post
import com.ranjan.somiq.core.resources.error_failed_to_load_comments
import com.ranjan.somiq.core.resources.error_failed_to_load_post
import com.ranjan.somiq.core.resources.error_failed_to_post_comment
import com.ranjan.somiq.core.resources.error_failed_to_toggle_comment_like
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker

object PostDetailContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadPostFailed : ScreenError()
        data object LoadCommentsFailed : ScreenError()
        data object PostCommentFailed : ScreenError()
        data object ToggleCommentLikeFailed : ScreenError()
        data object DeletePostFailed : ScreenError()
        override fun toUiText(): UiText = when (this) {
            LoadPostFailed -> UiText.Resource(Res.string.error_failed_to_load_post)
            LoadCommentsFailed -> UiText.Resource(Res.string.error_failed_to_load_comments)
            PostCommentFailed -> UiText.Resource(Res.string.error_failed_to_post_comment)
            ToggleCommentLikeFailed -> UiText.Resource(Res.string.error_failed_to_toggle_comment_like)
            DeletePostFailed -> UiText.Resource(Res.string.error_failed_to_delete_post)
        }
    }

    @Stable
    data class UiState(
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val post: Post? = null,
        val currentUserId: String? = null,
        val showOptionsSheet: Boolean = false,
        val showDeleteDialog: Boolean = false,
        val showLikesSheet: Boolean = false,
        val postLikers: List<PostLiker> = emptyList(),
        val isLoadingLikes: Boolean = false,
        val comments: List<CommentResponse> = emptyList(),
        val isLoadingComments: Boolean = false,
        val isPostingComment: Boolean = false,
        val error: AppError? = null,
        val commentText: String = "",
    )

    @Immutable
    sealed class Intent : BaseUiIntent {
        data object Initialize : Intent()
        data class UpdateCommentText(val text: String) : Intent()
        data object PostComment : Intent()
        data class ToggleCommentLike(val commentId: String) : Intent()
        data object ToggleLike : Intent()
        data object ToggleBookmark : Intent()
        data object OpenLikesSheet : Intent()
        data object DismissLikesSheet : Intent()
        data class OnUserClick(val userId: String) : Intent()
        data object ShowMoreOptions : Intent()
        data object DismissMoreOptions : Intent()
        data object EditPost : Intent()
        data object RequestDeletePost : Intent()
        data object DismissDeleteDialog : Intent()
        data object ConfirmDeletePost : Intent()
        data object Refresh : Intent()
    }

    sealed class Effect : BaseUiEffect {
        data object CommentPosted : Effect()
        data class NavigateToEditPost(val postId: String) : Effect()
        data class NavigateToUser(val userId: String) : Effect()
        data object PostDeleted : Effect()
    }
}
