package com.ranjan.somiq.chat.ui.newchat

import androidx.compose.runtime.Stable
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.BaseScreenError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.error_failed_to_create_conversation
import com.ranjan.somiq.core.resources.error_failed_to_search

object NewChatContract {
    sealed class ScreenError : BaseScreenError {
        data object SearchFailed : ScreenError()
        data object CreateConversationFailed : ScreenError()

        override fun toUiText(): UiText = when (this) {
            SearchFailed -> UiText.Resource(Res.string.error_failed_to_search)
            CreateConversationFailed -> UiText.Resource(Res.string.error_failed_to_create_conversation)
        }
    }

    @Stable
    data class UiState(
        val query: String = "",
        val users: List<ChatParticipant> = emptyList(),
        val recentContacts: List<ChatParticipant> = emptyList(),
        val isGroupMode: Boolean = false,
        val groupTitle: String = "",
        val selectedUsers: List<ChatParticipant> = emptyList(),
        val isSearching: Boolean = false,
        val isCreating: Boolean = false,
        val error: AppError? = null,
    ) {
        val canCreateGroup: Boolean get() = isGroupMode && selectedUsers.isNotEmpty() && !isCreating
        val displayedUsers: List<ChatParticipant> get() = if (query.isBlank()) recentContacts else users
    }

    sealed interface Intent : BaseUiIntent {
        data class OnQueryChange(val query: String) : Intent
        data object RetrySearch : Intent
        data object ToggleGroupMode : Intent
        data class OnGroupTitleChange(val title: String) : Intent
        data class OnUserClick(val user: ChatParticipant) : Intent
        data class OnRemoveSelectedUser(val userId: String) : Intent
        data object CreateGroup : Intent
        data object NavigateBack : Intent
    }

    sealed interface Effect : BaseUiEffect {
        data object NavigateBack : Effect
        data class NavigateToConversation(
            val conversationId: String,
            val otherUserId: String?,
            val title: String?,
        ) : Effect
    }
}
