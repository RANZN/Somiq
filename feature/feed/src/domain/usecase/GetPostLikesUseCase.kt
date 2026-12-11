package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.repository.FeedRepository

class GetPostLikesUseCase(
    private val feedRepository: FeedRepository
) {
    suspend operator fun invoke(postId: String): Result<List<PostLiker>> {
        return feedRepository.getPostLikes(postId)
    }
}
