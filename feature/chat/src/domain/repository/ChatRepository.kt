package com.ranjan.somiq.chat.domain.repository

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.domain.model.SocketErrorEvent
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface ChatRepository {
    val connectionState: StateFlow<SocketConnectionState>
    val conversations: StateFlow<List<ChatConversation>>
    val typingByConversation: StateFlow<Map<String, Set<String>>>
    val reconnected: SharedFlow<Unit>
    val socketErrors: SharedFlow<SocketErrorEvent>

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>
    fun observeTypingUsers(conversationId: String): Flow<Set<String>>
    fun observeLastReadByOthers(conversationId: String): Flow<String?>

    fun ensureSocketStarted()
    suspend fun connectSocketNow()
    fun setActiveConversation(conversationId: String?)

    suspend fun getCurrentUserId(): String?

    suspend fun findLocalDirectConversation(targetUserId: String): ChatConversation?
    suspend fun getLocalConversations(): List<ChatConversation>
    suspend fun getLocalConversation(conversationId: String): ChatConversation?
    suspend fun getLocalMessages(conversationId: String): List<ChatMessage>

    suspend fun getConversations(
        limit: Int = 20,
        after: String? = null,
        refresh: Boolean = false,
    ): Result<PaginationResult<ChatConversation>>

    suspend fun getConversation(conversationId: String): Result<ChatConversation>

    suspend fun createOrGetDirectConversation(targetUserId: String): Result<ChatConversation>

    suspend fun createGroupConversation(
        title: String?,
        participantIds: List<String>,
    ): Result<ChatConversation>

    suspend fun getMessages(
        conversationId: String,
        limit: Int = 20,
        after: String? = null,
        refresh: Boolean = false,
    ): Result<PaginationResult<ChatMessage>>

    suspend fun stageLocalMediaMessage(
        conversationId: String,
        localUri: String,
        type: MessageType,
        clientMessageId: String,
        replyTo: ReplyPreview? = null,
    ): ChatMessage

    suspend fun markLocalMessageFailed(
        conversationId: String,
        clientMessageId: String,
    )

    suspend fun cancelLocalMessage(
        conversationId: String,
        clientMessageId: String,
    )

    suspend fun sendMessage(
        conversationId: String,
        content: String,
        type: MessageType = MessageType.TEXT,
        clientMessageId: String,
        replyTo: ReplyPreview? = null,
    ): Result<ChatMessage>

    suspend fun retryFailedMessage(
        conversationId: String,
        clientMessageId: String,
    ): Result<ChatMessage>

    suspend fun editMessage(
        conversationId: String,
        messageId: String,
        newContent: String,
    ): Result<ChatMessage>

    suspend fun deleteMessage(
        conversationId: String,
        messageId: String,
    ): Result<Unit>

    suspend fun toggleReaction(
        conversationId: String,
        messageId: String,
        emoji: String,
    ): Result<Unit>

    suspend fun uploadChatMedia(
        bytes: ByteArray,
        fileName: String,
    ): Result<String>

    suspend fun sendTyping(conversationId: String, isTyping: Boolean)

    suspend fun markAsRead(conversationId: String, messageId: String): Result<Unit>

    suspend fun searchUsers(query: String): Result<List<ChatParticipant>>

    suspend fun getParticipantInfo(userId: String): Result<ChatParticipant>
}
