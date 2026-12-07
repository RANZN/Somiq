package com.ranjan.somiq.core.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JvmMediaPicker(
    private val parentFrame: Frame? = null
) : MediaPicker {

    override suspend fun pickMedia(type: MediaType): String? = withContext(Dispatchers.IO) {
        val dialog = FileDialog(parentFrame, "Select Media", FileDialog.LOAD)

        dialog.file = when (type) {
            MediaType.IMAGE -> "*.jpg;*.jpeg;*.png;*.gif"
            MediaType.VIDEO -> "*.mp4;*.mov;*.avi;*.mkv"
        }

        dialog.isVisible = true

        val directory = dialog.directory
        val file = dialog.file

        if (directory != null && file != null) {
            File(directory, file).absolutePath
        } else {
            null
        }
    }

    override suspend fun pickMultipleImages(maxCount: Int): List<String> = withContext(Dispatchers.IO) {
        val dialog = FileDialog(parentFrame, "Select Images", FileDialog.LOAD)
        dialog.isMultipleMode = true
        dialog.file = "*.jpg;*.jpeg;*.png;*.gif"
        dialog.isVisible = true

        val selected = dialog.files
            .map { it.absolutePath }
            .take(maxCount)
        if (selected.isNotEmpty()) {
            selected
        } else {
            val directory = dialog.directory
            val file = dialog.file
            if (directory != null && file != null) {
                listOf(File(directory, file).absolutePath)
            } else {
                emptyList()
            }
        }
    }
}
