package com.ranjan.somiq.editpost

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_delete_post
import com.ranjan.somiq.core.resources.error_failed_to_load_post
import com.ranjan.somiq.core.resources.error_failed_to_update_post
import com.ranjan.somiq.createpost.CreatePostContract

object EditPostContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadPostFailed : ScreenError()
        data object UpdatePostFailed : ScreenError()
        data object DeletePostFailed : ScreenError()
        override fun toUiText(): UiText = when (this) {
            LoadPostFailed -> UiText.Resource(Res.string.error_failed_to_load_post)
            UpdatePostFailed -> UiText.Resource(Res.string.error_failed_to_update_post)
            DeletePostFailed -> UiText.Resource(Res.string.error_failed_to_delete_post)
        }
    }

    @Stable
    data class UiState(
        val postId: String = "",
        val isLoading: Boolean = true,
        val isSaving: Boolean = false,
        val isDeleting: Boolean = false,
        val mediaUrls: List<String> = emptyList(),
        val initialMediaUrls: List<String> = emptyList(),
        val caption: String = "",
        val initialCaption: String = "",
        val location: String = "",
        val initialLocation: String = "",
        val tagInput: String = "",
        val tags: List<String> = emptyList(),
        val initialTags: List<String> = emptyList(),
        val commentsDisabled: Boolean = false,
        val initialCommentsDisabled: Boolean = false,
        val showDiscardDialog: Boolean = false,
        val showDeleteDialog: Boolean = false,
        val error: AppError? = null,
    ) {
        val hasChanges: Boolean
            get() = caption != initialCaption ||
                location != initialLocation ||
                tags != initialTags ||
                commentsDisabled != initialCommentsDisabled ||
                mediaUrls != initialMediaUrls

        val canSave: Boolean
            get() = !isLoading && !isSaving && !isDeleting && hasChanges &&
                (caption.isNotBlank() || mediaUrls.isNotEmpty())
    }

    sealed interface Intent : BaseUiIntent {
        data object Load : Intent
        data class CaptionChange(val value: String) : Intent
        data class AppendHashtag(val hashtag: String) : Intent
        data class RemoveMediaAt(val index: Int) : Intent
        data class LocationChange(val value: String) : Intent
        data class TagInputChange(val value: String) : Intent
        data object AddTag : Intent
        data class RemoveTag(val tag: String) : Intent
        data class ToggleCommentsDisabled(val disabled: Boolean) : Intent
        data object Save : Intent
        data object RequestDelete : Intent
        data object DismissDeleteDialog : Intent
        data object ConfirmDelete : Intent
        data object RequestBack : Intent
        data object DismissDiscardDialog : Intent
        data object ConfirmDiscard : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object EditSuccess : Effect
        data object DeleteSuccess : Effect
        data object NavigateBack : Effect
    }
}
