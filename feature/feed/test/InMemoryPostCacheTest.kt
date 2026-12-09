package com.ranjan.somiq.feed.data.cache

import com.ranjan.somiq.feed.domain.model.Post
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

class InMemoryPostCacheTest {

    private fun samplePost(id: String) = Post(
        id = id,
        caption = "Hello",
        authorId = "user-1",
        authorName = "Ranjan",
        authorUsername = "ranjan",
        authorProfilePictureUrl = "/uploads/user-1/profile_pic/avatar.jpg",
        createdAt = 1_700_000_000_000L,
        updatedAt = null,
        mediaUrls = listOf("/uploads/user-1/posts/123/photo.jpg"),
        likesCount = 0,
        bookmarksCount = 0,
    )

    @Test
    fun `addPostToMyPosts prepends post and emits Created event without duplicates`() = runBlocking {
        val cache = InMemoryPostCache()
        val first = samplePost("post-1")
        val second = samplePost("post-2")
        cache.setMyPosts(listOf(first))

        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000) { cache.postEvents.first() }
        }
        cache.addPostToMyPosts(second)
        assertEquals(PostCacheEvent.Created(second), eventDeferred.await())
        assertEquals(listOf("post-2", "post-1"), cache.myPostsFlow.value.map { it.id })

        cache.addPostToMyPosts(second)
        assertEquals(listOf("post-2", "post-1"), cache.myPostsFlow.value.map { it.id })
    }
}
