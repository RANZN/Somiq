package com.ranjan.somiq.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

actual suspend fun compressMediaForUpload(
    sourceUri: String,
    bytes: ByteArray,
    isVideo: Boolean,
): CompressedMedia = withContext(Dispatchers.Default) {
    if (isVideo || bytes.isEmpty()) {
        return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)
    }

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    val origW = boundsOpts.outWidth
    val origH = boundsOpts.outHeight
    if (origW <= 0 || origH <= 0) {
        return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)
    }

    var sampleSize = 1
    while (max(origW / sampleSize, origH / sampleSize) > CHAT_MAX_IMAGE_DIMENSION * 2) {
        sampleSize *= 2
    }

    ensureActive()
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        ?: return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)

    var scaled: Bitmap? = null
    try {
        ensureActive()
        val (targetW, targetH) = computeScaledDimensions(decoded.width, decoded.height)
        val outputBitmap = if (targetW != decoded.width || targetH != decoded.height) {
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also { scaled = it }
        } else {
            decoded
        }
        val stream = ByteArrayOutputStream()
        val compressedOk = outputBitmap.compress(Bitmap.CompressFormat.JPEG, CHAT_IMAGE_JPEG_QUALITY, stream)
        val compressedBytes = if (compressedOk) stream.toByteArray() else null
        pickSmallerOrOriginal(bytes, compressedBytes, "jpg")
    } finally {
        if (scaled != null && scaled !== decoded && scaled?.isRecycled == false) {
            scaled?.recycle()
        }
        if (!decoded.isRecycled) {
            decoded.recycle()
        }
    }
}
