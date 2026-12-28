package com.ranjan.somiq.chat.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface SocketCommand {
    @Serializable
    @SerialName("send_message")
    data class SendMessage(
        val conversationId: String,
        val content: String,
        val messageType: MessageTypeDto = MessageTypeDto.TEXT,
        val clientMessageId: String? = null,
        val replyToMessageId: String? = null,
    ) : SocketCommand

    @Serializable
    @SerialName("edit_message")
    data class EditMessage(
        val conversationId: String,
        val messageId: String,
        val content: String,
    ) : SocketCommand

    @Serializable
    @SerialName("delete_message")
    data class DeleteMessage(
        val conversationId: String,
        val messageId: String,
    ) : SocketCommand

    @Serializable
    @SerialName("toggle_reaction")
    data class ToggleReaction(
        val conversationId: String,
        val messageId: String,
        val emoji: String,
    ) : SocketCommand

    @Serializable
    @SerialName("typing")
    data class Typing(
        val conversationId: String,
        val isTyping: Boolean = true,
    ) : SocketCommand

    @Serializable
    @SerialName("mark_as_read")
    data class MarkAsRead(
        val conversationId: String,
        val messageId: String,
    ) : SocketCommand

    @Serializable
    @SerialName("ping")
    data object Ping : SocketCommand
}

@Serializable
sealed interface SocketEvent {
    @Serializable
    @SerialName("connected")
    data class Connected(
        val userId: String,
    ) : SocketEvent

    @Serializable
    @SerialName("new_message")
    data class NewMessage(
        val message: MessageDto,
        val clientMessageId: String? = null,
    ) : SocketEvent

    @Serializable
    @SerialName("typing")
    data class Typing(
        val userId: String,
        val conversationId: String,
        val isTyping: Boolean = true,
    ) : SocketEvent

    @Serializable
    @SerialName("read_receipt")
    data class ReadReceipt(
        val userId: String,
        val conversationId: String,
        val messageId: String,
    ) : SocketEvent

    @Serializable
    @SerialName("conversation_created")
    data class ConversationCreated(
        val conversation: ConversationDto,
    ) : SocketEvent

    @Serializable
    @SerialName("pong")
    data class Pong(
        val timestamp: Long = 0L,
    ) : SocketEvent

    @Serializable
    @SerialName("error")
    data class Error(
        val code: String,
        val message: String,
    ) : SocketEvent

    @Serializable
    @SerialName("message_edited")
    data class MessageEdited(
        val message: MessageDto,
    ) : SocketEvent

    @Serializable
    @SerialName("message_deleted")
    data class MessageDeleted(
        val conversationId: String,
        val messageId: String,
    ) : SocketEvent

    @Serializable
    @SerialName("message_reaction_updated")
    data class MessageReactionUpdated(
        val conversationId: String,
        val messageId: String,
        val reactions: List<MessageReactionDto> = emptyList(),
    ) : SocketEvent
}

object ChatSocketSerializer {

    val json: Json = Json {
        classDiscriminator = "type"
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encodeCommand(command: SocketCommand): String =
        json.encodeToString(SocketCommand.serializer(), command)

    fun decodeEvent(raw: String): SocketEvent? =
        runCatching { json.decodeFromString(SocketEvent.serializer(), raw) }.getOrNull()
}
