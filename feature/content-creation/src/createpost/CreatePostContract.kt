package com.ranjan.somiq.createpost

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_could_not_read_image
import com.ranjan.somiq.core.resources.error_failed_to_create_post
import com.ranjan.somiq.core.resources.error_failed_to_upload_image
import com.ranjan.somiq.core.resources.error_please_select_image
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig

object CreatePostContract {
    const val MAX_IMAGES = 10
    const val MAX_CAPTION_LENGTH = 2200
    const val MAX_TAGS = 10

    sealed class ScreenError : BaseScreenError {
        data object PleaseSelectImage : ScreenError()
        data object CouldNotReadImage : ScreenError()
        data object CreatePostFailed : ScreenError()
        data object UploadImageFailed : ScreenError()
        override fun toUiText(): UiText = when (this) {
            PleaseSelectImage -> UiText.Resource(Res.string.error_please_select_image)
            CouldNotReadImage -> UiText.Resource(Res.string.error_could_not_read_image)
            CreatePostFailed -> UiText.Resource(Res.string.error_failed_to_create_post)
            UploadImageFailed -> UiText.Resource(Res.string.error_failed_to_upload_image)
        }
    }

    @Stable
    data class SelectedMediaItem(
        val id: String,
        val originalUri: String,
        val editedUri: String = originalUri,
        val editConfig: MediaEditConfig = MediaEditConfig(),
    ) {
        val isEdited: Boolean get() = editConfig.hasEdits
    }

    @Stable
    data class UiState(
        val caption: String = "",
        val selectedMedia: List<SelectedMediaItem> = emptyList(),
        val focusedMediaIndex: Int = 0,
        val editingMediaIndex: Int? = null,
        val location: String = "",
        val tagInput: String = "",
        val tags: List<String> = emptyList(),
        val commentsDisabled: Boolean = false,
        val showDiscardDialog: Boolean = false,
        val isLoading: Boolean = false,
        val error: AppError? = null,
    ) {
        val selectedImageUris: List<String>
            get() = selectedMedia.map { it.editedUri }

        val canAddMoreImages: Boolean
            get() = selectedMedia.size < MAX_IMAGES

        val hasUnsavedChanges: Boolean
            get() = selectedMedia.isNotEmpty() ||
                caption.isNotBlank() ||
                location.isNotBlank() ||
                tags.isNotEmpty() ||
                commentsDisabled
    }

    sealed interface Intent : BaseUiIntent {
        data class CaptionChange(val value: String) : Intent
        data class AppendHashtag(val hashtag: String) : Intent
        data class ImagesPicked(val uris: List<String>) : Intent
        data class RemoveImage(val index: Int) : Intent
        data class MoveImage(val fromIndex: Int, val toIndex: Int) : Intent
        data class SelectPreviewIndex(val index: Int) : Intent
        data class OpenEditor(val index: Int) : Intent
        data object DismissEditor : Intent
        data class SaveEditedMedia(
            val index: Int,
            val editedUri: String,
            val editConfig: MediaEditConfig,
        ) : Intent
        data class LocationChange(val value: String) : Intent
        data class TagInputChange(val value: String) : Intent
        data object AddTag : Intent
        data class RemoveTag(val tag: String) : Intent
        data class ToggleCommentsDisabled(val disabled: Boolean) : Intent
        data object RequestBack : Intent
        data object DismissDiscardDialog : Intent
        data object ConfirmDiscard : Intent
        data object Post : Intent
        data object ClearError : Intent
        data object PickImage : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object PostSuccess : Effect
        data object NavigateBack : Effect
    }
}
