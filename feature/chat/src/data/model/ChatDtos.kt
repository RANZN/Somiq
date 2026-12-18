package com.ranjan.somiq.chat.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ConversationTypeDto {
    DIRECT,
    GROUP,
}

@Serializable
enum class MessageTypeDto {
    TEXT,
    IMAGE,
    FILE,
    AUDIO,
}

@Serializable
data class MessageDto(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val content: String,
    val type: MessageTypeDto = MessageTypeDto.TEXT,
    val createdAt: String,
)

@Serializable
data class ConversationDto(
    val id: String,
    val type: ConversationTypeDto = ConversationTypeDto.DIRECT,
    val title: String? = null,
    val createdAt: String,
    val updatedAt: String,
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

@Serializable
data class ChatSearchUserDto(
    val id: String,
    val name: String,
    val username: String? = null,
    val profilePictureUrl: String? = null,
)

@Serializable
data class ChatUploadResponseDto(
    val url: String,
)
