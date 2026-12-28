package com.ranjan.somiq.data.db

import com.ranjan.somiq.chat.data.local.ChatLocalDataSource
import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.model.ConversationType
import com.ranjan.somiq.chat.domain.model.MessageReaction
import com.ranjan.somiq.chat.domain.model.MessageStatus
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.data.db.dao.ChatDao
import com.ranjan.somiq.data.db.entity.ChatConversationEntity
import com.ranjan.somiq.data.db.entity.ChatMessageEntity
import com.ranjan.somiq.data.db.entity.ChatParticipantEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class RoomChatLocalDataSource(
    private val chatDao: ChatDao,
) : ChatLocalDataSource {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun observeConversations(): Flow<List<ChatConversation>> =
        combine(
            chatDao.observeConversations(),
            chatDao.observeAllParticipants(),
        ) { convEntities, participantEntities ->
            val participantsMap = participantEntities.associate { it.id to it.toDomain() }
            convEntities.map { it.toDomain(participantsMap) }
        }.distinctUntilChanged()

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        chatDao.observeMessages(conversationId)
            .map { list -> list.map { it.toDomain() } }
            .distinctUntilChanged()

    override suspend fun getConversationsSnapshot(): List<ChatConversation> {
        val participantsMap = chatDao.getAllParticipants().associate { it.id to it.toDomain() }
        return chatDao.getAllConversations().map { it.toDomain(participantsMap) }
    }

    override suspend fun getConversation(conversationId: String): ChatConversation? {
        val entity = chatDao.getConversation(conversationId) ?: return null
        val participantsMap = chatDao.getAllParticipants().associate { it.id to it.toDomain() }
        return entity.toDomain(participantsMap)
    }

    override suspend fun findDirectConversationWithUser(targetUserId: String): ChatConversation? =
        getConversationsSnapshot().firstOrNull { conv ->
            conv.type == ConversationType.DIRECT && targetUserId in conv.participantIds
        }

    override suspend fun upsertConversations(
        conversations: List<ChatConversation>,
        replaceFromTopPage: Boolean,
    ) {
        if (conversations.isEmpty()) return
        val allParticipants = conversations.flatMap { it.participants }.distinctBy { it.id }
        if (allParticipants.isNotEmpty()) {
            chatDao.upsertParticipants(allParticipants.map { it.toEntity() })
        }
        chatDao.upsertConversations(conversations.map { it.toEntity() })
    }

    override suspend fun upsertConversation(conversation: ChatConversation) {
        upsertConversations(listOf(conversation))
    }

    override suspend fun clearUnreadCount(conversationId: String) {
        chatDao.clearUnreadCount(conversationId)
    }

    override suspend fun getMessagesSnapshot(conversationId: String): List<ChatMessage> =
        chatDao.getMessages(conversationId).map { it.toDomain() }

    override suspend fun upsertMessages(conversationId: String, messages: List<ChatMessage>) {
        if (messages.isEmpty()) return
        chatDao.upsertMessages(messages.map { it.toEntity() })
    }

    override suspend fun upsertMessage(message: ChatMessage) {
        chatDao.upsertMessage(message.toEntity())
    }

    override suspend fun replaceOptimisticMessage(clientMessageId: String, confirmed: ChatMessage) {
        chatDao.replaceOptimisticMessage(clientMessageId, confirmed.toEntity())
    }

    override suspend fun deleteLocalMessage(conversationId: String, messageIdOrClientId: String) {
        chatDao.deleteByIdOrClientId(id = messageIdOrClientId, clientMessageId = messageIdOrClientId)
    }

    override suspend fun getPendingOutgoingMessages(): List<ChatMessage> =
        chatDao.getPendingOutgoingMessages().map { it.toDomain() }

    override suspend fun getCachedParticipants(): Map<String, ChatParticipant> =
        chatDao.getAllParticipants().associate { it.id to it.toDomain() }

    override suspend fun searchCachedParticipants(query: String): List<ChatParticipant> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return chatDao.searchParticipants(trimmed).map { it.toDomain() }
    }

    override suspend fun upsertParticipants(participants: List<ChatParticipant>) {
        if (participants.isEmpty()) return
        chatDao.upsertParticipants(participants.map { it.toEntity() })
    }

    override suspend fun clearAll() {
        chatDao.clearAll()
    }

    private fun ChatParticipantEntity.toDomain() = ChatParticipant(
        id = id,
        name = name,
        username = username,
        profilePictureUrl = profilePictureUrl,
    )

    private fun ChatParticipant.toEntity() = ChatParticipantEntity(
        id = id,
        name = name,
        username = username,
        profilePictureUrl = profilePictureUrl,
    )

    private fun ChatConversation.toEntity() = ChatConversationEntity(
        id = id,
        type = type.name,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        updatedAtMillis = updatedAtMillis,
        participantIdsJson = json.encodeToString(ListSerializer(String.serializer()), participantIds),
        lastMessageJson = lastMessage?.let { json.encodeToString(StoredMessage.serializer(), it.toStored()) },
        unreadCount = unreadCount,
    )

    private fun ChatConversationEntity.toDomain(
        participantsMap: Map<String, ChatParticipant>,
    ): ChatConversation {
        val participantIds = runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), participantIdsJson)
        }.getOrElse { emptyList() }
        val lastMessage = lastMessageJson?.let { raw ->
            runCatching { json.decodeFromString(StoredMessage.serializer(), raw).toDomain() }.getOrNull()
        }
        return ChatConversation(
            id = id,
            type = runCatching { ConversationType.valueOf(type) }.getOrDefault(ConversationType.DIRECT),
            title = title,
            createdAt = createdAt,
            updatedAt = updatedAt,
            updatedAtMillis = updatedAtMillis,
            participantIds = participantIds,
            participants = participantIds.mapNotNull { participantsMap[it] },
            lastMessage = lastMessage,
            unreadCount = unreadCount,
        )
    }

    private fun ChatMessage.toEntity() = ChatMessageEntity(
        id = id,
        clientMessageId = clientMessageId,
        conversationId = conversationId,
        senderId = senderId,
        content = content,
        type = type.name,
        createdAt = createdAt,
        createdAtMillis = createdAtMillis,
        status = status.name,
        replyToJson = replyTo?.let { json.encodeToString(StoredReplyPreview.serializer(), it.toStored()) },
        reactionsJson = json.encodeToString(
            ListSerializer(StoredReaction.serializer()),
            reactions.map { StoredReaction(it.emoji, it.userIds) },
        ),
        isEdited = isEdited,
        isDeleted = isDeleted,
    )

    private fun ChatMessageEntity.toDomain(): ChatMessage {
        val replyTo = replyToJson?.let { raw ->
            runCatching { json.decodeFromString(StoredReplyPreview.serializer(), raw).toDomain() }.getOrNull()
        }
        val reactions = runCatching {
            json.decodeFromString(ListSerializer(StoredReaction.serializer()), reactionsJson)
                .map { MessageReaction(it.emoji, it.userIds) }
        }.getOrElse { emptyList() }

        return ChatMessage(
            id = id,
            clientMessageId = clientMessageId,
            conversationId = conversationId,
            senderId = senderId,
            content = content,
            type = runCatching { MessageType.valueOf(type) }.getOrDefault(MessageType.TEXT),
            createdAt = createdAt,
            createdAtMillis = createdAtMillis,
            status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.SENT),
            replyTo = replyTo,
            reactions = reactions,
            isEdited = isEdited,
            isDeleted = isDeleted,
        )
    }

    @Serializable
    private data class StoredReaction(
        val emoji: String,
        val userIds: List<String>,
    )

    @Serializable
    private data class StoredReplyPreview(
        val messageId: String,
        val senderId: String,
        val senderName: String,
        val content: String,
        val type: String,
    ) {
        fun toDomain() = ReplyPreview(
            messageId = messageId,
            senderId = senderId,
            senderName = senderName,
            content = content,
            type = runCatching { MessageType.valueOf(type) }.getOrDefault(MessageType.TEXT),
        )
    }

    private fun ReplyPreview.toStored() = StoredReplyPreview(
        messageId = messageId,
        senderId = senderId,
        senderName = senderName,
        content = content,
        type = type.name,
    )

    @Serializable
    private data class StoredMessage(
        val id: String,
        val clientMessageId: String? = null,
        val conversationId: String,
        val senderId: String,
        val content: String,
        val type: String,
        val createdAt: String,
        val createdAtMillis: Long,
        val status: String,
        val replyTo: StoredReplyPreview? = null,
        val reactions: List<StoredReaction> = emptyList(),
        val isEdited: Boolean = false,
        val isDeleted: Boolean = false,
    ) {
        fun toDomain() = ChatMessage(
            id = id,
            clientMessageId = clientMessageId,
            conversationId = conversationId,
            senderId = senderId,
            content = content,
            type = runCatching { MessageType.valueOf(type) }.getOrDefault(MessageType.TEXT),
            createdAt = createdAt,
            createdAtMillis = createdAtMillis,
            status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.SENT),
            replyTo = replyTo?.toDomain(),
            reactions = reactions.map { MessageReaction(it.emoji, it.userIds) },
            isEdited = isEdited,
            isDeleted = isDeleted,
        )
    }

    private fun ChatMessage.toStored() = StoredMessage(
        id = id,
        clientMessageId = clientMessageId,
        conversationId = conversationId,
        senderId = senderId,
        content = content,
        type = type.name,
        createdAt = createdAt,
        createdAtMillis = createdAtMillis,
        status = status.name,
        replyTo = replyTo?.toStored(),
        reactions = reactions.map { StoredReaction(it.emoji, it.userIds) },
        isEdited = isEdited,
        isDeleted = isDeleted,
    )
}
