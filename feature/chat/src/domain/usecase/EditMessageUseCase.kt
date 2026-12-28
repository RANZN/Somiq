package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.repository.ChatRepository

class EditMessageUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(
        conversationId: String,
        messageId: String,
        newContent: String,
    ): Result<ChatMessage> = chatRepository.editMessage(
        conversationId = conversationId,
        messageId = messageId,
        newContent = newContent,
    )
}
