package com.ranjan.somiq.feed.data.repository

import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityStore
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.data.model.CreateCommentRequest
import com.ranjan.somiq.feed.data.model.UpdateCommentRequest
import com.ranjan.somiq.feed.domain.repository.CommentRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.Flow

class CommentRepositoryImpl(
    private val httpClient: HttpClient,
    private val commentStore: EntityStore<String, CommentResponse> = EntityStore(),
) : CommentRepository {

    override fun observeComments(postId: String): Flow<List<CommentResponse>> =
        commentStore.observeList(postKey(postId))

    override suspend fun getComments(
        postId: String,
        parentCommentId: String?,
        after: String?,
        limit: Int,
        policy: CachePolicy
    ): Result<List<CommentResponse>> {
        val fetchRemote: suspend () -> Result<List<CommentResponse>> = {
            val queryParams = buildString {
                append("postId=$postId")
                if (parentCommentId != null) append("&parentCommentId=$parentCommentId")
                if (after != null) append("&after=$after")
                append("&limit=$limit")
            }
            safeApiCall(
                apiCall = { httpClient.get("v1/comments?$queryParams") },
                onSuccess = { response -> response.body<PaginationResult<CommentResponse>>().data }
            )
        }

        return if (parentCommentId == null && after == null) {
            commentStore.getListOrFetch(postKey(postId), policy, CommentResponse::id, fetchRemote)
        } else {
            fetchRemote()
        }
    }

    override suspend fun createComment(
        postId: String,
        content: String,
        parentCommentId: String?
    ): Result<CommentResponse> =
        safeApiCall<CommentResponse>(
            apiCall = {
                httpClient.post("v1/comments?postId=$postId") {
                    contentType(ContentType.Application.Json)
                    setBody(CreateCommentRequest(content, parentCommentId))
                }
            }
        ).onSuccess { created ->
            if (parentCommentId == null) {
                commentStore.create(created.id, created)
                commentStore.addToCollection(postKey(postId), created.id)
            }
        }

    override suspend fun updateComment(commentId: String, content: String): Result<CommentResponse> =
        safeApiCall<CommentResponse>(
            apiCall = {
                httpClient.put("v1/comments/$commentId") {
                    contentType(ContentType.Application.Json)
                    setBody(UpdateCommentRequest(content))
                }
            }
        ).onSuccess { updated ->
            commentStore.upsert(updated.id, updated)
        }

    override suspend fun deleteComment(commentId: String): Result<Unit> =
        safeApiCall<Unit>(
            apiCall = { httpClient.delete("v1/comments/$commentId") }
        ).onSuccess {
            commentStore.delete(commentId)
        }

    override suspend fun toggleLike(commentId: String): Result<Boolean> =
        commentStore.runOptimistic(
            id = commentId,
            transform = { comment ->
                val nextLiked = !comment.isLiked
                comment.copy(
                    isLiked = nextLiked,
                    likesCount = (comment.likesCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L),
                )
            },
            block = {
                safeApiCall(
                    apiCall = { httpClient.post("v1/comments/$commentId/like") },
                    onSuccess = { response -> response.status.value == 200 }
                )
            },
            isSuccess = { it },
        )

    private companion object {
        fun postKey(postId: String): String = "post:$postId"
    }
}
