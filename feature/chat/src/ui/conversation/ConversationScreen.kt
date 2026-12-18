package com.ranjan.somiq.chat.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.ui.components.ChatAvatar
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.UiState
import com.ranjan.somiq.core.presentation.component.AppAsyncImage
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_back
import com.ranjan.somiq.core.resources.chat_attach_image
import com.ranjan.somiq.core.resources.chat_close_preview
import com.ranjan.somiq.core.resources.chat_connecting
import com.ranjan.somiq.core.resources.chat_failed_tap_retry
import com.ranjan.somiq.core.resources.chat_group_default_title
import com.ranjan.somiq.core.resources.chat_group_members_count
import com.ranjan.somiq.core.resources.chat_image_preview_desc
import com.ranjan.somiq.core.resources.chat_message_placeholder
import com.ranjan.somiq.core.resources.chat_no_messages_yet
import com.ranjan.somiq.core.resources.chat_reconnecting
import com.ranjan.somiq.core.resources.chat_seen
import com.ranjan.somiq.core.resources.chat_send
import com.ranjan.somiq.core.resources.chat_sending
import com.ranjan.somiq.core.resources.chat_someone_typing
import com.ranjan.somiq.core.resources.chat_tap_to_retry
import com.ranjan.somiq.core.resources.chat_typing
import com.ranjan.somiq.core.resources.chat_video_call
import com.ranjan.somiq.core.resources.chat_voice_call
import com.ranjan.somiq.core.resources.chats
import com.ranjan.somiq.core.util.formatLocalTime
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val conv = uiState.conversation
    val fallbackTitle = stringResource(Res.string.chats)
    val fallbackGroupTitle = stringResource(Res.string.chat_group_default_title)
    val headerTitle = conv?.displayTitle(uiState.currentUserId, fallbackGroupTitle)
        ?: uiState.initialTitle
        ?: fallbackTitle
    val headerAvatarUrl = conv?.displayAvatarUrl(uiState.currentUserId)
    val isGroup = conv?.type == ConversationType.GROUP

    val subtitle = when {
        uiState.isTyping -> {
            if (isGroup && uiState.typingUserNames.isNotEmpty()) {
                stringResource(Res.string.chat_someone_typing, uiState.typingUserNames.first())
            } else {
                stringResource(Res.string.chat_typing)
            }
        }
        uiState.connectionState == SocketConnectionState.RECONNECTING ->
            stringResource(Res.string.chat_reconnecting)
        uiState.connectionState == SocketConnectionState.CONNECTING ->
            stringResource(Res.string.chat_connecting)
        isGroup ->
            stringResource(Res.string.chat_group_members_count, conv.participantIds.size)
        else ->
            conv?.otherParticipant(uiState.currentUserId)?.username?.let { "@$it" }.orEmpty()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { onIntent(Intent.NavigateBack) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChatAvatar(
                            imageUrl = headerAvatarUrl,
                            displayName = headerTitle,
                            isGroup = isGroup,
                            size = 38.dp,
                        )
                        Column {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.isTyping) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (!isGroup && (conv?.otherParticipantId(uiState.currentUserId) != null || uiState.targetUserId != null)) {
                        IconButton(onClick = { onIntent(Intent.StartVoiceCall) }) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = stringResource(Res.string.chat_voice_call),
                            )
                        }
                        IconButton(onClick = { onIntent(Intent.StartVideoCall) }) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = stringResource(Res.string.chat_video_call),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
            ) {
                when {
                    uiState.showLoading -> {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.showError -> {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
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

                    else -> {
                        val listState = rememberLazyListState()
                        val newestId = uiState.messages.firstOrNull()?.id
                        LaunchedEffect(newestId) {
                            if (newestId != null && listState.firstVisibleItemIndex <= 1) {
                                listState.animateScrollToItem(0)
                            }
                        }

                        if (uiState.messages.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.chat_no_messages_yet),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            val latestSentByMeId = uiState.messages.firstOrNull {
                                it.senderId == uiState.currentUserId && it.status == MessageStatus.SENT
                            }?.id
                            val participants = conv?.participants.orEmpty()

                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                reverseLayout = true,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(
                                    items = uiState.messages,
                                    key = { _, msg -> msg.id },
                                ) { index, message ->
                                    if (index >= uiState.messages.lastIndex - 3 && uiState.canLoadMore) {
                                        LaunchedEffect(message.id, uiState.nextCursor) {
                                            onIntent(Intent.LoadMore)
                                        }
                                    }

                                    val isFromMe = message.senderId == uiState.currentUserId
                                    val senderName = if (isGroup && !isFromMe) {
                                        participants.firstOrNull { it.id == message.senderId }?.name
                                    } else {
                                        null
                                    }
                                    val isSeen = isFromMe &&
                                        message.id == latestSentByMeId &&
                                        uiState.lastReadMessageIdByOthers != null &&
                                        uiState.lastReadMessageIdByOthers == message.id

                                    MessageBubble(
                                        message = message,
                                        isFromMe = isFromMe,
                                        senderName = senderName,
                                        isSeen = isSeen,
                                        onImageClick = { url -> onIntent(Intent.OpenImagePreview(url)) },
                                        onRetryClick = {
                                            val clientId = message.clientMessageId ?: message.id
                                            onIntent(Intent.RetryMessage(clientId))
                                        },
                                    )
                                }

                                if (uiState.isLoadingMore) {
                                    item(key = "loading_older") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                MessageComposer(
                    text = uiState.messageText,
                    canSend = uiState.canSend,
                    isUploading = uiState.isUploadingAttachment,
                    enabled = uiState.conversationId != null,
                    onTextChange = { onIntent(Intent.MessageTextChange(it)) },
                    onAttachImage = { onIntent(Intent.AttachImage) },
                    onSend = { onIntent(Intent.SendMessage) },
                )
            }
        }
    }

    uiState.previewImageUrl?.let { imageUrl ->
        ImagePreviewDialog(
            imageUrl = imageUrl,
            onDismiss = { onIntent(Intent.CloseImagePreview) },
        )
    }
}

@Composable
private fun MessageComposer(
    text: String,
    canSend: Boolean,
    isUploading: Boolean,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    onAttachImage: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onAttachImage,
                enabled = enabled && !isUploading,
            ) {
                if (isUploading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = stringResource(Res.string.chat_attach_image),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(Res.string.chat_message_placeholder)) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            )

            FilledIconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(Res.string.chat_send),
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isFromMe: Boolean,
    senderName: String?,
    isSeen: Boolean,
    onImageClick: (String) -> Unit,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isFromMe) 18.dp else 4.dp,
        bottomEnd = if (isFromMe) 4.dp else 18.dp,
    )
    val containerColor = when {
        message.status == MessageStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
        isFromMe -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        message.status == MessageStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        isFromMe -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start,
    ) {
        if (!senderName.isNullOrBlank()) {
            Text(
                text = senderName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
            )
        }

        Surface(
            shape = bubbleShape,
            color = containerColor,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .then(
                    if (message.status == MessageStatus.FAILED) {
                        Modifier.clickable(onClick = onRetryClick)
                    } else {
                        Modifier
                    }
                ),
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (message.type == MessageType.IMAGE) 6.dp else 12.dp,
                    vertical = if (message.type == MessageType.IMAGE) 6.dp else 8.dp,
                ),
            ) {
                when (message.type) {
                    MessageType.TEXT -> {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                    }

                    MessageType.IMAGE -> {
                        AppAsyncImage(
                            imageUrl = message.content,
                            contentDescription = stringResource(Res.string.chat_image_preview_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 240.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onImageClick(message.content) },
                        )
                    }

                    MessageType.AUDIO, MessageType.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (message.type == MessageType.AUDIO) {
                                    Icons.Default.AudioFile
                                } else {
                                    Icons.Default.AttachFile
                                },
                                contentDescription = null,
                                tint = contentColor,
                            )
                            Text(
                                text = message.content.substringAfterLast('/').ifBlank { message.content },
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val statusLabel = when {
                        message.status == MessageStatus.SENDING -> stringResource(Res.string.chat_sending)
                        message.status == MessageStatus.FAILED -> stringResource(Res.string.chat_failed_tap_retry)
                        else -> formatLocalTime(message.createdAtMillis)
                    }
                    if (message.status == MessageStatus.FAILED) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    if (statusLabel.isNotBlank()) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }

        if (isSeen) {
            Text(
                text = stringResource(Res.string.chat_seen),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun ImagePreviewDialog(
    imageUrl: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss),
        ) {
            AppAsyncImage(
                imageUrl = imageUrl,
                contentDescription = stringResource(Res.string.chat_image_preview_desc),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(Res.string.chat_close_preview),
                    tint = Color.White,
                )
            }
        }
    }
}

@Preview
@Composable
private fun ConversationScreenPreview() {
    ConversationScreen(
        uiState = UiState(
            conversationId = "conv-1",
            currentUserId = "u1",
            conversation = ChatConversation(
                id = "conv-1",
                type = ConversationType.DIRECT,
                createdAt = "2026-12-12T03:00:00Z",
                updatedAt = "2026-12-12T03:05:00Z",
                updatedAtMillis = 1_765_508_700_000L,
                participantIds = listOf("u1", "u2"),
                participants = listOf(ChatParticipant(id = "u2", name = "Maya Lin", username = "maya")),
            ),
            messages = listOf(
                ChatMessage(
                    id = "m2",
                    conversationId = "conv-1",
                    senderId = "u1",
                    content = "Sounds good! See you soon.",
                    type = MessageType.TEXT,
                    createdAt = "2026-12-12T03:05:00Z",
                    createdAtMillis = 1_765_508_700_000L,
                ),
                ChatMessage(
                    id = "m1",
                    conversationId = "conv-1",
                    senderId = "u2",
                    content = "Hey! Want to grab coffee?",
                    type = MessageType.TEXT,
                    createdAt = "2026-12-12T03:04:00Z",
                    createdAtMillis = 1_765_508_640_000L,
                ),
            ),
            lastReadMessageIdByOthers = "m2",
        ),
        onIntent = {},
    )
}
