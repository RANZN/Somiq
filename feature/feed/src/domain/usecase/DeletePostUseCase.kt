package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.feed.domain.repository.FeedRepository

class DeletePostUseCase(
    private val repository: FeedRepository,
) {
    suspend operator fun invoke(postId: String): Result<Unit> {
        return repository.deletePost(postId)
    }
}
