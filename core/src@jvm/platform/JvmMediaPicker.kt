package com.ranjan.somiq.core.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JvmMediaPicker(
    private val parentFrame: Frame? = null
) : MediaPicker {

    override suspend fun pickMedia(type: MediaType): String? = withContext(Dispatchers.Main) {
        val dialog = FileDialog(parentFrame, "Select Media", FileDialog.LOAD)
        try {
            dialog.filenameFilter = extensionFilterFor(extensionsFor(type))
            dialog.isVisible = true

            val directory = dialog.directory
            val file = dialog.file
            if (directory != null && file != null) {
                File(directory, file).toURI().toString()
            } else {
                null
            }
        } finally {
            dialog.dispose()
        }
    }

    override suspend fun pickMultipleImages(maxCount: Int): List<String> =
        pickMultipleWithExtensions(
            title = "Select Images",
            allowed = IMAGE_EXTENSIONS,
            maxCount = maxCount,
        )

    override suspend fun pickMultipleMedia(maxCount: Int): List<String> =
        pickMultipleWithExtensions(
            title = "Select Photos or Videos",
            allowed = IMAGE_EXTENSIONS + VIDEO_EXTENSIONS,
            maxCount = maxCount,
        )

    private suspend fun pickMultipleWithExtensions(
        title: String,
        allowed: Set<String>,
        maxCount: Int,
    ): List<String> = withContext(Dispatchers.Main) {
        val dialog = FileDialog(parentFrame, title, FileDialog.LOAD)
        try {
            dialog.isMultipleMode = maxCount > 1
            dialog.filenameFilter = extensionFilterFor(allowed)
            dialog.isVisible = true

            val selected = dialog.files
                .map { it.toURI().toString() }
                .take(maxCount)
            if (selected.isNotEmpty()) {
                selected
            } else {
                val directory = dialog.directory
                val file = dialog.file
                if (directory != null && file != null) {
                    listOf(File(directory, file).toURI().toString())
                } else {
                    emptyList()
                }
            }
        } finally {
            dialog.dispose()
        }
    }

    private fun extensionsFor(type: MediaType): Set<String> = when (type) {
        MediaType.IMAGE -> IMAGE_EXTENSIONS
        MediaType.VIDEO -> VIDEO_EXTENSIONS
    }

    private fun extensionFilterFor(allowed: Set<String>): FilenameFilter =
        FilenameFilter { _, name ->
            val ext = name.substringAfterLast('.', "").lowercase()
            ext in allowed
        }

    private companion object {
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
        val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "avi", "mkv")
    }
}
