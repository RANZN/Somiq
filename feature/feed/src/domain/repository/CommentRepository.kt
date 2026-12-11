package com.ranjan.somiq.feed.domain.repository

import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.feed.data.model.CommentResponse
import kotlinx.coroutines.flow.Flow

interface CommentRepository {
    fun observeComments(postId: String): Flow<List<CommentResponse>>

    suspend fun getComments(
        postId: String,
        parentCommentId: String? = null,
        after: String? = null,
        limit: Int = 20,
        policy: CachePolicy = CachePolicy.CacheFirst()
    ): Result<List<CommentResponse>>

    suspend fun createComment(
        postId: String,
        content: String,
        parentCommentId: String? = null
    ): Result<CommentResponse>

    suspend fun updateComment(commentId: String, content: String): Result<CommentResponse>

    suspend fun deleteComment(commentId: String): Result<Unit>

    suspend fun toggleLike(commentId: String): Result<Boolean>
}
