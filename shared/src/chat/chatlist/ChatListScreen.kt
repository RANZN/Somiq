package com.ranjan.somiq.chat.chatlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.chat.components.ChatAvatar
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.ui.buildChatListPreview
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.Intent
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract.UiState
import com.ranjan.somiq.chat.ui.formatChatTimestamp
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.core.presentation.model.asString
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_connecting
import com.ranjan.somiq.core.resources.chat_group_default_title
import com.ranjan.somiq.core.resources.chat_no_conversations
import com.ranjan.somiq.core.resources.chat_no_conversations_subtitle
import com.ranjan.somiq.core.resources.chat_reconnecting
import com.ranjan.somiq.core.resources.chat_start_conversation
import com.ranjan.somiq.core.resources.chat_tap_to_retry
import com.ranjan.somiq.core.resources.chat_you_prefix
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    selectedConversationId: String? = null,
    contentPaddingBottom: Dp = 88.dp,
    listOverlay: (@Composable BoxScope.(LazyListState) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            if (uiState.connectionState == SocketConnectionState.RECONNECTING ||
                uiState.connectionState == SocketConnectionState.CONNECTING
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (uiState.connectionState == SocketConnectionState.RECONNECTING) {
                            stringResource(Res.string.chat_reconnecting)
                        } else {
                            stringResource(Res.string.chat_connecting)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }

            when {
                uiState.showLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                uiState.showError -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .padding(24.dp)
                                .clickable { onIntent(Intent.Retry) },
                        ) {
                            Text(
                                text = uiState.error?.asString().orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(Res.string.chat_tap_to_retry),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                uiState.isEmpty -> {
                    PullToRefreshBox(
                        isRefreshing = uiState.refreshing,
                        onRefresh = { onIntent(Intent.Refresh) },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(Res.string.chat_no_conversations),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(Res.string.chat_no_conversations_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(onClick = { onIntent(Intent.OnNewChatClick) }) {
                                    Text(stringResource(Res.string.chat_start_conversation))
                                }
                            }
                        }
                    }
                }

                else -> {
                    val listState = rememberLazyListState()
                    PullToRefreshBox(
                        isRefreshing = uiState.refreshing,
                        onRefresh = { onIntent(Intent.Refresh) },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().testTag("chat_list"),
                                contentPadding = PaddingValues(bottom = contentPaddingBottom),
                            ) {
                                itemsIndexed(
                                    items = uiState.conversations,
                                    key = { _, item -> item.id },
                                ) { index, conversation ->
                                    if (index >= uiState.conversations.lastIndex - 3 && uiState.canLoadMore) {
                                        LaunchedEffect(conversation.id, uiState.nextCursor) {
                                            onIntent(Intent.LoadMore)
                                        }
                                    }

                                    ConversationItem(
                                        conversation = conversation,
                                        currentUserId = uiState.currentUserId,
                                        isTyping = conversation.id in uiState.typingConversations,
                                        isSelected = conversation.id == selectedConversationId,
                                        onClick = { onIntent(Intent.OnConversationClick(conversation)) },
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                }

                                if (uiState.isLoadingMore) {
                                    item(key = "loading_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                            }
                            listOverlay?.invoke(this, listState)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationItem(
    conversation: ChatConversation,
    currentUserId: String?,
    isTyping: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fallbackGroupTitle = stringResource(Res.string.chat_group_default_title)
    val title = conversation.displayTitle(
        currentUserId = currentUserId,
        fallbackGroupTitle = fallbackGroupTitle,
    )
    val avatarUrl = conversation.displayAvatarUrl(currentUserId)
    val lastMsg = conversation.lastMessage
    val previewModel = buildChatListPreview(
        lastMsg = lastMsg,
        currentUserId = currentUserId,
        isTyping = isTyping,
    )
    val rawPreview = previewModel.rawText.asString()
    val preview = if (previewModel.prependYouPrefix && rawPreview.isNotBlank()) {
        stringResource(Res.string.chat_you_prefix, rawPreview)
    } else {
        rawPreview
    }
    val timeLabel = formatChatTimestamp(
        epochMillis = lastMsg?.createdAtMillis?.takeIf { it > 0L } ?: conversation.updatedAtMillis,
    )
    val hasUnread = conversation.unreadCount > 0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.background
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChatAvatar(
            imageUrl = avatarUrl,
            displayName = title,
            isGroup = conversation.type == ConversationType.GROUP,
            size = 50.dp,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasUnread) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        isTyping -> MaterialTheme.colorScheme.primary
                        hasUnread -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (hasUnread || isTyping) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                if (hasUnread) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun ChatListScreenPreview() {
    ChatListScreen(
        uiState = UiState(
            currentUserId = "me",
            conversations = listOf(
                ChatConversation(
                    id = "conv-1",
                    type = ConversationType.DIRECT,
                    createdAt = "2026-12-12T03:00:00Z",
                    updatedAt = "2026-12-12T03:05:00Z",
                    updatedAtMillis = 1_765_508_700_000L,
                    participantIds = listOf("me", "u2"),
                    participants = listOf(ChatParticipant(id = "u2", name = "Alex Rivera", username = "alex")),
                    lastMessage = ChatMessage(
                        id = "m1",
                        conversationId = "conv-1",
                        senderId = "u2",
                        content = "Hey! Ready for the demo?",
                        type = MessageType.TEXT,
                        createdAt = "2026-12-12T03:05:00Z",
                        createdAtMillis = 1_765_508_700_000L,
                    ),
                    unreadCount = 2,
                )
            ),
        ),
        onIntent = {},
    )
}
