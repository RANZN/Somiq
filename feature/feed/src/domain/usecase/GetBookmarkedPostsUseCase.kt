package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import kotlinx.coroutines.flow.Flow

class GetBookmarkedPostsUseCase(
    private val repository: FeedRepository
) {
    val bookmarkedPostsFlow: Flow<List<Post>> = repository.bookmarkedPostsFlow

    suspend operator fun invoke(
        policy: CachePolicy = CachePolicy.CacheFirst(),
    ): Result<List<Post>> {
        return repository.getBookmarkedPosts(policy)
    }
}
