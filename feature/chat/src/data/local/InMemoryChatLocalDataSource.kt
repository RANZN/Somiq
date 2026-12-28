package com.ranjan.somiq.chat.data.local

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Fallback in-memory [ChatLocalDataSource] used in unit tests or environments without a DB binding.
 */
class InMemoryChatLocalDataSource : ChatLocalDataSource {
    private val mutex = Mutex()
    private val participants = MutableStateFlow<Map<String, ChatParticipant>>(emptyMap())
    private val conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    private val messagesByConv = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

    override fun observeConversations(): Flow<List<ChatConversation>> = conversations

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        messagesByConv.map { it[conversationId].orEmpty() }.distinctUntilChanged()

    override suspend fun getConversationsSnapshot(): List<ChatConversation> = conversations.value

    override suspend fun getConversation(conversationId: String): ChatConversation? =
        conversations.value.firstOrNull { it.id == conversationId }

    override suspend fun findDirectConversationWithUser(targetUserId: String): ChatConversation? =
        conversations.value.firstOrNull { conv ->
            conv.type == ConversationType.DIRECT && targetUserId in conv.participantIds
        }

    override suspend fun upsertConversations(
        conversations: List<ChatConversation>,
        replaceFromTopPage: Boolean,
    ) {
        mutex.withLock {
            val existing = this.conversations.value
            val byId = LinkedHashMap<String, ChatConversation>(existing.size + conversations.size)
            existing.forEach { byId[it.id] = it }
            conversations.forEach { incoming ->
                val prev = byId[incoming.id]
                byId[incoming.id] = if (prev != null && incoming.participants.isEmpty()) {
                    incoming.copy(participants = prev.participants)
                } else {
                    incoming
                }
            }
            this.conversations.value = byId.values.sortedByDescending { it.updatedAtMillis }
        }
    }

    override suspend fun upsertConversation(conversation: ChatConversation) {
        upsertConversations(listOf(conversation))
    }

    override suspend fun clearUnreadCount(conversationId: String) {
        mutex.withLock {
            conversations.update { list ->
                list.map { if (it.id == conversationId) it.copy(unreadCount = 0) else it }
            }
        }
    }

    override suspend fun getMessagesSnapshot(conversationId: String): List<ChatMessage> =
        messagesByConv.value[conversationId].orEmpty()

    override suspend fun upsertMessages(conversationId: String, messages: List<ChatMessage>) {
        mutex.withLock {
            val current = messagesByConv.value[conversationId].orEmpty()
            val byId = LinkedHashMap<String, ChatMessage>(current.size + messages.size)
            current.forEach { byId[it.id] = it }
            messages.forEach { byId[it.id] = it }
            messagesByConv.update {
                it + (conversationId to byId.values.sortedByDescending { msg -> msg.createdAtMillis })
            }
        }
    }

    override suspend fun upsertMessage(message: ChatMessage) {
        upsertMessages(message.conversationId, listOf(message))
    }

    override suspend fun replaceOptimisticMessage(clientMessageId: String, confirmed: ChatMessage) {
        mutex.withLock {
            val current = messagesByConv.value[confirmed.conversationId].orEmpty()
            val filtered = current.filterNot {
                it.id == confirmed.id || it.id == clientMessageId || it.clientMessageId == clientMessageId
            }
            messagesByConv.update {
                it + (confirmed.conversationId to (listOf(confirmed) + filtered).sortedByDescending { m -> m.createdAtMillis })
            }
        }
    }

    override suspend fun deleteLocalMessage(conversationId: String, messageIdOrClientId: String) {
        mutex.withLock {
            val current = messagesByConv.value[conversationId].orEmpty()
            val filtered = current.filterNot {
                it.id == messageIdOrClientId || it.clientMessageId == messageIdOrClientId
            }
            messagesByConv.update { it + (conversationId to filtered) }
        }
    }

    override suspend fun getPendingOutgoingMessages(): List<ChatMessage> =
        messagesByConv.value.values.flatten().filter { it.status != MessageStatus.SENT }

    override suspend fun getCachedParticipants(): Map<String, ChatParticipant> = participants.value

    override suspend fun searchCachedParticipants(query: String): List<ChatParticipant> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return participants.value.values.filter { p ->
            p.name.lowercase().contains(q) || (p.username?.lowercase()?.contains(q) == true)
        }
    }

    override suspend fun upsertParticipants(participants: List<ChatParticipant>) {
        if (participants.isEmpty()) return
        mutex.withLock {
            val next = this.participants.value.toMutableMap()
            participants.forEach { next[it.id] = it }
            this.participants.value = next
        }
    }

    override suspend fun clearAll() {
        mutex.withLock {
            participants.value = emptyMap()
            conversations.value = emptyList()
            messagesByConv.value = emptyMap()
        }
    }
}
