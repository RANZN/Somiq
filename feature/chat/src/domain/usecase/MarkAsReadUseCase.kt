package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.repository.ChatRepository

class MarkAsReadUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(conversationId: String, messageId: String): Result<Unit> =
        chatRepository.markAsRead(conversationId = conversationId, messageId = messageId)
}
