package com.ranjan.somiq.chat.data.mapper

import com.ranjan.somiq.chat.data.model.ChatAccountUserDto
import com.ranjan.somiq.chat.data.model.ChatSearchUserDto
import com.ranjan.somiq.chat.data.model.ConversationDto
import com.ranjan.somiq.chat.data.model.ConversationTypeDto
import com.ranjan.somiq.chat.data.model.MessageDto
import com.ranjan.somiq.chat.data.model.MessageReactionDto
import com.ranjan.somiq.chat.data.model.MessageTypeDto
import com.ranjan.somiq.chat.data.model.ReplyPreviewDto
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.core.util.parseIsoToEpochMillis

fun ConversationTypeDto.toDomain(): ConversationType = when (this) {
    ConversationTypeDto.DIRECT -> ConversationType.DIRECT
    ConversationTypeDto.GROUP -> ConversationType.GROUP
}

fun ConversationType.toDto(): ConversationTypeDto = when (this) {
    ConversationType.DIRECT -> ConversationTypeDto.DIRECT
    ConversationType.GROUP -> ConversationTypeDto.GROUP
}

fun MessageTypeDto.toDomain(): MessageType = when (this) {
    MessageTypeDto.TEXT -> MessageType.TEXT
    MessageTypeDto.IMAGE -> MessageType.IMAGE
    MessageTypeDto.VIDEO -> MessageType.VIDEO
    MessageTypeDto.FILE -> MessageType.FILE
    MessageTypeDto.AUDIO -> MessageType.AUDIO
}

fun MessageType.toDto(): MessageTypeDto = when (this) {
    MessageType.TEXT -> MessageTypeDto.TEXT
    MessageType.IMAGE -> MessageTypeDto.IMAGE
    MessageType.VIDEO -> MessageTypeDto.VIDEO
    MessageType.FILE -> MessageTypeDto.FILE
    MessageType.AUDIO -> MessageTypeDto.AUDIO
}

fun MessageReactionDto.toDomain(): MessageReaction = MessageReaction(
    emoji = emoji,
    userIds = userIds,
)

fun ReplyPreviewDto.toDomain(): ReplyPreview = ReplyPreview(
    messageId = messageId,
    senderId = senderId,
    senderName = senderName.orEmpty().ifBlank { senderId },
    content = content,
    type = type.toDomain(),
)

fun MessageDto.toDomain(
    clientMessageId: String? = null,
    status: MessageStatus = MessageStatus.SENT,
): ChatMessage = ChatMessage(
    id = id,
    clientMessageId = clientMessageId,
    conversationId = conversationId,
    senderId = senderId,
    content = content,
    type = type.toDomain(),
    createdAt = createdAt,
    createdAtMillis = parseIsoToEpochMillis(createdAt),
    status = status,
    replyTo = replyTo?.toDomain(),
    reactions = reactions.map { it.toDomain() },
    isEdited = !editedAt.isNullOrBlank(),
    isDeleted = isDeleted,
)

fun ConversationDto.toDomain(
    participants: List<ChatParticipant> = emptyList(),
): ChatConversation {
    val effectiveUpdatedAt = updatedAt ?: createdAt
    return ChatConversation(
        id = id,
        type = type.toDomain(),
        title = title,
        createdAt = createdAt,
        updatedAt = effectiveUpdatedAt,
        updatedAtMillis = parseIsoToEpochMillis(effectiveUpdatedAt),
        participantIds = participantIds,
        participants = participants,
        lastMessage = lastMessage?.toDomain(),
        unreadCount = unreadCount,
    )
}

fun ChatAccountUserDto.toParticipant(): ChatParticipant = ChatParticipant(
    id = id,
    name = name,
    username = username,
    profilePictureUrl = profilePictureUrl,
)

fun ChatSearchUserDto.toParticipant(): ChatParticipant = ChatParticipant(
    id = id,
    name = name,
    username = username,
    profilePictureUrl = profilePictureUrl,
)
