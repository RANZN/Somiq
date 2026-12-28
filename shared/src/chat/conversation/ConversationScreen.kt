package com.ranjan.somiq.chat.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.components.ChatAvatar
import com.ranjan.somiq.chat.ui.CHAT_QUICK_REACTIONS
import com.ranjan.somiq.chat.ui.computeDateHeaderEpoch
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.UiState
import com.ranjan.somiq.chat.ui.formatConversationSubtitleUiText
import com.ranjan.somiq.chat.ui.groupSenderName
import com.ranjan.somiq.chat.ui.isSameMessageCluster
import com.ranjan.somiq.chat.ui.latestSentMessageIdBy
import com.ranjan.somiq.core.presentation.component.AppAsyncImage
import com.ranjan.somiq.core.presentation.component.normalizeMediaUrl
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.core.presentation.model.asString
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_back
import com.ranjan.somiq.core.resources.chat_attach_media
import com.ranjan.somiq.core.resources.chat_cancel
import com.ranjan.somiq.core.resources.chat_cancel_upload
import com.ranjan.somiq.core.resources.chat_close_preview
import com.ranjan.somiq.core.resources.chat_connecting
import com.ranjan.somiq.core.resources.chat_copy
import com.ranjan.somiq.core.resources.chat_delete
import com.ranjan.somiq.core.resources.chat_edit
import com.ranjan.somiq.core.resources.chat_edited
import com.ranjan.somiq.core.resources.chat_editing_message
import com.ranjan.somiq.core.resources.chat_failed_tap_retry
import com.ranjan.somiq.core.resources.chat_group_default_title
import com.ranjan.somiq.core.resources.chat_group_members_count
import com.ranjan.somiq.core.resources.chat_image_preview_desc
import com.ranjan.somiq.core.resources.chat_media_audio
import com.ranjan.somiq.core.resources.chat_media_file
import com.ranjan.somiq.core.resources.chat_media_image
import com.ranjan.somiq.core.resources.chat_media_video
import com.ranjan.somiq.core.resources.chat_message_deleted
import com.ranjan.somiq.core.resources.chat_message_placeholder
import com.ranjan.somiq.core.resources.chat_no_messages_yet
import com.ranjan.somiq.core.resources.chat_open_video
import com.ranjan.somiq.core.resources.chat_reconnecting
import com.ranjan.somiq.core.resources.chat_reply
import com.ranjan.somiq.core.resources.chat_replying_to
import com.ranjan.somiq.core.resources.chat_save_edit
import com.ranjan.somiq.core.resources.chat_scroll_to_bottom
import com.ranjan.somiq.core.resources.chat_seen
import com.ranjan.somiq.core.resources.chat_selected_count
import com.ranjan.somiq.core.resources.chat_send
import com.ranjan.somiq.core.resources.chat_sending
import com.ranjan.somiq.core.resources.chat_someone_typing
import com.ranjan.somiq.core.resources.chat_tap_to_retry
import com.ranjan.somiq.core.resources.chat_today
import com.ranjan.somiq.core.resources.chat_typing
import com.ranjan.somiq.core.resources.chat_video_attachment_desc
import com.ranjan.somiq.core.resources.chat_video_call
import com.ranjan.somiq.core.resources.chat_voice_call
import com.ranjan.somiq.core.resources.chat_yesterday
import com.ranjan.somiq.core.resources.chat_you_label
import com.ranjan.somiq.core.resources.chats
import com.ranjan.somiq.core.util.formatLocalDayLabel
import com.ranjan.somiq.core.util.formatLocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    scrollToIndexEvents: Flow<Int> = emptyFlow(),
    showBackButton: Boolean = true,
    enableSecondaryClickMenu: Boolean = false,
    onLongPressHaptic: (() -> Unit)? = null,
    listOverlay: (@Composable BoxScope.(LazyListState) -> Unit)? = null,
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

    val subtitle = formatConversationSubtitleUiText(
        conversation = conv,
        currentUserId = uiState.currentUserId,
        isTyping = uiState.isTyping,
        typingUserNames = uiState.typingUserNames,
        connectionState = uiState.connectionState,
        isLoading = uiState.isLoading,
    )?.asString().orEmpty()

    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var selectedAnchorRect by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(uiState.selectedActionMessage) {
        if (uiState.selectedActionMessage == null) {
            selectedAnchorRect = null
        }
    }

    LaunchedEffect(scrollToIndexEvents) {
        scrollToIndexEvents.collect { index ->
            if (index >= 0) {
                listState.animateScrollToItem(index)
            }
        }
    }

    val selectedMessage = uiState.selectedActionMessage

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    when {
                        uiState.previewImageUrl != null -> {
                            onIntent(Intent.CloseImagePreview)
                            true
                        }
                        selectedMessage != null -> {
                            onIntent(Intent.DismissMessageActions)
                            true
                        }
                        uiState.editingMessage != null -> {
                            onIntent(Intent.CancelEdit)
                            true
                        }
                        uiState.replyingTo != null -> {
                            onIntent(Intent.CancelReply)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (selectedMessage != null) {
                    val isMine = selectedMessage.senderId == uiState.currentUserId
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { onIntent(Intent.DismissMessageActions) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(Res.string.chat_cancel),
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(Res.string.chat_selected_count, 1),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        actions = {
                            IconButton(onClick = { onIntent(Intent.StartReply(selectedMessage)) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = stringResource(Res.string.chat_reply),
                                )
                            }
                            if (selectedMessage.type == MessageType.TEXT && selectedMessage.content.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(selectedMessage.content))
                                        onIntent(Intent.CopiedMessage)
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = stringResource(Res.string.chat_copy),
                                    )
                                }
                            }
                            if (isMine && selectedMessage.type == MessageType.TEXT) {
                                IconButton(onClick = { onIntent(Intent.StartEdit(selectedMessage)) }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(Res.string.chat_edit),
                                    )
                                }
                            }
                            if (isMine) {
                                IconButton(onClick = { onIntent(Intent.DeleteMessage(selectedMessage)) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = stringResource(Res.string.chat_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    )
                } else {
                    TopAppBar(
                        navigationIcon = {
                            if (showBackButton) {
                                IconButton(onClick = { onIntent(Intent.NavigateBack) }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(Res.string.action_back),
                                    )
                                }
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
                }
            },
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .onGloballyPositioned { coords ->
                        rootSize = coords.size
                        rootOrigin = coords.positionInRoot()
                    }
                    .imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when {
                            uiState.showError -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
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

                            uiState.messages.isEmpty() && uiState.isLoading -> {
                                Box(modifier = Modifier.fillMaxSize())
                            }

                            uiState.messages.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.chat_no_messages_yet),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            else -> {
                                val newestId = uiState.messages.firstOrNull()?.id
                                LaunchedEffect(newestId) {
                                    if (newestId != null && listState.firstVisibleItemIndex <= 1) {
                                        listState.animateScrollToItem(0)
                                    }
                                }

                                val latestSentByMeId = uiState.messages.latestSentMessageIdBy(uiState.currentUserId)
                                val todayLabel = stringResource(Res.string.chat_today)
                                val yesterdayLabel = stringResource(Res.string.chat_yesterday)

                                Box(modifier = Modifier.fillMaxSize()) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize().testTag("conversation_message_list"),
                                        reverseLayout = true,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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

                                            val olderMessage = uiState.messages.getOrNull(index + 1)
                                            val dateHeaderEpoch = computeDateHeaderEpoch(message, olderMessage)
                                            val sameClusterAsOlder = isSameMessageCluster(
                                                message = message,
                                                olderMessage = olderMessage,
                                                hasDateHeader = dateHeaderEpoch != null,
                                            )

                                            val isFromMe = message.senderId == uiState.currentUserId
                                            val senderName = conv.groupSenderName(
                                                message = message,
                                                isFromMe = isFromMe,
                                                sameClusterAsOlder = sameClusterAsOlder,
                                            )
                                            val isSeen = isFromMe &&
                                                message.id == latestSentByMeId &&
                                                uiState.lastReadMessageIdByOthers == message.id

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = if (sameClusterAsOlder) 2.dp else 8.dp),
                                            ) {
                                                if (dateHeaderEpoch != null) {
                                                    DateDividerChip(
                                                        label = formatLocalDayLabel(
                                                            epochMillis = dateHeaderEpoch,
                                                            todayLabel = todayLabel,
                                                            yesterdayLabel = yesterdayLabel,
                                                        )
                                                    )
                                                }

                                                MessageBubbleRow(
                                                    message = message,
                                                    isFromMe = isFromMe,
                                                    currentUserId = uiState.currentUserId,
                                                    senderName = senderName,
                                                    isSeen = isSeen,
                                                    isHighlighted = uiState.highlightedMessageId == message.id ||
                                                        selectedMessage?.id == message.id,
                                                    enableSecondaryClickMenu = enableSecondaryClickMenu,
                                                    onLongPressHaptic = onLongPressHaptic,
                                                    onImageClick = { url -> onIntent(Intent.OpenImagePreview(url)) },
                                                    onVideoClick = { url ->
                                                        normalizeMediaUrl(url)?.let { resolved ->
                                                            runCatching { uriHandler.openUri(resolved) }
                                                        }
                                                    },
                                                    onRetryClick = {
                                                        val clientId = message.clientMessageId ?: message.id
                                                        onIntent(Intent.RetryMessage(clientId))
                                                    },
                                                    onCancelUpload = {
                                                        val clientId = message.clientMessageId ?: message.id
                                                        onIntent(Intent.CancelMediaUpload(clientId))
                                                    },
                                                    onOpenActions = { bounds ->
                                                        selectedAnchorRect = bounds
                                                        onIntent(Intent.OpenMessageActions(message))
                                                    },
                                                    onSwipeToReply = { onIntent(Intent.StartReply(message)) },
                                                    onToggleReaction = { emoji ->
                                                        onIntent(Intent.ToggleReaction(message.id, emoji))
                                                    },
                                                    onReplyQuoteClick = { targetId ->
                                                        onIntent(Intent.JumpToMessage(targetId))
                                                    },
                                                )
                                            }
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
                                    listOverlay?.invoke(this, listState)
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = fadeIn() + scaleIn(),
                            exit = fadeOut() + scaleOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
                        ) {
                            SmallFloatingActionButton(
                                onClick = {
                                    coroutineScope.launch { listState.animateScrollToItem(0) }
                                },
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = stringResource(Res.string.chat_scroll_to_bottom),
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    val youLabel = stringResource(Res.string.chat_you_label)
                    val activeBannerUser = uiState.replyingTo?.let { replyMsg ->
                        if (replyMsg.senderId == uiState.currentUserId) {
                            youLabel
                        } else {
                            conv?.participants
                                ?.firstOrNull { it.id == replyMsg.senderId }
                                ?.name
                                ?.takeIf { it.isNotBlank() }
                                ?: headerTitle
                        }
                    }

                    ComposerBanner(
                        replyingTo = uiState.replyingTo,
                        replyingToName = activeBannerUser.orEmpty(),
                        editingMessage = uiState.editingMessage,
                        onCancelReply = { onIntent(Intent.CancelReply) },
                        onCancelEdit = { onIntent(Intent.CancelEdit) },
                    )

                    MessageComposer(
                        text = uiState.messageText,
                        canSend = uiState.canSend,
                        isUploading = uiState.isUploadingAttachment,
                        isEditing = uiState.isEditing,
                        enabled = uiState.conversationId != null,
                        onTextChange = { onIntent(Intent.MessageTextChange(it)) },
                        onAttachImage = { onIntent(Intent.AttachImage) },
                        onSend = { onIntent(Intent.SendMessage) },
                    )
                }

                if (selectedMessage != null && selectedAnchorRect != null) {
                    val anchorInBox = selectedAnchorRect!!.translate(-rootOrigin.x, -rootOrigin.y)
                    HoveredReactionOverlay(
                        message = selectedMessage,
                        currentUserId = uiState.currentUserId,
                        anchorBounds = anchorInBox,
                        containerSize = rootSize,
                        onDismiss = { onIntent(Intent.DismissMessageActions) },
                        onReactionSelected = { emoji ->
                            onIntent(Intent.ToggleReaction(selectedMessage.id, emoji))
                        },
                    )
                }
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
private fun HoveredReactionOverlay(
    message: ChatMessage,
    currentUserId: String?,
    anchorBounds: Rect,
    containerSize: IntSize,
    onDismiss: () -> Unit,
    onReactionSelected: (String) -> Unit,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 12.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val topBarGuardPx = marginPx
    var pillSize by remember { mutableStateOf(IntSize.Zero) }
    val backdropInteraction = remember { MutableInteractionSource() }
    val isMine = message.senderId == currentUserId

    val maxX = (containerSize.width - pillSize.width - marginPx).coerceAtLeast(marginPx)
    val rawX = if (isMine) {
        anchorBounds.right.roundToInt() - pillSize.width
    } else {
        anchorBounds.left.roundToInt()
    }
    val offsetX = rawX.coerceIn(marginPx, maxX)

    val aboveY = anchorBounds.top.roundToInt() - pillSize.height - gapPx
    val belowY = anchorBounds.bottom.roundToInt() + gapPx
    val maxY = (containerSize.height - pillSize.height - marginPx).coerceAtLeast(topBarGuardPx)
    val offsetY = if (aboveY >= topBarGuardPx) aboveY else belowY.coerceIn(topBarGuardPx, maxY)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .offset { IntOffset(offsetX, offsetY) }
                .onSizeChanged { pillSize = it }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CHAT_QUICK_REACTIONS.forEach { emoji ->
                    val alreadyReacted = message.reactions
                        .firstOrNull { it.emoji == emoji }
                        ?.isReactedBy(currentUserId) == true
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (alreadyReacted) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .clickable { onReactionSelected(emoji) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateDividerChip(label: String) {
    if (label.isBlank()) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ComposerBanner(
    replyingTo: ChatMessage?,
    replyingToName: String,
    editingMessage: ChatMessage?,
    onCancelReply: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    val active = editingMessage != null || replyingTo != null
    AnimatedVisibility(visible = active) {
        val previewText = when {
            editingMessage != null -> editingMessage.content
            replyingTo == null -> ""
            replyingTo.type == MessageType.IMAGE -> stringResource(Res.string.chat_media_image)
            replyingTo.type == MessageType.VIDEO -> stringResource(Res.string.chat_media_video)
            replyingTo.type == MessageType.AUDIO -> stringResource(Res.string.chat_media_audio)
            replyingTo.type == MessageType.FILE -> stringResource(Res.string.chat_media_file)
            else -> replyingTo.content
        }
        val title = if (editingMessage != null) {
            stringResource(Res.string.chat_editing_message)
        } else {
            stringResource(Res.string.chat_replying_to, replyingToName)
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { if (editingMessage != null) onCancelEdit() else onCancelReply() },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.chat_cancel),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageComposer(
    text: String,
    canSend: Boolean,
    isUploading: Boolean,
    isEditing: Boolean,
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
            if (!isEditing) {
                IconButton(
                    onClick = onAttachImage,
                    enabled = enabled,
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = stringResource(Res.string.chat_attach_media),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("conversation_input")
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                            !event.isShiftPressed
                        ) {
                            if (canSend) onSend()
                            true
                        } else {
                            false
                        }
                    },
                placeholder = { Text(stringResource(Res.string.chat_message_placeholder)) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            )

            FilledIconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.size(48.dp).testTag("conversation_send_button"),
            ) {
                Icon(
                    imageVector = if (isEditing) Icons.Default.Check else Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(if (isEditing) Res.string.chat_save_edit else Res.string.chat_send),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleRow(
    message: ChatMessage,
    isFromMe: Boolean,
    currentUserId: String?,
    senderName: String?,
    isSeen: Boolean,
    isHighlighted: Boolean,
    enableSecondaryClickMenu: Boolean,
    onLongPressHaptic: (() -> Unit)?,
    onImageClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onRetryClick: () -> Unit,
    onCancelUpload: () -> Unit,
    onOpenActions: (Rect?) -> Unit,
    onSwipeToReply: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onReplyQuoteClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canInteract = !message.isDeleted && message.status == MessageStatus.SENT
    val density = LocalDensity.current
    val maxDragPx = with(density) { 64.dp.toPx() }
    val triggerDragPx = with(density) { 44.dp.toPx() }
    val dragOffset = remember(message.id) { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    var bubbleBounds by remember { mutableStateOf<Rect?>(null) }

    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            Color.Transparent
        }
    )

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isFromMe) 18.dp else 4.dp,
        bottomEnd = if (isFromMe) 4.dp else 18.dp,
    )
    val containerColor = when {
        message.isDeleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        message.status == MessageStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
        isFromMe -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        message.isDeleted -> MaterialTheme.colorScheme.onSurfaceVariant
        message.status == MessageStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        isFromMe -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(highlightColor, RoundedCornerShape(12.dp)),
    ) {
        if (dragOffset.value > 12f) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .alpha((dragOffset.value / triggerDragPx).coerceIn(0f, 1f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .then(
                    if (canInteract) {
                        Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta ->
                                val next = (dragOffset.value + delta).coerceIn(0f, maxDragPx)
                                coroutineScope.launch { dragOffset.snapTo(next) }
                            },
                            onDragStopped = {
                                val triggered = dragOffset.value >= triggerDragPx
                                coroutineScope.launch {
                                    dragOffset.animateTo(0f, spring())
                                }
                                if (triggered) onSwipeToReply()
                            },
                        )
                    } else {
                        Modifier
                    }
                ),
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
                    .widthIn(max = 360.dp)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            bubbleBounds = coords.boundsInRoot()
                        }
                    }
                    .then(
                        if (enableSecondaryClickMenu && canInteract) {
                            Modifier.pointerInput(message.id) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            event.changes.forEach { it.consume() }
                                            onOpenActions(bubbleBounds)
                                        }
                                    }
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        when {
                            message.status == MessageStatus.FAILED ->
                                Modifier.clickable(onClick = onRetryClick)
                            canInteract ->
                                Modifier.combinedClickable(
                                    onClick = {
                                        when (message.type) {
                                            MessageType.IMAGE -> onImageClick(message.content)
                                            MessageType.VIDEO -> onVideoClick(message.content)
                                            else -> Unit
                                        }
                                    },
                                    onLongClick = {
                                        onLongPressHaptic?.invoke()
                                        onOpenActions(bubbleBounds)
                                    },
                                )
                            else -> Modifier
                        }
                    ),
            ) {
                val isMediaBubble = (message.type == MessageType.IMAGE || message.type == MessageType.VIDEO) &&
                    !message.isDeleted &&
                    message.replyTo == null
                Column(
                    modifier = Modifier.padding(
                        horizontal = if (isMediaBubble) 6.dp else 12.dp,
                        vertical = if (isMediaBubble) 6.dp else 8.dp,
                    ),
                ) {
                    val activeReplyTo = if (!message.isDeleted) message.replyTo else null
                    if (activeReplyTo != null) {
                        ReplyQuoteInBubble(
                            replyTo = activeReplyTo,
                            isFromMe = isFromMe,
                            currentUserId = currentUserId,
                            onClick = { onReplyQuoteClick(activeReplyTo.messageId) },
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    when {
                        message.isDeleted -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = null,
                                    tint = contentColor.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.chat_message_deleted),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = contentColor.copy(alpha = 0.8f),
                                )
                            }
                        }

                        message.type == MessageType.TEXT -> {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                            )
                        }

                        message.type == MessageType.IMAGE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 240.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            ) {
                                AppAsyncImage(
                                    imageUrl = message.content,
                                    contentDescription = stringResource(Res.string.chat_image_preview_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                MediaPendingOverlay(
                                    status = message.status,
                                    onCancelClick = onCancelUpload,
                                )
                            }
                        }

                        message.type == MessageType.VIDEO -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.22f),
                                        modifier = Modifier.size(52.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = stringResource(Res.string.chat_video_attachment_desc),
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(Res.string.chat_open_video),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.9f),
                                    )
                                }
                                MediaPendingOverlay(
                                    status = message.status,
                                    onCancelClick = onCancelUpload,
                                )
                            }
                        }

                        message.type == MessageType.AUDIO || message.type == MessageType.FILE -> {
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
                        if (message.isEdited && !message.isDeleted) {
                            Text(
                                text = stringResource(Res.string.chat_edited),
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = FontStyle.Italic,
                                color = contentColor.copy(alpha = 0.72f),
                            )
                        }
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

            if (message.reactions.isNotEmpty() && !message.isDeleted) {
                FlowRow(
                    modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    message.reactions.forEach { reaction ->
                        ReactionChip(
                            reaction = reaction,
                            isReactedByMe = reaction.isReactedBy(currentUserId),
                            onClick = { onToggleReaction(reaction.emoji) },
                        )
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
}

@Composable
private fun ReplyQuoteInBubble(
    replyTo: ReplyPreview,
    isFromMe: Boolean,
    currentUserId: String?,
    onClick: () -> Unit,
) {
    val youLabel = stringResource(Res.string.chat_you_label)
    val replyAuthor = if (replyTo.senderId == currentUserId || replyTo.senderName.isBlank()) {
        youLabel
    } else {
        replyTo.senderName
    }
    val bgColor = if (isFromMe) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    }
    val textColor = if (isFromMe) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val snippet = when (replyTo.type) {
        MessageType.IMAGE -> stringResource(Res.string.chat_media_image)
        MessageType.VIDEO -> stringResource(Res.string.chat_media_video)
        MessageType.AUDIO -> stringResource(Res.string.chat_media_audio)
        MessageType.FILE -> stringResource(Res.string.chat_media_file)
        MessageType.TEXT -> replyTo.content
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isFromMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = replyAuthor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isFromMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = snippet,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReactionChip(
    reaction: MessageReaction,
    isReactedByMe: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isReactedByMe) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isReactedByMe) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(text = reaction.emoji, style = MaterialTheme.typography.labelMedium)
            if (reaction.count > 1) {
                Text(
                    text = reaction.count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isReactedByMe) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun MediaPendingOverlay(
    status: MessageStatus,
    onCancelClick: () -> Unit,
) {
    if (status == MessageStatus.SENT) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        if (status == MessageStatus.SENDING) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancelClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.chat_cancel_upload),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancelClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.chat_cancel_upload),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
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
                    isEdited = true,
                    replyTo = ReplyPreview(
                        messageId = "m1",
                        senderId = "u2",
                        senderName = "Maya Lin",
                        content = "Hey! Want to grab coffee?",
                    ),
                    reactions = listOf(MessageReaction("❤️", listOf("u2"))),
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
