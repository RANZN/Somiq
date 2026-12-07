package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import com.ranjan.somiq.feed.domain.repository.FeedRepository

class UpdatePostUseCase(
    private val repository: FeedRepository,
) {
    suspend operator fun invoke(postId: String, request: UpdatePostRequest): Result<Post> {
        return repository.updatePost(postId, request)
    }
}
