package com.ranjan.somiq.chat.domain.model

import androidx.compose.runtime.Immutable

enum class ConversationType {
    DIRECT,
    GROUP,
}

enum class MessageType {
    TEXT,
    IMAGE,
    VIDEO,
    FILE,
    AUDIO,
}

enum class MessageStatus {
    SENDING,
    SENT,
    FAILED,
}

enum class SocketConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

@Immutable
data class ChatParticipant(
    val id: String,
    val name: String,
    val username: String? = null,
    val profilePictureUrl: String? = null,
)

@Immutable
data class MessageReaction(
    val emoji: String,
    val userIds: List<String>,
) {
    val count: Int get() = userIds.size
    fun isReactedBy(userId: String?): Boolean = userId != null && userId in userIds
}

@Immutable
data class ReplyPreview(
    val messageId: String,
    val senderId: String,
    val senderName: String,
    val content: String,
    val type: MessageType = MessageType.TEXT,
)

@Immutable
data class ChatMessage(
    val id: String,
    val clientMessageId: String? = null,
    val conversationId: String,
    val senderId: String,
    val content: String,
    val type: MessageType = MessageType.TEXT,
    val createdAt: String,
    val createdAtMillis: Long,
    val status: MessageStatus = MessageStatus.SENT,
    val replyTo: ReplyPreview? = null,
    val reactions: List<MessageReaction> = emptyList(),
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
)

@Immutable
data class ChatConversation(
    val id: String,
    val type: ConversationType,
    val title: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val updatedAtMillis: Long,
    val participantIds: List<String>,
    val participants: List<ChatParticipant> = emptyList(),
    val lastMessage: ChatMessage? = null,
    val unreadCount: Int = 0,
) {
    fun otherParticipant(currentUserId: String?): ChatParticipant? {
        if (type != ConversationType.DIRECT) return null
        return participants.firstOrNull { it.id != currentUserId }
            ?: participants.firstOrNull()
    }

    fun otherParticipantId(currentUserId: String?): String? {
        if (type != ConversationType.DIRECT) return null
        return participantIds.firstOrNull { it != currentUserId }
            ?: participantIds.firstOrNull()
    }

    fun displayTitle(currentUserId: String?, fallbackGroupTitle: String = "Group chat"): String {
        return when (type) {
            ConversationType.DIRECT -> {
                val other = otherParticipant(currentUserId)
                other?.name?.takeIf { it.isNotBlank() }
                    ?: other?.username?.takeIf { it.isNotBlank() }
                    ?: title?.takeIf { it.isNotBlank() }
                    ?: otherParticipantId(currentUserId)
                    ?: fallbackGroupTitle
            }

            ConversationType.GROUP -> {
                title?.takeIf { it.isNotBlank() }
                    ?: participants
                        .filter { it.id != currentUserId }
                        .mapNotNull { it.name.takeIf(String::isNotBlank) }
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ")
                    ?: fallbackGroupTitle
            }
        }
    }

    fun displayAvatarUrl(currentUserId: String?): String? {
        return when (type) {
            ConversationType.DIRECT -> otherParticipant(currentUserId)?.profilePictureUrl
            ConversationType.GROUP -> participants.firstOrNull { it.id != currentUserId }?.profilePictureUrl
        }
    }
}

@Immutable
data class TypingState(
    val conversationId: String,
    val userId: String,
    val isTyping: Boolean,
)

@Immutable
data class ReadReceipt(
    val conversationId: String,
    val userId: String,
    val messageId: String,
)

@Immutable
data class SocketErrorEvent(
    val code: String,
    val message: String,
)
