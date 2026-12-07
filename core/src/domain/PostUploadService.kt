package com.ranjan.somiq.core.domain

import androidx.compose.runtime.Stable
import com.ranjan.somiq.core.presentation.error.AppError
import kotlinx.coroutines.flow.StateFlow

@Stable
sealed interface UploadState {
    data object Idle : UploadState
    data class Uploading(
        val caption: String,
        val imageUris: List<String>,
    ) : UploadState
    data object Success : UploadState
    data class Failed(
        val error: AppError,
        val caption: String = "",
        val imageUris: List<String> = emptyList(),
    ) : UploadState
}

interface PostUploadService {
    val uploadState: StateFlow<UploadState>
    fun uploadPost(
        caption: String,
        imageUris: List<String>,
        location: String? = null,
        tags: List<String> = emptyList(),
        commentsDisabled: Boolean = false,
    )
    fun retryUpload() {}
    fun cancelUpload()
}
