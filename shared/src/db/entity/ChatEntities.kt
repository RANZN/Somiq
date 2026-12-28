package com.ranjan.somiq.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "chat_conversations")
data class ChatConversationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String?,
    val createdAt: String,
    val updatedAt: String,
    val updatedAtMillis: Long,
    val participantIdsJson: String,
    val lastMessageJson: String?,
    val unreadCount: Int,
)

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["conversationId", "createdAtMillis"]),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val clientMessageId: String?,
    val conversationId: String,
    val senderId: String,
    val content: String,
    val type: String,
    val createdAt: String,
    val createdAtMillis: Long,
    val status: String,
    val replyToJson: String?,
    val reactionsJson: String,
    val isEdited: Boolean,
    val isDeleted: Boolean,
)

@Entity(tableName = "chat_participants")
data class ChatParticipantEntity(
    @PrimaryKey val id: String,
    val name: String,
    val username: String?,
    val profilePictureUrl: String?,
)
