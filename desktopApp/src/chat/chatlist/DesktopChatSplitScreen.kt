package com.ranjan.somiq.chat.chatlist

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.chat.conversation.ConversationScreenHost
import com.ranjan.somiq.chat.newchat.NewChatScreenHost
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Effect
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Intent
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig
import com.ranjan.somiq.core.presentation.util.collectEffects
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_desktop_empty_subtitle
import com.ranjan.somiq.core.resources.chat_desktop_empty_title
import com.ranjan.somiq.core.resources.chat_new_message
import com.ranjan.somiq.core.resources.chat_start_conversation
import com.ranjan.somiq.core.resources.chats
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopChatSplitHost(
    onConfigureUi: (ScreenUiConfig) -> Unit = {},
    onStartVoiceCall: (userId: String, userName: String) -> Unit = { _, _ -> },
    onStartVideoCall: (userId: String, userName: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val viewModel: ChatListViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var selectedConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTargetUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewChatPane by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onConfigureUi(ScreenUiConfig())
    }

    viewModel.collectEffects { effect ->
        when (effect) {
            is Effect.NavigateToConversation -> {
                showNewChatPane = false
                selectedConversationId = effect.conversationId
                selectedTargetUserId = effect.otherUserId
                selectedTitle = effect.title
            }
            Effect.NavigateToNewChat -> {
                showNewChatPane = true
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .fillMaxHeight(),
        ) {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.chats),
                        style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = (-0.5).sp),
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.handleIntent(Intent.Refresh) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.handleIntent(Intent.OnNewChatClick) },
                        modifier = Modifier.testTag("chat_new_fab"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(Res.string.chat_new_message),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            ChatListScreen(
                uiState = uiState,
                onIntent = viewModel::handleIntent,
                selectedConversationId = selectedConversationId,
                contentPaddingBottom = 24.dp,
                listOverlay = { listState ->
                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(listState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }

        VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            when {
                showNewChatPane -> {
                    NewChatScreenHost(
                        onNavigateBack = { showNewChatPane = false },
                        onNavigateToConversation = { conversationId, otherUserId, title ->
                            showNewChatPane = false
                            selectedConversationId = conversationId
                            selectedTargetUserId = otherUserId
                            selectedTitle = title
                        },
                        listOverlay = { listState ->
                            VerticalScrollbar(
                                adapter = rememberScrollbarAdapter(listState),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                selectedConversationId != null || selectedTargetUserId != null -> {
                    ConversationScreenHost(
                        conversationId = selectedConversationId,
                        targetUserId = selectedTargetUserId,
                        initialTitle = selectedTitle,
                        showBackButton = false,
                        enableSecondaryClickMenu = true,
                        listOverlay = { listState ->
                            VerticalScrollbar(
                                adapter = rememberScrollbarAdapter(listState),
                                reverseLayout = true,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                            )
                        },
                        onNavigateBack = {
                            selectedConversationId = null
                            selectedTargetUserId = null
                            selectedTitle = null
                        },
                        onStartVoiceCall = onStartVoiceCall,
                        onStartVideoCall = onStartVideoCall,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(Res.string.chat_desktop_empty_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(Res.string.chat_desktop_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(onClick = { showNewChatPane = true }) {
                            Text(stringResource(Res.string.chat_start_conversation))
                        }
                    }
                }
            }
        }
    }
}
