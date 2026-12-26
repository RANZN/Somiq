package com.ranjan.somiq.chat.ui.chatlist

import androidx.compose.runtime.Stable
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_load_chats
import com.ranjan.somiq.core.resources.error_failed_to_refresh_chats

object ChatListContract {
    sealed class ScreenError : BaseScreenError {
        data object LoadChatsFailed : ScreenError()
        data object RefreshChatsFailed : ScreenError()

        override fun toUiText(): UiText = when (this) {
            LoadChatsFailed -> UiText.Resource(Res.string.error_failed_to_load_chats)
            RefreshChatsFailed -> UiText.Resource(Res.string.error_failed_to_refresh_chats)
        }
    }

    @Stable
    data class UiState(
        val conversations: List<ChatConversation> = emptyList(),
        val typingConversations: Set<String> = emptySet(),
        val currentUserId: String? = null,
        val connectionState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
        val isLoading: Boolean = false,
        val refreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val nextCursor: String? = null,
        val error: AppError? = null,
    ) {
        val showLoading: Boolean get() = isLoading && conversations.isEmpty()
        val showError: Boolean get() = error != null && conversations.isEmpty() && !isLoading
        val isEmpty: Boolean get() = conversations.isEmpty() && !isLoading && error == null
        val canLoadMore: Boolean get() = !nextCursor.isNullOrBlank() && !isLoadingMore && !isLoading
    }

    sealed interface Intent : BaseUiIntent {
        data object LoadConversations : Intent
        data object Refresh : Intent
        data object LoadMore : Intent
        data class OnConversationClick(val conversation: ChatConversation) : Intent
        data object OnNewChatClick : Intent
        data object ClearError : Intent
        data object Retry : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data class NavigateToConversation(
            val conversationId: String,
            val otherUserId: String?,
            val title: String?,
        ) : Effect

        data object NavigateToNewChat : Effect
    }
}
