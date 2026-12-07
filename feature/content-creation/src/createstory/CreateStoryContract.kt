package com.ranjan.somiq.createstory

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_could_not_read_image
import com.ranjan.somiq.core.resources.error_failed_to_create_story
import com.ranjan.somiq.core.resources.error_failed_to_upload_image
import com.ranjan.somiq.core.resources.error_please_select_image
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig

interface CreateStoryContract {
    sealed class ScreenError : BaseScreenError {
        data object PleaseSelectImage : ScreenError()
        data object CouldNotReadImage : ScreenError()
        data object CreateStoryFailed : ScreenError()
        data object UploadImageFailed : ScreenError()
        override fun toUiText(): UiText = when (this) {
            PleaseSelectImage -> UiText.Resource(Res.string.error_please_select_image)
            CouldNotReadImage -> UiText.Resource(Res.string.error_could_not_read_image)
            CreateStoryFailed -> UiText.Resource(Res.string.error_failed_to_create_story)
            UploadImageFailed -> UiText.Resource(Res.string.error_failed_to_upload_image)
        }
    }

    @Stable
    data class UiState(
        val originalImageUri: String? = null,
        val editedImageUri: String? = null,
        val editConfig: MediaEditConfig = MediaEditConfig(),
        val showEditor: Boolean = false,
        val showDiscardDialog: Boolean = false,
        val isLoading: Boolean = false,
        val error: AppError? = null,
    ) {
        val selectedImageUri: String?
            get() = editedImageUri ?: originalImageUri

        val isEdited: Boolean
            get() = editConfig.hasEdits

        val hasUnsavedChanges: Boolean
            get() = originalImageUri != null
    }

    sealed interface Intent : BaseUiIntent {
        data class ImagePicked(val uri: String) : Intent
        data object OpenEditor : Intent
        data object DismissEditor : Intent
        data class SaveEditedMedia(val editedUri: String, val editConfig: MediaEditConfig) : Intent
        data object ClearImage : Intent
        data object RequestBack : Intent
        data object DismissDiscardDialog : Intent
        data object ConfirmDiscard : Intent
        data object Post : Intent
        data object ClearError : Intent
        data object PickImage : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object StorySuccess : Effect
        data object NavigateBack : Effect
    }
}
