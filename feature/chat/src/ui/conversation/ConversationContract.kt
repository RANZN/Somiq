package com.ranjan.somiq.chat.ui.conversation

import androidx.compose.runtime.Stable
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_create_conversation
import com.ranjan.somiq.core.resources.error_failed_to_load_messages
import com.ranjan.somiq.core.resources.error_failed_to_send_message
import com.ranjan.somiq.core.resources.error_failed_to_upload_attachment

object ConversationContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadMessagesFailed : ScreenError()
        data object SendMessageFailed : ScreenError()
        data object CreateConversationFailed : ScreenError()
        data object UploadAttachmentFailed : ScreenError()

        override fun toUiText(): UiText = when (this) {
            LoadMessagesFailed -> UiText.Resource(Res.string.error_failed_to_load_messages)
            SendMessageFailed -> UiText.Resource(Res.string.error_failed_to_send_message)
            CreateConversationFailed -> UiText.Resource(Res.string.error_failed_to_create_conversation)
            UploadAttachmentFailed -> UiText.Resource(Res.string.error_failed_to_upload_attachment)
        }
    }

    @Stable
    data class UiState(
        val conversationId: String? = null,
        val targetUserId: String? = null,
        val initialTitle: String? = null,
        val currentUserId: String? = null,
        val conversation: ChatConversation? = null,
        val messages: List<ChatMessage> = emptyList(),
        val messageText: String = "",
        val typingUserNames: List<String> = emptyList(),
        val lastReadMessageIdByOthers: String? = null,
        val connectionState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
        val isUploadingAttachment: Boolean = false,
        val nextCursor: String? = null,
        val error: AppError? = null,
        val previewImageUrl: String? = null,
    ) {
        val showLoading: Boolean get() = isLoading && messages.isEmpty()
        val showError: Boolean get() = error != null && messages.isEmpty() && !isLoading
        val canSend: Boolean get() = messageText.isNotBlank() && conversationId != null
        val canLoadMore: Boolean get() = !nextCursor.isNullOrBlank() && !isLoadingMore && !isLoading
        val isTyping: Boolean get() = typingUserNames.isNotEmpty()
    }

    sealed interface Intent : BaseUiIntent {
        data object Load : Intent
        data object LoadMore : Intent
        data class MessageTextChange(val text: String) : Intent
        data object SendMessage : Intent
        data object AttachImage : Intent
        data class RetryMessage(val clientMessageId: String) : Intent
        data class OpenImagePreview(val imageUrl: String) : Intent
        data object CloseImagePreview : Intent
        data object Retry : Intent
        data object NavigateBack : Intent
        data object StartVoiceCall : Intent
        data object StartVideoCall : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object NavigateBack : Effect
        data class StartVoiceCall(val userId: String, val userName: String) : Effect
        data class StartVideoCall(val userId: String, val userName: String) : Effect
    }
}
