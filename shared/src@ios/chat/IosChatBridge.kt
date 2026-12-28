package com.ranjan.somiq.chat

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.ui.CHAT_QUICK_REACTIONS
import com.ranjan.somiq.chat.ui.buildChatListPreview
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.chat.ui.computeDateHeaderEpoch
import com.ranjan.somiq.chat.ui.conversation.ConversationContract
import com.ranjan.somiq.chat.ui.conversation.ConversationViewModel
import com.ranjan.somiq.chat.ui.formatChatTimestamp
import com.ranjan.somiq.chat.ui.formatConversationSubtitleUiText
import com.ranjan.somiq.chat.ui.formatReplyPreviewContentUiText
import com.ranjan.somiq.chat.ui.groupSenderName
import com.ranjan.somiq.chat.ui.isSameMessageCluster
import com.ranjan.somiq.chat.ui.latestSentMessageIdBy
import com.ranjan.somiq.chat.ui.newchat.NewChatContract
import com.ranjan.somiq.chat.ui.newchat.NewChatViewModel
import com.ranjan.somiq.chat.ui.videocall.VideoCallContract
import com.ranjan.somiq.chat.ui.videocall.VideoCallViewModel
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallContract
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallViewModel
import com.ranjan.somiq.core.presentation.component.normalizeMediaUrl
import com.ranjan.somiq.core.presentation.error.toUiText
import com.ranjan.somiq.core.presentation.model.resolve
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_back
import com.ranjan.somiq.core.resources.chat_attach_media
import com.ranjan.somiq.core.resources.chat_call_in_progress
import com.ranjan.somiq.core.resources.chat_cancel
import com.ranjan.somiq.core.resources.chat_cancel_upload
import com.ranjan.somiq.core.resources.chat_connecting
import com.ranjan.somiq.core.resources.chat_copied
import com.ranjan.somiq.core.resources.chat_copy
import com.ranjan.somiq.core.resources.chat_create_group
import com.ranjan.somiq.core.resources.chat_delete
import com.ranjan.somiq.core.resources.chat_edit
import com.ranjan.somiq.core.resources.chat_edited
import com.ranjan.somiq.core.resources.chat_editing_message
import com.ranjan.somiq.core.resources.chat_end_call
import com.ranjan.somiq.core.resources.chat_failed_tap_retry
import com.ranjan.somiq.core.resources.chat_group_default_title
import com.ranjan.somiq.core.resources.chat_group_members_count
import com.ranjan.somiq.core.resources.chat_group_name_placeholder
import com.ranjan.somiq.core.resources.chat_load_older_messages
import com.ranjan.somiq.core.resources.chat_media_audio
import com.ranjan.somiq.core.resources.chat_media_file
import com.ranjan.somiq.core.resources.chat_media_image
import com.ranjan.somiq.core.resources.chat_media_video
import com.ranjan.somiq.core.resources.chat_message_deleted
import com.ranjan.somiq.core.resources.chat_message_placeholder
import com.ranjan.somiq.core.resources.chat_mute
import com.ranjan.somiq.core.resources.chat_new_chat_title
import com.ranjan.somiq.core.resources.chat_new_group_title
import com.ranjan.somiq.core.resources.chat_new_message
import com.ranjan.somiq.core.resources.chat_no_conversations
import com.ranjan.somiq.core.resources.chat_no_conversations_subtitle
import com.ranjan.somiq.core.resources.chat_no_messages_yet
import com.ranjan.somiq.core.resources.chat_no_users_found
import com.ranjan.somiq.core.resources.chat_open_video
import com.ranjan.somiq.core.resources.chat_reconnecting
import com.ranjan.somiq.core.resources.chat_reply
import com.ranjan.somiq.core.resources.chat_replying_to
import com.ranjan.somiq.core.resources.chat_save_edit
import com.ranjan.somiq.core.resources.chat_scroll_to_bottom
import com.ranjan.somiq.core.resources.chat_search_users_placeholder
import com.ranjan.somiq.core.resources.chat_search_users_prompt
import com.ranjan.somiq.core.resources.chat_seen
import com.ranjan.somiq.core.resources.chat_selected_count
import com.ranjan.somiq.core.resources.chat_send
import com.ranjan.somiq.core.resources.chat_sending
import com.ranjan.somiq.core.resources.chat_someone_typing
import com.ranjan.somiq.core.resources.chat_start_call
import com.ranjan.somiq.core.resources.chat_start_conversation
import com.ranjan.somiq.core.resources.chat_tap_to_retry
import com.ranjan.somiq.core.resources.chat_today
import com.ranjan.somiq.core.resources.chat_turn_off_camera
import com.ranjan.somiq.core.resources.chat_turn_on_camera
import com.ranjan.somiq.core.resources.chat_typing
import com.ranjan.somiq.core.resources.chat_unmute
import com.ranjan.somiq.core.resources.chat_video_call
import com.ranjan.somiq.core.resources.chat_video_call_in_progress
import com.ranjan.somiq.core.resources.chat_voice_call
import com.ranjan.somiq.core.resources.chat_yesterday
import com.ranjan.somiq.core.resources.chat_you_label
import com.ranjan.somiq.core.resources.chat_you_prefix
import com.ranjan.somiq.core.resources.chats
import com.ranjan.somiq.core.util.formatLocalDayLabel
import com.ranjan.somiq.core.util.formatLocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

fun interface IosChatCancellable {
    fun cancel()
}

data class IosChatStrings(
    val chatsTitle: String = "",
    val backLabel: String = "",
    val newMessageLabel: String = "",
    val noConversationsTitle: String = "",
    val noConversationsSubtitle: String = "",
    val startConversationLabel: String = "",
    val tapToRetryLabel: String = "",
    val messagePlaceholder: String = "",
    val sendLabel: String = "",
    val attachMediaLabel: String = "",
    val voiceCallLabel: String = "",
    val videoCallLabel: String = "",
    val typingLabel: String = "",
    val seenLabel: String = "",
    val sendingLabel: String = "",
    val failedTapRetryLabel: String = "",
    val reconnectingLabel: String = "",
    val connectingLabel: String = "",
    val noMessagesYetLabel: String = "",
    val loadOlderMessagesLabel: String = "",
    val mediaImageLabel: String = "",
    val mediaVideoLabel: String = "",
    val mediaAudioLabel: String = "",
    val mediaFileLabel: String = "",
    val cancelUploadLabel: String = "",
    val openVideoLabel: String = "",
    val groupDefaultTitle: String = "",
    val newChatTitle: String = "",
    val newGroupTitle: String = "",
    val createGroupLabel: String = "",
    val groupNamePlaceholder: String = "",
    val searchUsersPlaceholder: String = "",
    val searchUsersPrompt: String = "",
    val noUsersFoundLabel: String = "",
    val todayLabel: String = "",
    val yesterdayLabel: String = "",
    val replyLabel: String = "",
    val editLabel: String = "",
    val editingMessageLabel: String = "",
    val editedLabel: String = "",
    val deleteLabel: String = "",
    val messageDeletedLabel: String = "",
    val copyLabel: String = "",
    val copiedLabel: String = "",
    val cancelLabel: String = "",
    val saveEditLabel: String = "",
    val scrollToBottomLabel: String = "",
    val youLabel: String = "",
    val callInProgressLabel: String = "",
    val videoCallInProgressLabel: String = "",
    val startCallLabel: String = "",
    val endCallLabel: String = "",
    val turnOffCameraLabel: String = "",
    val turnOnCameraLabel: String = "",
    val muteLabel: String = "",
    val unmuteLabel: String = "",
)

suspend fun loadIosChatStrings(): IosChatStrings = IosChatStrings(
    chatsTitle = getString(Res.string.chats),
    backLabel = getString(Res.string.action_back),
    newMessageLabel = getString(Res.string.chat_new_message),
    noConversationsTitle = getString(Res.string.chat_no_conversations),
    noConversationsSubtitle = getString(Res.string.chat_no_conversations_subtitle),
    startConversationLabel = getString(Res.string.chat_start_conversation),
    tapToRetryLabel = getString(Res.string.chat_tap_to_retry),
    messagePlaceholder = getString(Res.string.chat_message_placeholder),
    sendLabel = getString(Res.string.chat_send),
    attachMediaLabel = getString(Res.string.chat_attach_media),
    voiceCallLabel = getString(Res.string.chat_voice_call),
    videoCallLabel = getString(Res.string.chat_video_call),
    typingLabel = getString(Res.string.chat_typing),
    seenLabel = getString(Res.string.chat_seen),
    sendingLabel = getString(Res.string.chat_sending),
    failedTapRetryLabel = getString(Res.string.chat_failed_tap_retry),
    reconnectingLabel = getString(Res.string.chat_reconnecting),
    connectingLabel = getString(Res.string.chat_connecting),
    noMessagesYetLabel = getString(Res.string.chat_no_messages_yet),
    loadOlderMessagesLabel = getString(Res.string.chat_load_older_messages),
    mediaImageLabel = getString(Res.string.chat_media_image),
    mediaVideoLabel = getString(Res.string.chat_media_video),
    mediaAudioLabel = getString(Res.string.chat_media_audio),
    mediaFileLabel = getString(Res.string.chat_media_file),
    cancelUploadLabel = getString(Res.string.chat_cancel_upload),
    openVideoLabel = getString(Res.string.chat_open_video),
    groupDefaultTitle = getString(Res.string.chat_group_default_title),
    newChatTitle = getString(Res.string.chat_new_chat_title),
    newGroupTitle = getString(Res.string.chat_new_group_title),
    createGroupLabel = getString(Res.string.chat_create_group),
    groupNamePlaceholder = getString(Res.string.chat_group_name_placeholder),
    searchUsersPlaceholder = getString(Res.string.chat_search_users_placeholder),
    searchUsersPrompt = getString(Res.string.chat_search_users_prompt),
    noUsersFoundLabel = getString(Res.string.chat_no_users_found),
    todayLabel = getString(Res.string.chat_today),
    yesterdayLabel = getString(Res.string.chat_yesterday),
    replyLabel = getString(Res.string.chat_reply),
    editLabel = getString(Res.string.chat_edit),
    editingMessageLabel = getString(Res.string.chat_editing_message),
    editedLabel = getString(Res.string.chat_edited),
    deleteLabel = getString(Res.string.chat_delete),
    messageDeletedLabel = getString(Res.string.chat_message_deleted),
    copyLabel = getString(Res.string.chat_copy),
    copiedLabel = getString(Res.string.chat_copied),
    cancelLabel = getString(Res.string.chat_cancel),
    saveEditLabel = getString(Res.string.chat_save_edit),
    scrollToBottomLabel = getString(Res.string.chat_scroll_to_bottom),
    youLabel = getString(Res.string.chat_you_label),
    callInProgressLabel = getString(Res.string.chat_call_in_progress),
    videoCallInProgressLabel = getString(Res.string.chat_video_call_in_progress),
    startCallLabel = getString(Res.string.chat_start_call),
    endCallLabel = getString(Res.string.chat_end_call),
    turnOffCameraLabel = getString(Res.string.chat_turn_off_camera),
    turnOnCameraLabel = getString(Res.string.chat_turn_on_camera),
    muteLabel = getString(Res.string.chat_mute),
    unmuteLabel = getString(Res.string.chat_unmute),
)

// ---------------------------------------------------------------------------
// Chat List Bridge
// ---------------------------------------------------------------------------

data class IosChatListItem(
    val id: String,
    val title: String,
    val avatarUrl: String?,
    val initial: String,
    val isGroup: Boolean,
    val preview: String,
    val timeLabel: String,
    val unreadCount: Int,
    val unreadBadgeText: String?,
    val isTyping: Boolean,
    val hasUnread: Boolean,
)

data class IosChatListSnapshot(
    val strings: IosChatStrings,
    val items: List<IosChatListItem>,
    val showLoading: Boolean,
    val showError: Boolean,
    val errorText: String?,
    val isEmpty: Boolean,
    val refreshing: Boolean,
    val isLoadingMore: Boolean,
    val canLoadMore: Boolean,
    val connectionBannerText: String?,
)

class IosChatListBridge(
    private val viewModel: ChatListViewModel,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var conversationsById: Map<String, ChatConversation> = emptyMap()

    fun observe(onState: (IosChatListSnapshot) -> Unit): IosChatCancellable {
        val job: Job = scope.launch {
            val strings = loadIosChatStrings()
            viewModel.uiState.collect { state ->
                conversationsById = state.conversations.associateBy { it.id }
                onState(mapSnapshot(state, strings))
            }
        }
        return IosChatCancellable { job.cancel() }
    }

    private suspend fun mapSnapshot(
        state: ChatListContract.UiState,
        strings: IosChatStrings,
    ): IosChatListSnapshot {
        val connectionBanner = when (state.connectionState) {
            SocketConnectionState.RECONNECTING -> strings.reconnectingLabel
            SocketConnectionState.CONNECTING -> strings.connectingLabel
            else -> null
        }

        val items = state.conversations.map { conv ->
            val title = conv.displayTitle(
                currentUserId = state.currentUserId,
                fallbackGroupTitle = strings.groupDefaultTitle,
            )
            val isTyping = conv.id in state.typingConversations
            val lastMsg = conv.lastMessage
            val previewModel = buildChatListPreview(
                lastMsg = lastMsg,
                currentUserId = state.currentUserId,
                isTyping = isTyping,
            )
            val rawPreview = previewModel.rawText.resolve()
            val preview = if (previewModel.prependYouPrefix && rawPreview.isNotBlank()) {
                getString(Res.string.chat_you_prefix, rawPreview)
            } else {
                rawPreview
            }
            val epoch = lastMsg?.createdAtMillis?.takeIf { it > 0L } ?: conv.updatedAtMillis
            val timeLabel = formatChatTimestamp(epoch)
            val hasUnread = conv.unreadCount > 0
            IosChatListItem(
                id = conv.id,
                title = title,
                avatarUrl = normalizeMediaUrl(conv.displayAvatarUrl(state.currentUserId)),
                initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                isGroup = conv.type == ConversationType.GROUP,
                preview = preview,
                timeLabel = timeLabel,
                unreadCount = conv.unreadCount,
                unreadBadgeText = if (hasUnread) {
                    if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString()
                } else null,
                isTyping = isTyping,
                hasUnread = hasUnread,
            )
        }

        return IosChatListSnapshot(
            strings = strings,
            items = items,
            showLoading = state.showLoading,
            showError = state.showError,
            errorText = state.error?.toUiText()?.resolve(),
            isEmpty = state.isEmpty,
            refreshing = state.refreshing,
            isLoadingMore = state.isLoadingMore,
            canLoadMore = state.canLoadMore,
            connectionBannerText = connectionBanner,
        )
    }

    fun refresh() = viewModel.handleIntent(ChatListContract.Intent.Refresh)
    fun loadMore() = viewModel.handleIntent(ChatListContract.Intent.LoadMore)
    fun retry() = viewModel.handleIntent(ChatListContract.Intent.Retry)
    fun openNewChat() = viewModel.handleIntent(ChatListContract.Intent.OnNewChatClick)
    fun openConversation(conversationId: String) {
        val conv = conversationsById[conversationId] ?: return
        viewModel.handleIntent(ChatListContract.Intent.OnConversationClick(conv))
    }

    fun dispose() {
        scope.cancel()
    }
}

// ---------------------------------------------------------------------------
// New Chat Bridge
// ---------------------------------------------------------------------------

data class IosNewChatUser(
    val id: String,
    val name: String,
    val usernameHandle: String?,
    val avatarUrl: String?,
    val initial: String,
    val isSelected: Boolean,
)

data class IosNewChatSnapshot(
    val strings: IosChatStrings,
    val query: String,
    val isGroupMode: Boolean,
    val groupTitle: String,
    val canCreateGroup: Boolean,
    val selectedUsers: List<IosNewChatUser>,
    val displayedUsers: List<IosNewChatUser>,
    val isSearching: Boolean,
    val isCreating: Boolean,
    val errorText: String?,
)

class IosNewChatBridge(
    private val viewModel: NewChatViewModel,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var usersById: Map<String, ChatParticipant> = emptyMap()

    fun observe(onState: (IosNewChatSnapshot) -> Unit): IosChatCancellable {
        val job = scope.launch {
            val strings = loadIosChatStrings()
            viewModel.uiState.collect { state ->
                val all = state.displayedUsers + state.selectedUsers
                usersById = all.associateBy { it.id }
                val selectedIds = state.selectedUsers.mapTo(HashSet()) { it.id }
                val displayed = state.displayedUsers.map { u -> u.toIosUser(u.id in selectedIds) }
                val selected = state.selectedUsers.map { u -> u.toIosUser(true) }
                onState(
                    IosNewChatSnapshot(
                        strings = strings,
                        query = state.query,
                        isGroupMode = state.isGroupMode,
                        groupTitle = state.groupTitle,
                        canCreateGroup = state.canCreateGroup,
                        selectedUsers = selected,
                        displayedUsers = displayed,
                        isSearching = state.isSearching,
                        isCreating = state.isCreating,
                        errorText = state.error?.toUiText()?.resolve(),
                    )
                )
            }
        }
        return IosChatCancellable { job.cancel() }
    }

    private fun ChatParticipant.toIosUser(isSelected: Boolean) = IosNewChatUser(
        id = id,
        name = name,
        usernameHandle = username?.takeIf { it.isNotBlank() }?.let { "@$it" },
        avatarUrl = normalizeMediaUrl(profilePictureUrl),
        initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
        isSelected = isSelected,
    )

    fun onQueryChange(query: String) = viewModel.handleIntent(NewChatContract.Intent.OnQueryChange(query))
    fun retrySearch() = viewModel.handleIntent(NewChatContract.Intent.RetrySearch)
    fun toggleGroupMode() = viewModel.handleIntent(NewChatContract.Intent.ToggleGroupMode)
    fun onGroupTitleChange(title: String) = viewModel.handleIntent(NewChatContract.Intent.OnGroupTitleChange(title))
    fun removeSelectedUser(userId: String) = viewModel.handleIntent(NewChatContract.Intent.OnRemoveSelectedUser(userId))
    fun createGroup() = viewModel.handleIntent(NewChatContract.Intent.CreateGroup)
    fun navigateBack() = viewModel.handleIntent(NewChatContract.Intent.NavigateBack)
    fun clickUser(userId: String) {
        val user = usersById[userId] ?: return
        viewModel.handleIntent(NewChatContract.Intent.OnUserClick(user))
    }

    fun dispose() {
        scope.cancel()
    }
}

// ---------------------------------------------------------------------------
// Conversation Bridge
// ---------------------------------------------------------------------------

data class IosReactionBadge(
    val emoji: String,
    val count: Int,
    val isMine: Boolean,
)

data class IosReplyQuote(
    val messageId: String,
    val senderName: String,
    val previewText: String,
)

data class IosChatMessageItem(
    val id: String,
    val clientMessageId: String,
    val senderId: String,
    val senderName: String?,
    val isFromMe: Boolean,
    val isDeleted: Boolean,
    val isEdited: Boolean,
    val isText: Boolean,
    val isImage: Boolean,
    val isVideo: Boolean,
    val isAudio: Boolean,
    val isFile: Boolean,
    val content: String,
    val resolvedMediaUrl: String?,
    val timeLabel: String,
    val dateHeaderLabel: String?,
    val sameClusterAsOlder: Boolean,
    val isSending: Boolean,
    val isFailed: Boolean,
    val isSent: Boolean,
    val isSeen: Boolean,
    val isHighlighted: Boolean,
    val isSelectedForActions: Boolean,
    val canInteract: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canCopy: Boolean,
    val reactions: List<IosReactionBadge>,
    val replyQuote: IosReplyQuote?,
)

data class IosConversationSnapshot(
    val strings: IosChatStrings,
    val conversationId: String?,
    val title: String,
    val subtitle: String,
    val avatarUrl: String?,
    val initial: String,
    val isGroup: Boolean,
    val showLoading: Boolean,
    val showError: Boolean,
    val errorText: String?,
    val canLoadMore: Boolean,
    val isLoadingMore: Boolean,
    val messageText: String,
    val canSend: Boolean,
    val isUploadingAttachment: Boolean,
    val isEditing: Boolean,
    val editingContent: String?,
    val replyingToName: String?,
    val replyingToPreview: String?,
    val previewImageUrl: String?,
    val selectedMessage: IosChatMessageItem?,
    val selectedCountLabel: String?,
    val quickEmojis: List<String>,
    /** Chronological order (oldest first -> newest last) for natural SwiftUI bottom-anchored scrolling. */
    val messages: List<IosChatMessageItem>,
)

class IosConversationBridge(
    private val viewModel: ConversationViewModel,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var messagesById: Map<String, ChatMessage> = emptyMap()
    private var orderedNewestFirstIds: List<String> = emptyList()
    private var scrollListener: ((String) -> Unit)? = null

    fun observe(
        onState: (IosConversationSnapshot) -> Unit,
        onScrollToMessageId: (String) -> Unit,
    ): IosChatCancellable {
        scrollListener = onScrollToMessageId
        val job = scope.launch {
            val strings = loadIosChatStrings()
            viewModel.uiState.collect { state ->
                messagesById = state.messages.associateBy { it.id }
                orderedNewestFirstIds = state.messages.map { it.id }
                onState(mapSnapshot(state, strings))
            }
        }
        return IosChatCancellable {
            scrollListener = null
            job.cancel()
        }
    }

    internal fun emitScrollToIndex(index: Int) {
        val messageId = orderedNewestFirstIds.getOrNull(index) ?: return
        scrollListener?.invoke(messageId)
    }

    private suspend fun mapSnapshot(
        state: ConversationContract.UiState,
        strings: IosChatStrings,
    ): IosConversationSnapshot {
        val conv = state.conversation
        val isGroup = conv?.type == ConversationType.GROUP
        val headerTitle = conv?.displayTitle(state.currentUserId, strings.groupDefaultTitle)
            ?: state.initialTitle
            ?: strings.chatsTitle
        val avatarUrl = normalizeMediaUrl(conv?.displayAvatarUrl(state.currentUserId))

        val subtitle = formatConversationSubtitleUiText(
            conversation = conv,
            currentUserId = state.currentUserId,
            isTyping = state.isTyping,
            typingUserNames = state.typingUserNames,
            connectionState = state.connectionState,
            isLoading = state.isLoading,
        )?.resolve().orEmpty()

        val participants = conv?.participants.orEmpty()
        val latestSentByMeId = state.messages.latestSentMessageIdBy(state.currentUserId)

        // state.messages is newest-first; build oldest-first for native SwiftUI bottom-aligned scroll
        val newestFirst = state.messages
        val mappedReversed = ArrayList<IosChatMessageItem>(newestFirst.size)
        for (index in newestFirst.indices.reversed()) {
            val message = newestFirst[index]
            val olderMessage = newestFirst.getOrNull(index + 1)
            val dateHeaderEpoch = computeDateHeaderEpoch(message, olderMessage)
            val dateHeaderLabel = dateHeaderEpoch?.let {
                formatLocalDayLabel(
                    epochMillis = it,
                    todayLabel = strings.todayLabel,
                    yesterdayLabel = strings.yesterdayLabel,
                )
            }
            val sameClusterAsOlder = isSameMessageCluster(
                message = message,
                olderMessage = olderMessage,
                hasDateHeader = dateHeaderEpoch != null,
            )

            val isFromMe = message.senderId == state.currentUserId
            val senderName = conv.groupSenderName(
                message = message,
                isFromMe = isFromMe,
                sameClusterAsOlder = sameClusterAsOlder,
            )
            val canInteract = !message.isDeleted && message.status == MessageStatus.SENT
            val isSeen = isFromMe &&
                message.id == latestSentByMeId &&
                state.lastReadMessageIdByOthers == message.id
            val isSelected = state.selectedActionMessage?.id == message.id

            val replyQuote = message.replyTo?.let { reply ->
                val senderLabel = if (reply.senderId == state.currentUserId) strings.youLabel else reply.senderName
                IosReplyQuote(
                    messageId = reply.messageId,
                    senderName = senderLabel,
                    previewText = formatReplyPreviewContentUiText(reply).resolve(),
                )
            }

            mappedReversed.add(
                IosChatMessageItem(
                    id = message.id,
                    clientMessageId = message.clientMessageId ?: message.id,
                    senderId = message.senderId,
                    senderName = senderName,
                    isFromMe = isFromMe,
                    isDeleted = message.isDeleted,
                    isEdited = message.isEdited,
                    isText = message.type == MessageType.TEXT,
                    isImage = message.type == MessageType.IMAGE,
                    isVideo = message.type == MessageType.VIDEO,
                    isAudio = message.type == MessageType.AUDIO,
                    isFile = message.type == MessageType.FILE,
                    content = message.content,
                    resolvedMediaUrl = normalizeMediaUrl(message.content),
                    timeLabel = if (message.createdAtMillis > 0L) formatLocalTime(message.createdAtMillis) else "",
                    dateHeaderLabel = dateHeaderLabel,
                    sameClusterAsOlder = sameClusterAsOlder,
                    isSending = message.status == MessageStatus.SENDING,
                    isFailed = message.status == MessageStatus.FAILED,
                    isSent = message.status == MessageStatus.SENT,
                    isSeen = isSeen,
                    isHighlighted = state.highlightedMessageId == message.id || isSelected,
                    isSelectedForActions = isSelected,
                    canInteract = canInteract,
                    canEdit = canInteract && isFromMe && message.type == MessageType.TEXT,
                    canDelete = canInteract && isFromMe,
                    canCopy = canInteract && message.type == MessageType.TEXT && message.content.isNotBlank(),
                    reactions = message.reactions.map { r ->
                        IosReactionBadge(
                            emoji = r.emoji,
                            count = r.count,
                            isMine = r.isReactedBy(state.currentUserId),
                        )
                    },
                    replyQuote = replyQuote,
                )
            )
        }

        val replyingToName = state.replyingTo?.let { replyMsg ->
            val name = if (replyMsg.senderId == state.currentUserId) {
                strings.youLabel
            } else {
                participants.firstOrNull { it.id == replyMsg.senderId }?.name?.takeIf { it.isNotBlank() }
                    ?: headerTitle
            }
            getString(Res.string.chat_replying_to, name)
        }

        val replyingToPreview = state.replyingTo?.let { replyMsg ->
            when (replyMsg.type) {
                MessageType.IMAGE -> strings.mediaImageLabel
                MessageType.VIDEO -> strings.mediaVideoLabel
                MessageType.AUDIO -> strings.mediaAudioLabel
                MessageType.FILE -> strings.mediaFileLabel
                MessageType.TEXT -> replyMsg.content
            }
        }

        val selectedItem = state.selectedActionMessage?.let { sel ->
            mappedReversed.firstOrNull { it.id == sel.id }
        }

        return IosConversationSnapshot(
            strings = strings,
            conversationId = state.conversationId,
            title = headerTitle,
            subtitle = subtitle,
            avatarUrl = avatarUrl,
            initial = headerTitle.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
            isGroup = isGroup,
            showLoading = state.showLoading,
            showError = state.showError,
            errorText = state.error?.toUiText()?.resolve(),
            canLoadMore = state.canLoadMore,
            isLoadingMore = state.isLoadingMore,
            messageText = state.messageText,
            canSend = state.canSend,
            isUploadingAttachment = state.isUploadingAttachment,
            isEditing = state.isEditing,
            editingContent = state.editingMessage?.content,
            replyingToName = replyingToName,
            replyingToPreview = replyingToPreview,
            previewImageUrl = state.previewImageUrl?.let { normalizeMediaUrl(it) },
            selectedMessage = selectedItem,
            selectedCountLabel = if (selectedItem != null) getString(Res.string.chat_selected_count, 1) else null,
            quickEmojis = CHAT_QUICK_REACTIONS,
            messages = mappedReversed,
        )
    }

    fun loadMore() = viewModel.handleIntent(ConversationContract.Intent.LoadMore)
    fun retry() = viewModel.handleIntent(ConversationContract.Intent.Retry)
    fun onMessageTextChange(text: String) = viewModel.handleIntent(ConversationContract.Intent.MessageTextChange(text))
    fun sendMessage() = viewModel.handleIntent(ConversationContract.Intent.SendMessage)
    fun attachMedia() = viewModel.handleIntent(ConversationContract.Intent.AttachImage)
    fun retryMessage(clientMessageId: String) = viewModel.handleIntent(ConversationContract.Intent.RetryMessage(clientMessageId))
    fun cancelMediaUpload(clientMessageId: String) = viewModel.handleIntent(ConversationContract.Intent.CancelMediaUpload(clientMessageId))
    fun openImagePreview(rawOrResolvedUrl: String) = viewModel.handleIntent(ConversationContract.Intent.OpenImagePreview(rawOrResolvedUrl))
    fun closeImagePreview() = viewModel.handleIntent(ConversationContract.Intent.CloseImagePreview)
    fun dismissMessageActions() = viewModel.handleIntent(ConversationContract.Intent.DismissMessageActions)
    fun cancelReply() = viewModel.handleIntent(ConversationContract.Intent.CancelReply)
    fun cancelEdit() = viewModel.handleIntent(ConversationContract.Intent.CancelEdit)
    fun toggleReaction(messageId: String, emoji: String) = viewModel.handleIntent(ConversationContract.Intent.ToggleReaction(messageId, emoji))
    fun jumpToMessage(messageId: String) = viewModel.handleIntent(ConversationContract.Intent.JumpToMessage(messageId))
    fun copiedMessage() = viewModel.handleIntent(ConversationContract.Intent.CopiedMessage)
    fun navigateBack() = viewModel.handleIntent(ConversationContract.Intent.NavigateBack)
    fun startVoiceCall() = viewModel.handleIntent(ConversationContract.Intent.StartVoiceCall)
    fun startVideoCall() = viewModel.handleIntent(ConversationContract.Intent.StartVideoCall)

    fun openMessageActions(messageId: String) {
        val msg = messagesById[messageId] ?: return
        viewModel.handleIntent(ConversationContract.Intent.OpenMessageActions(msg))
    }

    fun startReply(messageId: String) {
        val msg = messagesById[messageId] ?: return
        viewModel.handleIntent(ConversationContract.Intent.StartReply(msg))
    }

    fun startEdit(messageId: String) {
        val msg = messagesById[messageId] ?: return
        viewModel.handleIntent(ConversationContract.Intent.StartEdit(msg))
    }

    fun deleteMessage(messageId: String) {
        val msg = messagesById[messageId] ?: return
        viewModel.handleIntent(ConversationContract.Intent.DeleteMessage(msg))
    }

    fun dispose() {
        scrollListener = null
        scope.cancel()
    }
}

// ---------------------------------------------------------------------------
// Voice & Video Call Bridges
// ---------------------------------------------------------------------------

data class IosVoiceCallSnapshot(
    val strings: IosChatStrings,
    val otherUserId: String,
    val otherUserName: String,
    val isConnecting: Boolean,
    val isActive: Boolean,
    val errorText: String?,
)

class IosVoiceCallBridge(
    private val viewModel: VoiceCallViewModel,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun observe(onState: (IosVoiceCallSnapshot) -> Unit): IosChatCancellable {
        val job = scope.launch {
            val strings = loadIosChatStrings()
            viewModel.uiState.collect { state ->
                onState(
                    IosVoiceCallSnapshot(
                        strings = strings,
                        otherUserId = state.otherUserId,
                        otherUserName = state.otherUserName,
                        isConnecting = state.isConnecting,
                        isActive = state.isActive,
                        errorText = state.error,
                    )
                )
            }
        }
        return IosChatCancellable { job.cancel() }
    }

    fun startCall() = viewModel.handleIntent(VoiceCallContract.Intent.StartCall)
    fun endCall() = viewModel.handleIntent(VoiceCallContract.Intent.EndCall)
    fun muteToggle() = viewModel.handleIntent(VoiceCallContract.Intent.MuteToggle)
    fun speakerToggle() = viewModel.handleIntent(VoiceCallContract.Intent.SpeakerToggle)
    fun dispose() = scope.cancel()
}

data class IosVideoCallSnapshot(
    val strings: IosChatStrings,
    val otherUserId: String,
    val otherUserName: String,
    val isConnecting: Boolean,
    val isActive: Boolean,
    val isCameraOn: Boolean,
    val isMicOn: Boolean,
    val errorText: String?,
)

class IosVideoCallBridge(
    private val viewModel: VideoCallViewModel,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun observe(onState: (IosVideoCallSnapshot) -> Unit): IosChatCancellable {
        val job = scope.launch {
            val strings = loadIosChatStrings()
            viewModel.uiState.collect { state ->
                onState(
                    IosVideoCallSnapshot(
                        strings = strings,
                        otherUserId = state.otherUserId,
                        otherUserName = state.otherUserName,
                        isConnecting = state.isConnecting,
                        isActive = state.isActive,
                        isCameraOn = state.isCameraOn,
                        isMicOn = state.isMicOn,
                        errorText = state.error,
                    )
                )
            }
        }
        return IosChatCancellable { job.cancel() }
    }

    fun startCall() = viewModel.handleIntent(VideoCallContract.Intent.StartCall)
    fun endCall() = viewModel.handleIntent(VideoCallContract.Intent.EndCall)
    fun toggleCamera() = viewModel.handleIntent(VideoCallContract.Intent.ToggleCamera)
    fun toggleMic() = viewModel.handleIntent(VideoCallContract.Intent.ToggleMic)
    fun dispose() = scope.cancel()
}
