package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

class GetPostUseCase(
    private val repository: FeedRepository
) {
    val events: SharedFlow<EntityEvent<String, Post>> = repository.postEvents

    fun observe(postId: String): Flow<Post?> = repository.observePost(postId)

    suspend operator fun invoke(
        postId: String,
        policy: CachePolicy = CachePolicy.CacheFirst(),
    ): Result<Post> = repository.getPost(postId, policy)
}
