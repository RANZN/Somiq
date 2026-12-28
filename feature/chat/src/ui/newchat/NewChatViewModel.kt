package com.ranjan.somiq.chat.ui.newchat

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.usecase.CreateConversationUseCase
import com.ranjan.somiq.chat.domain.usecase.GetConversationsUseCase
import com.ranjan.somiq.chat.domain.usecase.SearchChatUsersUseCase
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.Effect
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.Intent
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.ScreenError
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.UiState
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_select_at_least_one_user
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class NewChatViewModel(
    private val searchChatUsersUseCase: SearchChatUsersUseCase,
    private val createConversationUseCase: CreateConversationUseCase,
    private val getConversationsUseCase: GetConversationsUseCase,
    private val authStateManager: AuthStateManager,
) : BaseViewModel<Intent, Effect>() {

    val uiState: StateFlow<UiState>
        field = MutableStateFlow(UiState())

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            val currentUserId = authStateManager.getUserId()
            getConversationsUseCase.conversations.collect { conversations ->
                val contacts = conversations
                    .flatMap { it.participants }
                    .filter { it.id != currentUserId }
                    .distinctBy { it.id }
                uiState.update { it.copy(recentContacts = contacts) }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        when (intent) {
            is Intent.OnQueryChange -> onQueryChanged(intent.query)
            Intent.RetrySearch -> onQueryChanged(uiState.value.query)
            Intent.ToggleGroupMode -> uiState.update {
                it.copy(
                    isGroupMode = !it.isGroupMode,
                    selectedUsers = emptyList(),
                    groupTitle = "",
                )
            }

            is Intent.OnGroupTitleChange -> uiState.update { it.copy(groupTitle = intent.title) }
            is Intent.OnUserClick -> onUserClicked(intent.user)
            is Intent.OnRemoveSelectedUser -> uiState.update { state ->
                state.copy(selectedUsers = state.selectedUsers.filterNot { it.id == intent.userId })
            }

            Intent.CreateGroup -> createGroupConversation()
            Intent.NavigateBack -> emitEffect(Effect.NavigateBack)
        }
    }

    private fun onQueryChanged(query: String) {
        uiState.update { it.copy(query = query, error = null) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            uiState.update { it.copy(users = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS.milliseconds)
            uiState.update { it.copy(isSearching = true, error = null) }
            searchChatUsersUseCase(trimmed).fold(
                onSuccess = { users ->
                    uiState.update { it.copy(users = users, isSearching = false, error = null) }
                },
                onFailure = { e ->
                    uiState.update {
                        it.copy(
                            isSearching = false,
                            error = e.toAppError(ScreenError.SearchFailed),
                        )
                    }
                },
            )
        }
    }

    private fun onUserClicked(user: ChatParticipant) {
        val state = uiState.value
        if (state.isGroupMode) {
            val alreadySelected = state.selectedUsers.any { it.id == user.id }
            uiState.update { current ->
                current.copy(
                    selectedUsers = if (alreadySelected) {
                        current.selectedUsers.filterNot { it.id == user.id }
                    } else {
                        current.selectedUsers + user
                    }
                )
            }
            return
        }

        if (state.isCreating) return
        viewModelScope.launch {
            val uid = authStateManager.getUserId()
            getConversationsUseCase.findLocalDirect(user.id)?.let { localConv ->
                emitEffect(
                    Effect.NavigateToConversation(
                        conversationId = localConv.id,
                        otherUserId = user.id,
                        title = localConv.displayTitle(uid).ifBlank { user.name },
                    )
                )
                return@launch
            }
            uiState.update { it.copy(isCreating = true) }
            createConversationUseCase.direct(user.id).fold(
                onSuccess = { conv ->
                    uiState.update { it.copy(isCreating = false) }
                    emitEffect(
                        Effect.NavigateToConversation(
                            conversationId = conv.id,
                            otherUserId = user.id,
                            title = conv.displayTitle(uid).ifBlank { user.name },
                        )
                    )
                },
                onFailure = { e ->
                    uiState.update { it.copy(isCreating = false) }
                    showSnackbar(e.toAppError(ScreenError.CreateConversationFailed))
                },
            )
        }
    }

    private fun createGroupConversation() {
        val state = uiState.value
        if (state.isCreating) return
        if (state.selectedUsers.isEmpty()) {
            showSnackbar(UiText.Resource(Res.string.chat_select_at_least_one_user))
            return
        }
        viewModelScope.launch {
            uiState.update { it.copy(isCreating = true) }
            createConversationUseCase.group(
                title = state.groupTitle,
                participantIds = state.selectedUsers.map { it.id },
            ).fold(
                onSuccess = { conv ->
                    val uid = authStateManager.getUserId()
                    uiState.update { it.copy(isCreating = false) }
                    emitEffect(
                        Effect.NavigateToConversation(
                            conversationId = conv.id,
                            otherUserId = null,
                            title = conv.displayTitle(uid),
                        )
                    )
                },
                onFailure = { e ->
                    uiState.update { it.copy(isCreating = false) }
                    showSnackbar(e.toAppError(ScreenError.CreateConversationFailed))
                },
            )
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}
