package com.ranjan.somiq.feed.data.repository

import com.ranjan.somiq.core.data.network.safeApiCall
import com.ranjan.somiq.core.domain.common.model.PaginationResult
import com.ranjan.somiq.feed.data.model.*
import com.ranjan.somiq.feed.data.mapper.*
import com.ranjan.somiq.feed.domain.model.CreatePostRequest
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.PostLiker
import com.ranjan.somiq.feed.domain.model.ToggleResponse
import com.ranjan.somiq.feed.domain.model.UpdatePostRequest
import com.ranjan.somiq.feed.domain.repository.FeedRepository
import com.ranjan.somiq.feed.data.cache.InMemoryPostCache
import com.ranjan.somiq.feed.data.cache.PostCacheEvent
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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import com.ranjan.somiq.core.util.currentTimeMillis
import com.ranjan.somiq.core.util.inferImageContentType
import com.ranjan.somiq.core.util.inferImageExtension
import com.ranjan.somiq.core.util.mimeTypeForImageExtension

class FeedRepositoryImpl(
    private val httpClient: HttpClient,
    private val cache: InMemoryPostCache
) : FeedRepository {

    override val myPostsFlow: StateFlow<List<Post>> = cache.myPostsFlow
    override val bookmarkedPostsFlow: StateFlow<List<Post>> = cache.bookmarkedPostsFlow
    override val postEvents: SharedFlow<PostCacheEvent> = cache.postEvents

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
                cache.cachePosts(posts)
                PaginationResult(
                    data = posts,
                    nextCursor = dtoResult.nextCursor
                )
            }
        )
    }

    override suspend fun getPostsByUser(userId: String): Result<List<Post>> {
        return safeApiCall(
            apiCall = { httpClient.get("v1/posts?authorId=$userId") },
            onSuccess = { response ->
                val posts = response.body<PaginationResult<PostDto>>().data.map { it.toDomain() }
                cache.cachePosts(posts)
                cache.setMyPosts(posts)
                posts
            }
        )
    }

    override suspend fun getBookmarkedPosts(): Result<List<Post>> {
        return safeApiCall(
            apiCall = { httpClient.get("v1/posts/bookmarks") },
            onSuccess = { response ->
                val posts = response.body<PaginationResult<PostDto>>().data.map { it.toDomain() }
                cache.cachePosts(posts)
                cache.setBookmarkedPosts(posts)
                posts
            }
        )
    }

    override suspend fun getPost(postId: String): Result<Post> {
        return safeApiCall(
            apiCall = { httpClient.get("v1/posts/$postId") },
            onSuccess = { response ->
                val post = response.body<PostDto>().toDomain()
                cache.cachePost(post)
                post
            }
        )
    }

    override suspend fun getCachedPost(postId: String): Post? = cache.getPost(postId)

    override suspend fun toggleLike(postId: String): Result<ToggleResponse> {
        return safeApiCall(
            apiCall = { httpClient.post("v1/posts/$postId/like") },
            onSuccess = { response ->
                val toggleResult = response.body<ToggleResponseDto>().toDomain()
                cache.updateLikeStatus(postId, toggleResult.isLiked, toggleResult.likesCount)
                toggleResult
            }
        )
    }

    override suspend fun toggleBookmark(postId: String): Result<ToggleResponse> {
        return safeApiCall(
            apiCall = { httpClient.post("v1/posts/$postId/bookmark") },
            onSuccess = { response ->
                val toggleResult = response.body<ToggleResponseDto>().toDomain()
                cache.updateBookmarkStatus(postId, toggleResult.isBookmarked, toggleResult.bookmarksCount)
                toggleResult
            }
        )
    }

    override suspend fun createPost(request: CreatePostRequest): Result<Post> {
        return safeApiCall(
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

                            // Append all media files
                            request.media.forEachIndexed { index, bytes ->
                                val ext = inferImageExtension(bytes = bytes)
                                val fileName = "media_${index}_${currentTimeMillis()}.$ext"
                                val contentType = mimeTypeForImageExtension(ext)
                                append(
                                    key = fileName,
                                    value = bytes,
                                    headers = Headers.build {
                                        append(HttpHeaders.ContentType, contentType)
                                        append(
                                            HttpHeaders.ContentDisposition,
                                            "filename=\"$fileName\""
                                        )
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
                val createdPost = response.body<PostDto>().toDomain()
                cache.addPostToMyPosts(createdPost)
                createdPost
            }
        )
    }

    override suspend fun updatePost(postId: String, request: UpdatePostRequest): Result<Post> {
        return safeApiCall(
            apiCall = {
                httpClient.patch("v1/posts/$postId") {
                    contentType(ContentType.Application.Json)
                    setBody(request.toDto())
                }
            },
            onSuccess = { response ->
                val updatedPost = response.body<PostDto>().toDomain()
                cache.updatePost(updatedPost)
                updatedPost
            }
        )
    }

    override suspend fun deletePost(postId: String): Result<Unit> {
        return safeApiCall(
            apiCall = { httpClient.delete("v1/posts/$postId") },
            onSuccess = {
                cache.removePost(postId)
            }
        )
    }

    override suspend fun getPostLikes(postId: String): Result<List<PostLiker>> {
        return safeApiCall(
            apiCall = { httpClient.get("v1/posts/$postId/likes") },
            onSuccess = { response ->
                response.body<PaginationResult<PostLikerDto>>().data.map { it.toDomain() }
            }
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
}
