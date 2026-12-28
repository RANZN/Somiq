package com.ranjan.somiq.chat.chatlist

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Effect
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Intent
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig
import com.ranjan.somiq.core.presentation.util.collectEffects
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_new_message
import com.ranjan.somiq.core.resources.chats
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreenHost(
    onConfigureUi: (ScreenUiConfig) -> Unit = {},
    onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit = { _, _, _ -> },
    onNewChat: () -> Unit = {},
) {
    val viewModel: ChatListViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    viewModel.collectEffects { effect ->
        when (effect) {
            is Effect.NavigateToConversation -> onNavigateToConversation(
                effect.conversationId,
                effect.otherUserId,
                effect.title,
            )
            Effect.NavigateToNewChat -> onNewChat()
        }
    }

    val config = remember {
        ScreenUiConfig(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(Res.string.chats),
                            style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = (-0.5).sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            fab = {
                FloatingActionButton(
                    onClick = { viewModel.handleIntent(Intent.OnNewChatClick) },
                    modifier = Modifier.testTag("chat_new_fab"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(Res.string.chat_new_message),
                    )
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        onConfigureUi(config)
    }

    ChatListScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
    )
}
