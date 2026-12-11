package com.ranjan.somiq.feed.domain.usecase

import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.domain.repository.CommentRepository
import kotlinx.coroutines.flow.Flow

class GetCommentsUseCase(
    private val commentRepository: CommentRepository
) {
    fun observe(postId: String): Flow<List<CommentResponse>> =
        commentRepository.observeComments(postId)

    suspend operator fun invoke(
        postId: String,
        parentCommentId: String? = null,
        after: String? = null,
        limit: Int = 20,
        policy: CachePolicy = CachePolicy.CacheFirst()
    ): Result<List<CommentResponse>> {
        return commentRepository.getComments(postId, parentCommentId, after, limit, policy)
    }
}
