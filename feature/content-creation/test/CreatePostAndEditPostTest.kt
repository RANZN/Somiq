package com.ranjan.somiq.createpost

import com.ranjan.somiq.core.domain.PostUploadService
import com.ranjan.somiq.core.domain.UploadState
import com.ranjan.somiq.core.platform.MediaPicker
import com.ranjan.somiq.core.platform.MediaType
import com.ranjan.somiq.editpost.EditPostContract
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.MediaFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CreatePostAndEditPostTest {

    private class FakePostUploadService : PostUploadService {
        override val uploadState: StateFlow<UploadState> = MutableStateFlow(UploadState.Idle)
        var lastCaption: String? = null
        var lastUris: List<String> = emptyList()
        var lastLocation: String? = null
        var lastTags: List<String> = emptyList()
        var lastCommentsDisabled: Boolean = false

        override fun uploadPost(
            caption: String,
            imageUris: List<String>,
            location: String?,
            tags: List<String>,
            commentsDisabled: Boolean,
        ) {
            lastCaption = caption
            lastUris = imageUris
            lastLocation = location
            lastTags = tags
            lastCommentsDisabled = commentsDisabled
        }

        override fun cancelUpload() {}
    }

    private class FakeMediaPicker : MediaPicker {
        override suspend fun pickMedia(type: MediaType): String? = null
        override suspend fun pickMultipleImages(maxCount: Int): List<String> = emptyList()
    }

    @Test
    fun `images picked respects max limit and supports reorder and removal`() {
        val uploadService = FakePostUploadService()
        val vm = CreatePostViewModel(uploadService, FakeMediaPicker())

        val uris = (1..12).map { "file:///img_$it.jpg" }
        vm.handleIntent(CreatePostContract.Intent.ImagesPicked(uris))

        assertEquals(CreatePostContract.MAX_IMAGES, vm.uiState.value.selectedMedia.size)
        assertFalse(vm.uiState.value.canAddMoreImages)

        // Move index 0 -> index 2
        vm.handleIntent(CreatePostContract.Intent.MoveImage(0, 2))
        assertEquals("file:///img_2.jpg", vm.uiState.value.selectedImageUris[0])
        assertEquals("file:///img_3.jpg", vm.uiState.value.selectedImageUris[1])
        assertEquals("file:///img_1.jpg", vm.uiState.value.selectedImageUris[2])
        assertEquals(2, vm.uiState.value.focusedMediaIndex)

        // Remove index 2
        vm.handleIntent(CreatePostContract.Intent.RemoveImage(2))
        assertEquals(CreatePostContract.MAX_IMAGES - 1, vm.uiState.value.selectedMedia.size)
        assertTrue(vm.uiState.value.canAddMoreImages)
    }

    @Test
    fun `saving edited media updates editedUri while preserving originalUri`() {
        val vm = CreatePostViewModel(FakePostUploadService(), FakeMediaPicker())
        vm.handleIntent(CreatePostContract.Intent.ImagesPicked(listOf("file:///orig.jpg")))
        vm.handleIntent(CreatePostContract.Intent.OpenEditor(0))
        assertEquals(0, vm.uiState.value.editingMediaIndex)

        val editConfig = MediaEditConfig(filter = MediaFilter.VIVID)
        vm.handleIntent(
            CreatePostContract.Intent.SaveEditedMedia(
                index = 0,
                editedUri = "file:///edited.jpg",
                editConfig = editConfig,
            )
        )

        val item = vm.uiState.value.selectedMedia.first()
        assertEquals("file:///orig.jpg", item.originalUri)
        assertEquals("file:///edited.jpg", item.editedUri)
        assertTrue(item.isEdited)
        assertNull(vm.uiState.value.editingMediaIndex)
    }

    @Test
    fun `hashtags tags location and post upload forward metadata`() {
        val uploadService = FakePostUploadService()
        val vm = CreatePostViewModel(uploadService, FakeMediaPicker())

        vm.handleIntent(CreatePostContract.Intent.ImagesPicked(listOf("file:///a.jpg")))
        vm.handleIntent(CreatePostContract.Intent.CaptionChange("Sunset"))
        vm.handleIntent(CreatePostContract.Intent.AppendHashtag("travel"))
        vm.handleIntent(CreatePostContract.Intent.AppendHashtag("#travel")) // duplicate ignored
        vm.handleIntent(CreatePostContract.Intent.LocationChange("  San Francisco  "))
        vm.handleIntent(CreatePostContract.Intent.TagInputChange("#nature"))
        vm.handleIntent(CreatePostContract.Intent.AddTag)
        vm.handleIntent(CreatePostContract.Intent.ToggleCommentsDisabled(true))
        vm.handleIntent(CreatePostContract.Intent.Post)

        assertEquals("Sunset #travel", uploadService.lastCaption)
        assertEquals(listOf("file:///a.jpg"), uploadService.lastUris)
        assertEquals("San Francisco", uploadService.lastLocation)
        assertEquals(listOf("nature"), uploadService.lastTags)
        assertTrue(uploadService.lastCommentsDisabled)
    }

    @Test
    fun `requestBack prompts discard dialog only when draft has changes`() {
        val vm = CreatePostViewModel(FakePostUploadService(), FakeMediaPicker())
        vm.handleIntent(CreatePostContract.Intent.RequestBack)
        assertFalse(vm.uiState.value.showDiscardDialog)

        vm.handleIntent(CreatePostContract.Intent.CaptionChange("Draft text"))
        vm.handleIntent(CreatePostContract.Intent.RequestBack)
        assertTrue(vm.uiState.value.showDiscardDialog)

        vm.handleIntent(CreatePostContract.Intent.DismissDiscardDialog)
        assertFalse(vm.uiState.value.showDiscardDialog)
    }

    @Test
    fun `edit post uiState tracks changes and canSave accurately`() {
        val base = EditPostContract.UiState(
            postId = "p1",
            isLoading = false,
            mediaUrls = listOf("https://example.com/1.jpg"),
            initialMediaUrls = listOf("https://example.com/1.jpg"),
            caption = "Original",
            initialCaption = "Original",
        )
        assertFalse(base.hasChanges)
        assertFalse(base.canSave)

        val edited = base.copy(caption = "Updated")
        assertTrue(edited.hasChanges)
        assertTrue(edited.canSave)
    }
}
