package com.ranjan.somiq.chat.newchat

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.Effect
import com.ranjan.somiq.chat.ui.newchat.NewChatViewModel
import com.ranjan.somiq.core.presentation.util.collectEffects
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NewChatScreenHost(
    onNavigateBack: () -> Unit = {},
    onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit = { _, _, _ -> },
    listOverlay: (@Composable BoxScope.(LazyListState) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val viewModel: NewChatViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    viewModel.collectEffects { effect ->
        when (effect) {
            Effect.NavigateBack -> onNavigateBack()
            is Effect.NavigateToConversation -> onNavigateToConversation(
                effect.conversationId,
                effect.otherUserId,
                effect.title,
            )
        }
    }

    NewChatScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
        listOverlay = listOverlay,
        modifier = modifier,
    )
}
