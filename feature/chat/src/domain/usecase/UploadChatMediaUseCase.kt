package com.ranjan.somiq.chat.domain.usecase

import com.ranjan.somiq.chat.domain.repository.ChatRepository

class UploadChatMediaUseCase(
    private val chatRepository: ChatRepository,
) {
    suspend operator fun invoke(bytes: ByteArray, fileName: String): Result<String> =
        chatRepository.uploadChatMedia(bytes = bytes, fileName = fileName)
}
