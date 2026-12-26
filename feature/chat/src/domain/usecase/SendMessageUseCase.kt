package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.model.ChatMessage
import com.ranjan.somiq.chat.domain.model.MessageType
import com.ranjan.somiq.chat.domain.model.ReplyPreview
import com.ranjan.somiq.chat.domain.repository.ChatRepository

class SendMessageUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(
        conversationId: String,
        content: String,
        type: MessageType = MessageType.TEXT,
        clientMessageId: String,
        replyTo: ReplyPreview? = null,
    ): Result<ChatMessage> = chatRepository.sendMessage(
        conversationId = conversationId,
        content = content,
        type = type,
        clientMessageId = clientMessageId,
        replyTo = replyTo,
    )

    suspend fun retry(
        conversationId: String,
        clientMessageId: String,
    ): Result<ChatMessage> = chatRepository.retryFailedMessage(
        conversationId = conversationId,
        clientMessageId = clientMessageId,
    )
}
