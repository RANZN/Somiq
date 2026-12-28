package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import kotlinx.coroutines.flow.StateFlow

class GetConversationsUseCase(
    private val chatRepository: ChatRepository,
) {
    val conversations: StateFlow<List<ChatConversation>>
        get() = chatRepository.conversations

    suspend fun getLocalSnapshot(): List<ChatConversation> =
        chatRepository.getLocalConversations()

    suspend fun getLocal(conversationId: String): ChatConversation? =
        chatRepository.getLocalConversation(conversationId)

    suspend fun findLocalDirect(targetUserId: String): ChatConversation? =
        chatRepository.findLocalDirectConversation(targetUserId)

    suspend fun fetchRemote(conversationId: String): Result<ChatConversation> =
        chatRepository.getConversation(conversationId)

    suspend operator fun invoke(
        limit: Int = 20,
        after: String? = null,
        refresh: Boolean = false,
    ): Result<PaginationResult<ChatConversation>> =
        chatRepository.getConversations(limit = limit, after = after, refresh = refresh)
}
