package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import kotlinx.coroutines.flow.Flow

class GetMessagesUseCase(
    private val chatRepository: ChatRepository,
) {
    fun observe(conversationId: String): Flow<List<ChatMessage>> =
        chatRepository.observeMessages(conversationId)

    suspend fun getLocal(conversationId: String): List<ChatMessage> =
        chatRepository.getLocalMessages(conversationId)

    suspend operator fun invoke(
        conversationId: String,
        limit: Int = 20,
        after: String? = null,
        refresh: Boolean = false,
    ): Result<PaginationResult<ChatMessage>> =
        chatRepository.getMessages(
            conversationId = conversationId,
            limit = limit,
            after = after,
            refresh = refresh,
        )
}
