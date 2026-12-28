package com.ranjan.somiq.core.platform

enum class MediaType {
    IMAGE, VIDEO
}

interface MediaPicker {
    suspend fun pickMedia(type: MediaType): String?
    suspend fun pickMultipleImages(maxCount: Int = 10): List<String> =
        listOfNotNull(pickMedia(MediaType.IMAGE))
    suspend fun pickMultipleMedia(maxCount: Int = 10): List<String> =
        pickMultipleImages(maxCount)
}
