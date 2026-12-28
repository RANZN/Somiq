package com.ranjan.somiq.chat.data.local

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import kotlinx.coroutines.flow.Flow

interface ChatLocalDataSource {
    fun observeConversations(): Flow<List<ChatConversation>>
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>

    suspend fun getConversationsSnapshot(): List<ChatConversation>
    suspend fun getConversation(conversationId: String): ChatConversation?
    suspend fun findDirectConversationWithUser(targetUserId: String): ChatConversation?

    suspend fun upsertConversations(conversations: List<ChatConversation>, replaceFromTopPage: Boolean = false)
    suspend fun upsertConversation(conversation: ChatConversation)
    suspend fun clearUnreadCount(conversationId: String)

    suspend fun getMessagesSnapshot(conversationId: String): List<ChatMessage>
    suspend fun upsertMessages(conversationId: String, messages: List<ChatMessage>)
    suspend fun upsertMessage(message: ChatMessage)
    suspend fun replaceOptimisticMessage(clientMessageId: String, confirmed: ChatMessage)
    suspend fun deleteLocalMessage(conversationId: String, messageIdOrClientId: String)
    suspend fun getPendingOutgoingMessages(): List<ChatMessage>

    suspend fun getCachedParticipants(): Map<String, ChatParticipant>
    suspend fun searchCachedParticipants(query: String): List<ChatParticipant>
    suspend fun upsertParticipants(participants: List<ChatParticipant>)

    suspend fun clearAll()
}
