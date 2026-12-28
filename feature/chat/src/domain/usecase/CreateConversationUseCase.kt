package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatConversation
import com.ranjan.somiq.chat.domain.repository.ChatRepository

class CreateConversationUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend fun direct(targetUserId: String): Result<ChatConversation> =
        chatRepository.createOrGetDirectConversation(targetUserId)

    suspend fun group(
        title: String?,
        participantIds: List<String>,
    ): Result<ChatConversation> =
        chatRepository.createGroupConversation(title = title, participantIds = participantIds)
}
