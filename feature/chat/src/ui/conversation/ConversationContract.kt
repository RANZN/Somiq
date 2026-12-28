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
import com.ranjan.somiq.core.resources.error_failed_to_delete_message
import com.ranjan.somiq.core.resources.error_failed_to_edit_message
import com.ranjan.somiq.core.resources.error_failed_to_load_messages
import com.ranjan.somiq.core.resources.error_failed_to_react
import com.ranjan.somiq.core.resources.error_failed_to_send_message
import com.ranjan.somiq.core.resources.error_failed_to_upload_attachment

object ConversationContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadMessagesFailed : ScreenError()
        data object SendMessageFailed : ScreenError()
        data object CreateConversationFailed : ScreenError()
        data object UploadAttachmentFailed : ScreenError()
        data object EditMessageFailed : ScreenError()
        data object DeleteMessageFailed : ScreenError()
        data object ReactFailed : ScreenError()

        override fun toUiText(): UiText = when (this) {
            LoadMessagesFailed -> UiText.Resource(Res.string.error_failed_to_load_messages)
            SendMessageFailed -> UiText.Resource(Res.string.error_failed_to_send_message)
            CreateConversationFailed -> UiText.Resource(Res.string.error_failed_to_create_conversation)
            UploadAttachmentFailed -> UiText.Resource(Res.string.error_failed_to_upload_attachment)
            EditMessageFailed -> UiText.Resource(Res.string.error_failed_to_edit_message)
            DeleteMessageFailed -> UiText.Resource(Res.string.error_failed_to_delete_message)
            ReactFailed -> UiText.Resource(Res.string.error_failed_to_react)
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
        val replyingTo: ChatMessage? = null,
        val editingMessage: ChatMessage? = null,
        val selectedActionMessage: ChatMessage? = null,
        val highlightedMessageId: String? = null,
    ) {
        val showLoading: Boolean get() = isLoading && messages.isEmpty()
        val showError: Boolean get() = error != null && messages.isEmpty() && !isLoading
        val canSend: Boolean get() = messageText.isNotBlank() && conversationId != null
        val canLoadMore: Boolean get() = !nextCursor.isNullOrBlank() && !isLoadingMore && !isLoading
        val isTyping: Boolean get() = typingUserNames.isNotEmpty()
        val isEditing: Boolean get() = editingMessage != null
    }

    sealed interface Intent : BaseUiIntent {
        data object Load : Intent
        data object LoadMore : Intent
        data class MessageTextChange(val text: String) : Intent
        data object SendMessage : Intent
        data object AttachImage : Intent
        data class RetryMessage(val clientMessageId: String) : Intent
        data class CancelMediaUpload(val clientMessageId: String) : Intent
        data class OpenImagePreview(val imageUrl: String) : Intent
        data object CloseImagePreview : Intent
        data class OpenMessageActions(val message: ChatMessage) : Intent
        data object DismissMessageActions : Intent
        data class StartReply(val message: ChatMessage) : Intent
        data object CancelReply : Intent
        data class StartEdit(val message: ChatMessage) : Intent
        data object CancelEdit : Intent
        data class DeleteMessage(val message: ChatMessage) : Intent
        data class ToggleReaction(val messageId: String, val emoji: String) : Intent
        data class JumpToMessage(val messageId: String) : Intent
        data object CopiedMessage : Intent
        data object Retry : Intent
        data object NavigateBack : Intent
        data object StartVoiceCall : Intent
        data object StartVideoCall : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object NavigateBack : Effect
        data class ScrollToMessageIndex(val index: Int) : Effect
        data class StartVoiceCall(val userId: String, val userName: String) : Effect
        data class StartVideoCall(val userId: String, val userName: String) : Effect
    }
}
