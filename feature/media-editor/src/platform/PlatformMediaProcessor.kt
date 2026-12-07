package com.ranjan.somiq.mediaeditor.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig

expect suspend fun decodeImageBitmap(uri: String): ImageBitmap?

expect suspend fun exportEditedImage(sourceUri: String, config: MediaEditConfig): String?
