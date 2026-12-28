package com.ranjan.somiq.chat.conversation

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.chat.ui.conversation.ConversationArgs
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Effect
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.UiState
import com.ranjan.somiq.chat.ui.conversation.ConversationViewModel
import com.ranjan.somiq.core.presentation.util.collectEffects
import kotlinx.coroutines.flow.MutableSharedFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ConversationScreenHost(
    conversationId: String? = null,
    targetUserId: String? = null,
    initialTitle: String? = null,
    showBackButton: Boolean = true,
    enableSecondaryClickMenu: Boolean = false,
    onLongPressHaptic: (() -> Unit)? = null,
    listOverlay: (@Composable BoxScope.(LazyListState) -> Unit)? = null,
    onSystemBackEffect: (@Composable (UiState, (Intent) -> Unit) -> Unit)? = null,
    onNavigateBack: () -> Unit = {},
    onStartVoiceCall: (userId: String, userName: String) -> Unit = { _, _ -> },
    onStartVideoCall: (userId: String, userName: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val viewModel: ConversationViewModel = koinViewModel(
        key = "${conversationId.orEmpty()}_${targetUserId.orEmpty()}",
        parameters = {
            parametersOf(
                ConversationArgs(
                    conversationId = conversationId,
                    targetUserId = targetUserId,
                    initialTitle = initialTitle,
                )
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollToIndexEvents = remember { MutableSharedFlow<Int>(extraBufferCapacity = 8) }

    viewModel.collectEffects { effect ->
        when (effect) {
            Effect.NavigateBack -> onNavigateBack()
            is Effect.ScrollToMessageIndex -> scrollToIndexEvents.tryEmit(effect.index)
            is Effect.StartVoiceCall -> onStartVoiceCall(effect.userId, effect.userName)
            is Effect.StartVideoCall -> onStartVideoCall(effect.userId, effect.userName)
        }
    }

    onSystemBackEffect?.invoke(uiState, viewModel::handleIntent)

    ConversationScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
        scrollToIndexEvents = scrollToIndexEvents,
        showBackButton = showBackButton,
        enableSecondaryClickMenu = enableSecondaryClickMenu,
        onLongPressHaptic = onLongPressHaptic,
        listOverlay = listOverlay,
        modifier = modifier,
    )
}
