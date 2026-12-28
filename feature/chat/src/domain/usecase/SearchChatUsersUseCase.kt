package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.domain.repository.ChatRepository

class SearchChatUsersUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(query: String): Result<List<ChatParticipant>> =
        chatRepository.searchUsers(query)
}
