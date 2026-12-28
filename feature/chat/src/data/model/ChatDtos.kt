package com.ranjan.somiq.chat.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
enum class ConversationTypeDto {
    DIRECT,
    GROUP,
}

@Serializable
enum class MessageTypeDto {
    TEXT,
    IMAGE,
    VIDEO,
    FILE,
    AUDIO,
}

@Serializable
data class MessageReactionDto(
    val emoji: String,
    val userIds: List<String> = emptyList(),
)

@Serializable
data class ReplyPreviewDto(
    val messageId: String,
    val senderId: String,
    val senderName: String? = null,
    val content: String,
    val type: MessageTypeDto = MessageTypeDto.TEXT,
)

@Serializable
data class MessageDto(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val content: String,
    val type: MessageTypeDto = MessageTypeDto.TEXT,
    val createdAt: String,
    val replyToMessageId: String? = null,
    val replyTo: ReplyPreviewDto? = null,
    val reactions: List<MessageReactionDto> = emptyList(),
    val editedAt: String? = null,
    val isDeleted: Boolean = false,
)

@Serializable
data class ConversationDto(
    val id: String,
    val type: ConversationTypeDto = ConversationTypeDto.DIRECT,
    val title: String? = null,
    val createdAt: String,
    val updatedAt: String? = null,
    val participantIds: List<String> = emptyList(),
    val lastMessage: MessageDto? = null,
    val unreadCount: Int = 0,
)

@Serializable
data class CreateConversationRequest(
    val type: ConversationTypeDto = ConversationTypeDto.DIRECT,
    val title: String? = null,
    val participantIds: List<String>,
)

@Serializable
data class SendMessageRestRequest(
    val content: String,
    val type: MessageTypeDto = MessageTypeDto.TEXT,
    val replyToMessageId: String? = null,
)

@Serializable
data class EditMessageRestRequest(
    val content: String,
)

@Serializable
data class ReactMessageRestRequest(
    val emoji: String,
)

@Serializable
data class MarkAsReadRequest(
    val messageId: String,
)

@Serializable
data class MarkAsReadResponse(
    val message: String = "",
)

@Serializable
data class ChatAccountResponseDto(
    val user: ChatAccountUserDto,
)

@Serializable
data class ChatAccountUserDto(
    @SerialName("userId")
    val id: String,
    val name: String,
    val username: String? = null,
    val profilePictureUrl: String? = null,
)

@Serializable
data class ChatSearchResponseDto(
    val users: List<ChatSearchUserDto> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ChatSearchUserDto(
    @SerialName("userId")
    @JsonNames("id")
    val id: String,
    val name: String,
    val username: String? = null,
    val profilePictureUrl: String? = null,
)

@Serializable
data class ChatUploadResponseDto(
    val url: String,
)
