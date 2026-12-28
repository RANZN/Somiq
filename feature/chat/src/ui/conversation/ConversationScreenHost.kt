package com.ranjan.somiq.chat.ui.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Effect
import com.ranjan.somiq.core.presentation.util.collectEffects
import kotlinx.coroutines.flow.MutableSharedFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

data class ConversationArgs(
    val conversationId: String? = null,
    val targetUserId: String? = null,
    val initialTitle: String? = null,
)

@Composable
fun ConversationScreenHost(
    conversationId: String? = null,
    targetUserId: String? = null,
    initialTitle: String? = null,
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

    ConversationScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
        scrollToIndexEvents = scrollToIndexEvents,
        modifier = modifier,
    )
}
