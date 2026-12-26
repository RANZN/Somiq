package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.repository.ChatRepository

class DeleteMessageUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(
        conversationId: String,
        messageId: String,
    ): Result<Unit> = chatRepository.deleteMessage(
        conversationId = conversationId,
        messageId = messageId,
    )
}
