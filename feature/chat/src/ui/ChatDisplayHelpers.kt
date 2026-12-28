package com.ranjan.somiq.chat.ui

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.core.presentation.model.UiText
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_connecting
import com.ranjan.somiq.core.resources.chat_group_members_count
import com.ranjan.somiq.core.resources.chat_media_audio
import com.ranjan.somiq.core.resources.chat_media_file
import com.ranjan.somiq.core.resources.chat_media_image
import com.ranjan.somiq.core.resources.chat_media_video
import com.ranjan.somiq.core.resources.chat_message_deleted
import com.ranjan.somiq.core.resources.chat_reconnecting
import com.ranjan.somiq.core.resources.chat_someone_typing
import com.ranjan.somiq.core.resources.chat_typing
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.formatLocalShortDate
import com.ranjan.somiq.core.util.formatLocalTime
import com.ranjan.somiq.core.util.localDayKey

val CHAT_QUICK_REACTIONS: List<String> = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

private const val MESSAGE_CLUSTER_WINDOW_MS = 300_000L
private const val ONE_DAY_MS = 86_400_000L

data class ChatPreviewUiModel(
    val rawText: UiText,
    val prependYouPrefix: Boolean,
)

fun formatChatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val diff = currentTimeMillis() - epochMillis
    return if (diff in 0 until ONE_DAY_MS) {
        formatLocalTime(epochMillis)
    } else {
        formatLocalShortDate(epochMillis)
    }
}

fun formatMessageContentUiText(message: ChatMessage?): UiText {
    if (message == null) return UiText.Dynamic("")
    return when {
        message.isDeleted -> UiText.Resource(Res.string.chat_message_deleted)
        message.type == MessageType.IMAGE -> UiText.Resource(Res.string.chat_media_image)
        message.type == MessageType.VIDEO -> UiText.Resource(Res.string.chat_media_video)
        message.type == MessageType.AUDIO -> UiText.Resource(Res.string.chat_media_audio)
        message.type == MessageType.FILE -> UiText.Resource(Res.string.chat_media_file)
        else -> UiText.Dynamic(message.content)
    }
}

fun formatReplyPreviewContentUiText(reply: ReplyPreview): UiText = when (reply.type) {
    MessageType.IMAGE -> UiText.Resource(Res.string.chat_media_image)
    MessageType.VIDEO -> UiText.Resource(Res.string.chat_media_video)
    MessageType.AUDIO -> UiText.Resource(Res.string.chat_media_audio)
    MessageType.FILE -> UiText.Resource(Res.string.chat_media_file)
    MessageType.TEXT -> UiText.Dynamic(reply.content)
}

fun buildChatListPreview(
    lastMsg: ChatMessage?,
    currentUserId: String?,
    isTyping: Boolean,
): ChatPreviewUiModel {
    if (isTyping) {
        return ChatPreviewUiModel(
            rawText = UiText.Resource(Res.string.chat_typing),
            prependYouPrefix = false,
        )
    }
    val raw = formatMessageContentUiText(lastMsg)
    val prependYou = lastMsg != null &&
        !lastMsg.isDeleted &&
        lastMsg.senderId == currentUserId &&
        !(raw is UiText.Dynamic && raw.value.isBlank())
    return ChatPreviewUiModel(rawText = raw, prependYouPrefix = prependYou)
}

fun formatConversationSubtitleUiText(
    conversation: ChatConversation?,
    currentUserId: String?,
    isTyping: Boolean,
    typingUserNames: List<String>,
    connectionState: SocketConnectionState,
    isLoading: Boolean,
): UiText? {
    val isGroup = conversation?.type == ConversationType.GROUP
    return when {
        isTyping -> {
            if (isGroup && typingUserNames.isNotEmpty()) {
                UiText.Resource(Res.string.chat_someone_typing, listOf(typingUserNames.first()))
            } else {
                UiText.Resource(Res.string.chat_typing)
            }
        }
        connectionState == SocketConnectionState.RECONNECTING ->
            UiText.Resource(Res.string.chat_reconnecting)
        isLoading || connectionState == SocketConnectionState.CONNECTING ->
            UiText.Resource(Res.string.chat_connecting)
        isGroup ->
            UiText.Resource(Res.string.chat_group_members_count, listOf(conversation.participantIds.size))
        else ->
            conversation?.otherParticipant(currentUserId)?.username
                ?.takeIf { it.isNotBlank() }
                ?.let { UiText.Dynamic("@$it") }
    }
}

fun computeDateHeaderEpoch(
    message: ChatMessage,
    olderMessage: ChatMessage?,
): Long? {
    val msgDay = localDayKey(message.createdAtMillis)
    val olderDay = olderMessage?.let { localDayKey(it.createdAtMillis) }
    return if (msgDay > 0L && msgDay != olderDay) message.createdAtMillis else null
}

fun isSameMessageCluster(
    message: ChatMessage,
    olderMessage: ChatMessage?,
    hasDateHeader: Boolean,
): Boolean {
    return olderMessage != null &&
        !hasDateHeader &&
        olderMessage.senderId == message.senderId &&
        (message.createdAtMillis - olderMessage.createdAtMillis) in 0L..MESSAGE_CLUSTER_WINDOW_MS
}

fun List<ChatMessage>.latestSentMessageIdBy(currentUserId: String?): String? {
    return firstOrNull { it.senderId == currentUserId && it.status == MessageStatus.SENT }?.id
}

fun ChatConversation?.groupSenderName(
    message: ChatMessage,
    isFromMe: Boolean,
    sameClusterAsOlder: Boolean,
): String? {
    val conv = this ?: return null
    if (conv.type != ConversationType.GROUP || isFromMe || sameClusterAsOlder) return null
    return conv.participants.firstOrNull { it.id == message.senderId }?.name
}
