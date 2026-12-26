package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.repository.ChatRepository

class ToggleReactionUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(
        conversationId: String,
        messageId: String,
        emoji: String,
    ): Result<Unit> = chatRepository.toggleReaction(
        conversationId = conversationId,
        messageId = messageId,
        emoji = emoji,
    )
}
