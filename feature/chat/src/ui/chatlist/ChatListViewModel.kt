package com.ranjan.somiq.chat.ui.chatlist

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.chat.domain.usecase.ChatRealtimeUseCase
import com.ranjan.somiq.chat.domain.usecase.GetConversationsUseCase
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Effect
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Intent
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.ScreenError
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.UiState
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatListViewModel(
    private val getConversationsUseCase: GetConversationsUseCase,
    private val chatRealtimeUseCase: ChatRealtimeUseCase,
    private val authStateManager: AuthStateManager,
) : BaseViewModel<Intent, Effect>() {

    val uiState: StateFlow<UiState>
        field = MutableStateFlow(UiState())

    init {
        chatRealtimeUseCase.ensureSocketStarted()
        observeRepositoryState()
        handleIntent(Intent.LoadConversations)
    }

    private fun observeRepositoryState() {
        viewModelScope.launch {
            authStateManager.userId.collect { uid ->
                uiState.update { it.copy(currentUserId = uid) }
            }
        }
        viewModelScope.launch {
            getConversationsUseCase.conversations.collect { list ->
                uiState.update {
                    val effective = list.ifEmpty { it.conversations }
                    it.copy(
                        conversations = effective,
                        error = if (effective.isNotEmpty()) null else it.error,
                    )
                }
            }
        }
        viewModelScope.launch {
            chatRealtimeUseCase.typingByConversation.collect { typingMap ->
                uiState.update {
                    it.copy(typingConversations = typingMap.filterValues { users -> users.isNotEmpty() }.keys)
                }
            }
        }
        viewModelScope.launch {
            chatRealtimeUseCase.connectionState.collect { state ->
                uiState.update { it.copy(connectionState = state) }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        when (intent) {
            is Intent.LoadConversations -> loadConversations()
            is Intent.Refresh -> refresh()
            is Intent.LoadMore -> loadMore()
            is Intent.OnConversationClick -> {
                val conv = intent.conversation
                val currentUserId = uiState.value.currentUserId
                emitEffect(
                    Effect.NavigateToConversation(
                        conversationId = conv.id,
                        otherUserId = conv.otherParticipantId(currentUserId),
                        title = conv.displayTitle(currentUserId),
                    )
                )
            }
            is Intent.OnNewChatClick -> emitEffect(Effect.NavigateToNewChat)
            is Intent.ClearError -> uiState.update { it.copy(error = null) }
            is Intent.Retry -> {
                uiState.update { it.copy(error = null) }
                loadConversations()
            }
        }
    }

    private fun loadConversations() {
        if (uiState.value.isLoading) return
        viewModelScope.launch {
            val uid = authStateManager.getUserId()
            val cached = getConversationsUseCase.conversations.value
                .ifEmpty { getConversationsUseCase.getLocalSnapshot() }
            uiState.update {
                it.copy(
                    conversations = if (cached.isNotEmpty()) cached else it.conversations,
                    isLoading = cached.isEmpty() && it.conversations.isEmpty(),
                    error = null,
                    currentUserId = uid,
                )
            }
            getConversationsUseCase(limit = PAGE_LIMIT, after = null, refresh = true)
                .onSuccess { page ->
                    uiState.update {
                        it.copy(
                            isLoading = false,
                            nextCursor = page.nextCursor,
                            error = null,
                        )
                    }
                }
                .onFailure { e ->
                    uiState.update {
                        it.copy(
                            isLoading = false,
                            error = if (it.conversations.isEmpty()) {
                                e.toAppError(ScreenError.LoadChatsFailed)
                            } else {
                                null
                            },
                        )
                    }
                }
        }
    }

    private fun refresh() {
        if (uiState.value.refreshing) return
        viewModelScope.launch {
            uiState.update { it.copy(refreshing = true, error = null) }
            chatRealtimeUseCase.connectNow()
            getConversationsUseCase(limit = PAGE_LIMIT, after = null, refresh = true)
                .onSuccess { page ->
                    uiState.update {
                        it.copy(
                            refreshing = false,
                            nextCursor = page.nextCursor,
                            error = null,
                        )
                    }
                }
                .onFailure { e ->
                    val appError = e.toAppError(ScreenError.RefreshChatsFailed)
                    uiState.update { it.copy(refreshing = false, error = if (it.conversations.isEmpty()) appError else null) }
                    showSnackbar(appError)
                }
        }
    }

    private fun loadMore() {
        val state = uiState.value
        val cursor = state.nextCursor ?: return
        if (!state.canLoadMore) return

        viewModelScope.launch {
            uiState.update { it.copy(isLoadingMore = true) }
            getConversationsUseCase(limit = PAGE_LIMIT, after = cursor, refresh = false)
                .onSuccess { page ->
                    uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            nextCursor = page.nextCursor,
                        )
                    }
                }
                .onFailure { e ->
                    uiState.update { it.copy(isLoadingMore = false) }
                    showSnackbar(e.toAppError(ScreenError.LoadChatsFailed))
                }
        }
    }

    private companion object {
        const val PAGE_LIMIT = 20
    }
}
