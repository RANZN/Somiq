package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.SocketConnectionState
import com.ranjan.somiq.chat.domain.model.SocketErrorEvent
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class ChatRealtimeUseCase(
    private val chatRepository: ChatRepository,
) {
    val connectionState: StateFlow<SocketConnectionState>
        get() = chatRepository.connectionState

    val typingByConversation: StateFlow<Map<String, Set<String>>>
        get() = chatRepository.typingByConversation

    val reconnected: SharedFlow<Unit>
        get() = chatRepository.reconnected

    val socketErrors: SharedFlow<SocketErrorEvent>
        get() = chatRepository.socketErrors

    fun ensureSocketStarted() = chatRepository.ensureSocketStarted()

    suspend fun connectNow() = chatRepository.connectSocketNow()

    fun setActiveConversation(conversationId: String?) =
        chatRepository.setActiveConversation(conversationId)

    fun observeTypingUsers(conversationId: String): Flow<Set<String>> =
        chatRepository.observeTypingUsers(conversationId)

    fun observeLastReadByOthers(conversationId: String): Flow<String?> =
        chatRepository.observeLastReadByOthers(conversationId)

    suspend fun sendTyping(conversationId: String, isTyping: Boolean) =
        chatRepository.sendTyping(conversationId = conversationId, isTyping = isTyping)
}
