package com.ranjan.somiq.feed.data.repository

import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.domain.sync.EntityEvent
import com.ranjan.somiq.core.domain.sync.EntityStore
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.inferImageContentType
import com.ranjan.somiq.core.util.inferImageExtension
import com.ranjan.somiq.core.util.mimeTypeForImageExtension
import com.ranjan.somiq.feed.data.mapper.*
import com.ranjan.somiq.feed.data.model.*
import com.ranjan.somiq.feed.domain.model.CreatePostRequest
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.model.ToggleResponse
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

class FeedRepositoryImpl(
    private val httpClient: HttpClient,
    private val postStore: EntityStore<String, Post> = EntityStore(),
    private val likersStore: EntityStore<String, List<PostLiker>> = EntityStore(),
) : FeedRepository {

    override val bookmarkedPostsFlow: Flow<List<Post>> = postStore.observeList(BOOKMARKS_KEY)
    override val postEvents: SharedFlow<EntityEvent<String, Post>> = postStore.events

    override fun observePost(postId: String): Flow<Post?> = postStore.observe(postId)
    override fun observeUserPosts(userId: String): Flow<List<Post>> = postStore.observeList(userKey(userId))

    override suspend fun getFeedPage(after: String?, limit: Int): Result<PaginationResult<Post>> {
        val url = buildString {
            append("v1/posts?limit=$limit")
            if (!after.isNullOrBlank()) append("&after=$after")
        }
        return safeApiCall(
            apiCall = { httpClient.get(url) },
            onSuccess = { response ->
                val dtoResult = response.body<PaginationResult<PostDto>>()
                val posts = dtoResult.data.map { it.toDomain() }
                postStore.upsertAll(posts.map { it.id to it })
                PaginationResult(data = posts, nextCursor = dtoResult.nextCursor)
            }
        )
    }

    override suspend fun getPostsByUser(userId: String, policy: CachePolicy): Result<List<Post>> =
        postStore.getListOrFetch(userKey(userId), policy, Post::id) {
            safeApiCall(
                apiCall = { httpClient.get("v1/posts?authorId=$userId") },
                onSuccess = { it.body<PaginationResult<PostDto>>().data.map { dto -> dto.toDomain() } }
            )
        }

    override suspend fun getBookmarkedPosts(policy: CachePolicy): Result<List<Post>> =
        postStore.getListOrFetch(BOOKMARKS_KEY, policy, Post::id) {
            safeApiCall(
                apiCall = { httpClient.get("v1/posts/bookmarks") },
                onSuccess = { it.body<PaginationResult<PostDto>>().data.map { dto -> dto.toDomain() } }
            )
        }

    override suspend fun getPost(postId: String, policy: CachePolicy): Result<Post> =
        postStore.getOrFetch(postId, policy) {
            safeApiCall(
                apiCall = { httpClient.get("v1/posts/$postId") },
                onSuccess = { it.body<PostDto>().toDomain() }
            )
        }

    override suspend fun toggleLike(postId: String): Result<ToggleResponse> {
        likersStore.delete(postId)
        return postStore.runOptimistic(
            id = postId,
            transform = { post ->
                val nextLiked = !post.isLiked
                post.copy(
                    isLiked = nextLiked,
                    likesCount = (post.likesCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L),
                )
            },
            block = {
                safeApiCall(
                    apiCall = { httpClient.post("v1/posts/$postId/like") },
                    onSuccess = { it.body<ToggleResponseDto>().toDomain() }
                )
            },
            commit = { confirmed, response ->
                confirmed.copy(isLiked = response.isLiked, likesCount = response.likesCount)
            },
        )
    }

    override suspend fun toggleBookmark(postId: String): Result<ToggleResponse> =
        postStore.runOptimistic(
            id = postId,
            transform = { post ->
                val nextBookmarked = !post.isBookmarked
                post.copy(
                    isBookmarked = nextBookmarked,
                    bookmarksCount = (post.bookmarksCount + if (nextBookmarked) 1L else -1L).coerceAtLeast(0L),
                )
            },
            block = {
                safeApiCall(
                    apiCall = { httpClient.post("v1/posts/$postId/bookmark") },
                    onSuccess = { it.body<ToggleResponseDto>().toDomain() }
                )
            },
            commit = { confirmed, response ->
                confirmed.copy(isBookmarked = response.isBookmarked, bookmarksCount = response.bookmarksCount)
            },
            onAfterChange = { effective ->
                if (effective?.isBookmarked == true) {
                    addToCollection(BOOKMARKS_KEY, postId)
                } else {
                    removeFromCollection(BOOKMARKS_KEY, postId)
                }
            },
        )

    override suspend fun createPost(request: CreatePostRequest): Result<Post> =
        safeApiCall(
            apiCall = {
                if (request.media.isNotEmpty()) {
                    httpClient.submitFormWithBinaryData(
                        url = "v1/posts",
                        formData = formData {
                            append(key = "caption", value = request.caption)
                            request.location?.takeIf { it.isNotBlank() }?.let { loc ->
                                append(key = "location", value = loc)
                            }
                            if (request.tags.isNotEmpty()) {
                                append(key = "tags", value = request.tags.joinToString(","))
                            }
                            if (request.commentsDisabled) {
                                append(key = "commentsDisabled", value = "true")
                            }
                            request.media.forEachIndexed { index, bytes ->
                                val ext = inferImageExtension(bytes = bytes)
                                val fileName = "media_${index}_${currentTimeMillis()}.$ext"
                                val contentType = mimeTypeForImageExtension(ext)
                                append(
                                    key = fileName,
                                    value = bytes,
                                    headers = Headers.build {
                                        append(HttpHeaders.ContentType, contentType)
                                        append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                                    }
                                )
                            }
                        }
                    )
                } else {
                    httpClient.post("v1/posts") {
                        contentType(ContentType.Application.Json)
                        setBody(request.toDto())
                    }
                }
            },
            onSuccess = { response ->
                response.body<PostDto>().toDomain().also { created ->
                    postStore.create(created.id, created, prependToCollections = listOf(userKey(created.authorId)))
                }
            }
        )

    override suspend fun updatePost(postId: String, request: UpdatePostRequest): Result<Post> =
        safeApiCall(
            apiCall = {
                httpClient.patch("v1/posts/$postId") {
                    contentType(ContentType.Application.Json)
                    setBody(request.toDto())
                }
            },
            onSuccess = { response ->
                response.body<PostDto>().toDomain().also { updated ->
                    postStore.upsert(updated.id, updated)
                }
            }
        )

    override suspend fun deletePost(postId: String): Result<Unit> =
        safeApiCall(
            apiCall = { httpClient.delete("v1/posts/$postId") },
            onSuccess = {
                postStore.delete(postId)
                likersStore.delete(postId)
            }
        )

    override suspend fun getPostLikes(postId: String, policy: CachePolicy): Result<List<PostLiker>> =
        likersStore.getOrFetch(postId, policy) {
            safeApiCall(
                apiCall = { httpClient.get("v1/posts/$postId/likes") },
                onSuccess = { it.body<PaginationResult<PostLikerDto>>().data.map { dto -> dto.toDomain() } }
            )
        }

    override suspend fun uploadImage(imageBytes: ByteArray, fileName: String): Result<String> {
        val contentType = inferImageContentType(fileName, imageBytes)
        return safeApiCall(
            apiCall = {
                httpClient.submitFormWithBinaryData(
                    url = "v1/media/upload",
                    formData = formData {
                        append(
                            key = "file",
                            value = imageBytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, contentType)
                                append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                            }
                        )
                    }
                )
            },
            onSuccess = { response -> response.body<UploadResponse>().url }
        )
    }

    private companion object {
        const val BOOKMARKS_KEY = "bookmarks"
        fun userKey(userId: String): String = "user:$userId"
    }
}
