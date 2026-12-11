package com.ranjan.somiq.feed.domain.sync

import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.core.domain.sync.EntityStore
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.domain.model.CreatePostRequest
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.model.ToggleResponse
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import com.ranjan.somiq.feed.domain.repository.CommentRepository
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import com.ranjan.somiq.feed.domain.usecase.GetCommentsUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostsByUserUseCase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PostAndCommentStoreTest {

    private fun samplePost(id: String, authorId: String = "user-1") = Post(
        id = id,
        caption = "Hello $id",
        authorId = authorId,
        authorName = "Ranjan",
        authorUsername = "ranjan",
        authorProfilePictureUrl = "/uploads/user-1/profile_pic/avatar.jpg",
        createdAt = 1_700_000_000_000L,
        updatedAt = null,
        mediaUrls = listOf("/uploads/user-1/posts/123/photo.jpg"),
        likesCount = 0L,
        bookmarksCount = 0L,
    )

    private fun sampleComment(id: String, likesCount: Long = 2L) = CommentResponse(
        id = id,
        content = "Comment $id",
        authorId = "user-1",
        authorName = "Ranjan",
        authorUsername = "ranjan",
        authorProfilePictureUrl = null,
        createdAt = 1_700_000_000_000L,
        updatedAt = null,
        likesCount = likesCount,
        repliesCount = 0L,
        isLiked = false,
    )

    @Test
    fun `post creation and updates sync normalized observers and collections without duplicates`(): Unit = runBlocking {
        val postStore = EntityStore<String, Post>(clock = { 1_000L })
        val first = samplePost("post-1", authorId = "user-1")
        val second = samplePost("post-2", authorId = "user-1")
        postStore.setCollection("user:user-1", listOf(first.id to first))

        val createdDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000) { postStore.events.first() }
        }
        postStore.create(second.id, second, prependToCollections = listOf("user:user-1"))
        assertEquals(EntityEvent.Created("post-2", second), createdDeferred.await())
        assertEquals(listOf("post-2", "post-1"), postStore.observeList("user:user-1").first().map { it.id })

        postStore.create(second.id, second, prependToCollections = listOf("user:user-1"))
        assertEquals(listOf("post-2", "post-1"), postStore.observeList("user:user-1").first().map { it.id })

        postStore.upsert("post-1", first.copy(caption = "Updated"))
        assertEquals("Updated", postStore.observe("post-1").first()?.caption)
        assertEquals("Updated", postStore.observeList("user:user-1").first().last().caption)
    }

    @Test
    fun `cache-first use cases skip network fetch unless NetworkOnly policy is passed`(): Unit = runBlocking {
        val postStore = EntityStore<String, Post>(clock = { 1_000L })
        val commentStore = EntityStore<String, CommentResponse>(clock = { 1_000L })
        var remotePostFetches = 0
        var remoteUserPostFetches = 0
        var remoteCommentFetches = 0

        val fakeFeedRepo = object : FeedRepository {
            override val bookmarkedPostsFlow: Flow<List<Post>> = postStore.observeList("bookmarks")
            override val postEvents: SharedFlow<EntityEvent<String, Post>> = postStore.events
            override fun observePost(postId: String): Flow<Post?> = postStore.observe(postId)
            override fun observeUserPosts(userId: String): Flow<List<Post>> = postStore.observeList("user:$userId")
            override suspend fun getFeedPage(after: String?, limit: Int): Result<PaginationResult<Post>> = error("unused")
            override suspend fun getPostsByUser(userId: String, policy: CachePolicy): Result<List<Post>> =
                postStore.getListOrFetch("user:$userId", policy, Post::id) {
                    remoteUserPostFetches++
                    Result.success(listOf(samplePost("p-1", authorId = userId)))
                }
            override suspend fun getBookmarkedPosts(policy: CachePolicy): Result<List<Post>> = Result.success(emptyList())
            override suspend fun getPost(postId: String, policy: CachePolicy): Result<Post> =
                postStore.getOrFetch(postId, policy) {
                    remotePostFetches++
                    Result.success(samplePost(postId))
                }
            override suspend fun createPost(request: CreatePostRequest): Result<Post> = error("unused")
            override suspend fun updatePost(postId: String, request: UpdatePostRequest): Result<Post> = error("unused")
            override suspend fun deletePost(postId: String): Result<Unit> = Result.success(Unit)
            override suspend fun uploadImage(imageBytes: ByteArray, fileName: String): Result<String> = Result.success("")
            override suspend fun toggleLike(postId: String): Result<ToggleResponse> = error("unused")
            override suspend fun toggleBookmark(postId: String): Result<ToggleResponse> = error("unused")
            override suspend fun getPostLikes(postId: String, policy: CachePolicy): Result<List<PostLiker>> =
                Result.success(emptyList())
        }

        val fakeCommentRepo = object : CommentRepository {
            override fun observeComments(postId: String): Flow<List<CommentResponse>> =
                commentStore.observeList("post:$postId")
            override suspend fun getComments(
                postId: String,
                parentCommentId: String?,
                after: String?,
                limit: Int,
                policy: CachePolicy,
            ): Result<List<CommentResponse>> = commentStore.getListOrFetch(
                collectionKey = "post:$postId",
                policy = policy,
                idOf = CommentResponse::id,
            ) {
                remoteCommentFetches++
                Result.success(listOf(sampleComment("c-1")))
            }
            override suspend fun createComment(
                postId: String,
                content: String,
                parentCommentId: String?,
            ): Result<CommentResponse> = error("unused")
            override suspend fun updateComment(commentId: String, content: String): Result<CommentResponse> = error("unused")
            override suspend fun deleteComment(commentId: String): Result<Unit> = Result.success(Unit)
            override suspend fun toggleLike(commentId: String): Result<Boolean> {
                val res = commentStore.runOptimistic(
                    id = commentId,
                    transform = { it.copy(isLiked = true, likesCount = it.likesCount + 1) },
                    block = { Result.success(false) },
                    isSuccess = { it },
                )
                return res
            }
        }

        val getPost = GetPostUseCase(fakeFeedRepo)
        val getPostsByUser = GetPostsByUserUseCase(fakeFeedRepo)
        val getComments = GetCommentsUseCase(fakeCommentRepo)

        getPostsByUser("user-1")
        getPostsByUser("user-1")
        assertEquals(1, remoteUserPostFetches)

        // Post already cached by getPostsByUser -> no remote fetch
        getPost("p-1")
        assertEquals(0, remotePostFetches)
        getPost("p-1", policy = CachePolicy.NetworkOnly)
        assertEquals(1, remotePostFetches)

        // Comments cached until NetworkOnly
        getComments(postId = "p-1")
        assertEquals(1, remoteCommentFetches)
        assertFalse(getComments.observe("p-1").first().first().isLiked)

        // Failed comment like rolls back automatically
        fakeCommentRepo.toggleLike("c-1")
        assertFalse(getComments.observe("p-1").first().first().isLiked)
        assertEquals(2L, getComments.observe("p-1").first().first().likesCount)

        getComments(postId = "p-1", policy = CachePolicy.NetworkOnly)
        assertEquals(2, remoteCommentFetches)
        assertTrue(getPost.observe("p-1").first() != null)
    }
}
