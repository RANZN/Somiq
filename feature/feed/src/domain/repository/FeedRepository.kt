package com.ranjan.somiq.feed.domain.repository

import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.feed.domain.model.CreatePostRequest
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.model.ToggleResponse
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

interface FeedRepository {
    val bookmarkedPostsFlow: Flow<List<Post>>
    val postEvents: SharedFlow<EntityEvent<String, Post>>
    fun observePost(postId: String): Flow<Post?>
    fun observeUserPosts(userId: String): Flow<List<Post>>

    suspend fun getFeedPage(after: String? = null, limit: Int = 20): Result<PaginationResult<Post>>
    suspend fun getPostsByUser(userId: String, policy: CachePolicy = CachePolicy.CacheFirst()): Result<List<Post>>
    suspend fun getBookmarkedPosts(policy: CachePolicy = CachePolicy.CacheFirst()): Result<List<Post>>
    suspend fun getPost(postId: String, policy: CachePolicy = CachePolicy.CacheFirst()): Result<Post>
    suspend fun createPost(request: CreatePostRequest): Result<Post>
    suspend fun updatePost(postId: String, request: UpdatePostRequest): Result<Post>
    suspend fun deletePost(postId: String): Result<Unit>
    suspend fun uploadImage(imageBytes: ByteArray, fileName: String): Result<String>
    suspend fun toggleLike(postId: String): Result<ToggleResponse>
    suspend fun toggleBookmark(postId: String): Result<ToggleResponse>
    suspend fun getPostLikes(postId: String, policy: CachePolicy = CachePolicy.CacheFirst()): Result<List<PostLiker>>
}
