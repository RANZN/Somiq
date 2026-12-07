package com.ranjan.somiq.createpost

import com.ranjan.somiq.core.domain.PostUploadService
import com.ranjan.somiq.core.domain.UploadState
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.core.presentation.error.AppError
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.feed.domain.model.CreatePostRequest
import com.ranjan.somiq.feed.domain.usecase.CreatePostUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PostUploadManager(
    private val createPostUseCase: CreatePostUseCase,
    private val uploadScope: CoroutineScope,
) : PostUploadService {

    private data class PendingUpload(
        val caption: String,
        val imageUris: List<String>,
        val location: String?,
        val tags: List<String>,
        val commentsDisabled: Boolean,
    )

    private val _uploadState = MutableStateFlow<UploadState>(UploadState.Idle)
    override val uploadState: StateFlow<UploadState> = _uploadState.asStateFlow()
    private var uploadJob: Job? = null
    private var lastUpload: PendingUpload? = null

    override fun uploadPost(
        caption: String,
        imageUris: List<String>,
        location: String?,
        tags: List<String>,
        commentsDisabled: Boolean,
    ) {
        val pending = PendingUpload(
            caption = caption,
            imageUris = imageUris,
            location = location,
            tags = tags,
            commentsDisabled = commentsDisabled,
        )
        lastUpload = pending
        startUpload(pending)
    }

    override fun retryUpload() {
        val pending = lastUpload ?: return
        startUpload(pending)
    }

    private fun startUpload(pending: PendingUpload) {
        uploadJob?.cancel()
        _uploadState.value = UploadState.Uploading(pending.caption, pending.imageUris)
        uploadJob = uploadScope.launch {
            val mediaList = mutableListOf<ByteArray>()
            for (uri in pending.imageUris) {
                val bytes = readUriToBytes(uri)
                if (bytes == null || bytes.isEmpty()) {
                    val appError = AppError.Custom(CreatePostContract.ScreenError.CouldNotReadImage)
                    _uploadState.value = UploadState.Failed(
                        error = appError,
                        caption = pending.caption,
                        imageUris = pending.imageUris,
                    )
                    return@launch
                }
                mediaList.add(bytes)
            }

            val request = CreatePostRequest(
                caption = pending.caption,
                media = mediaList,
                location = pending.location,
                tags = pending.tags,
                commentsDisabled = pending.commentsDisabled,
            )

            createPostUseCase(request).fold(
                onSuccess = {
                    lastUpload = null
                    _uploadState.value = UploadState.Success
                },
                onFailure = { e ->
                    val appError = e.toAppError(CreatePostContract.ScreenError.CreatePostFailed)
                    _uploadState.value = UploadState.Failed(
                        error = appError,
                        caption = pending.caption,
                        imageUris = pending.imageUris,
                    )
                },
            )
        }
    }

    override fun cancelUpload() {
        uploadJob?.cancel()
        lastUpload = null
        _uploadState.value = UploadState.Idle
    }

    fun resetToIdle() {
        cancelUpload()
    }
}
