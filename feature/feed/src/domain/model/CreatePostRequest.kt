package com.ranjan.somiq.feed.domain.model

data class CreatePostRequest(
    val caption: String,
    val media: List<ByteArray> = emptyList(),
    val location: String? = null,
    val tags: List<String> = emptyList(),
    val commentsDisabled: Boolean = false,
)

data class UpdatePostRequest(
    val caption: String,
    val location: String? = null,
    val tags: List<String> = emptyList(),
    val commentsDisabled: Boolean = false,
    val keepMediaUrls: List<String>? = null,
)
