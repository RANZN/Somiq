package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import kotlinx.coroutines.flow.Flow

class GetPostsByUserUseCase(
    private val repository: FeedRepository
) {
    fun observeUserPosts(userId: String): Flow<List<Post>> = repository.observeUserPosts(userId)

    suspend operator fun invoke(
        userId: String,
        policy: CachePolicy = CachePolicy.CacheFirst(),
    ): Result<List<Post>> {
        return repository.getPostsByUser(userId, policy)
    }
}
