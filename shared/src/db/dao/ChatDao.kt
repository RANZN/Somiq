package com.ranjan.somiq.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ranjan.somiq.data.db.entity.ChatConversationEntity
import com.ranjan.somiq.data.db.entity.ChatMessageEntity
import com.ranjan.somiq.data.db.entity.ChatParticipantEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_conversations ORDER BY updatedAtMillis DESC")
    fun observeConversations(): Flow<List<ChatConversationEntity>>

    @Query("SELECT * FROM chat_conversations ORDER BY updatedAtMillis DESC")
    suspend fun getAllConversations(): List<ChatConversationEntity>

    @Query("SELECT * FROM chat_conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversation(conversationId: String): ChatConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(items: List<ChatConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(item: ChatConversationEntity)

    @Query("UPDATE chat_conversations SET unreadCount = 0 WHERE id = :conversationId")
    suspend fun clearUnreadCount(conversationId: String)

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis DESC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis DESC")
    suspend fun getMessages(conversationId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE status != 'SENT' ORDER BY createdAtMillis ASC")
    suspend fun getPendingOutgoingMessages(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(items: List<ChatMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(item: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE id = :id OR clientMessageId = :clientMessageId")
    suspend fun deleteByIdOrClientId(id: String, clientMessageId: String)

    @Transaction
    suspend fun replaceOptimisticMessage(clientMessageId: String, confirmed: ChatMessageEntity) {
        deleteByIdOrClientId(id = confirmed.id, clientMessageId = clientMessageId)
        upsertMessage(confirmed)
    }

    @Query("SELECT * FROM chat_participants")
    fun observeAllParticipants(): Flow<List<ChatParticipantEntity>>

    @Query("SELECT * FROM chat_participants")
    suspend fun getAllParticipants(): List<ChatParticipantEntity>

    @Query(
        "SELECT * FROM chat_participants WHERE LOWER(name) LIKE '%' || LOWER(:query) || '%' OR LOWER(COALESCE(username, '')) LIKE '%' || LOWER(:query) || '%'"
    )
    suspend fun searchParticipants(query: String): List<ChatParticipantEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParticipants(items: List<ChatParticipantEntity>)

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    @Query("DELETE FROM chat_conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM chat_participants")
    suspend fun clearParticipants()

    @Transaction
    suspend fun clearAll() {
        clearMessages()
        clearConversations()
        clearParticipants()
    }
}
