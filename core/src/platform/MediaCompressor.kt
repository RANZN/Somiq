package com.ranjan.somiq.core.platform

import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedMedia(
    val bytes: ByteArray,
    val extensionOverride: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedMedia) return false
        return bytes.contentEquals(other.bytes) && extensionOverride == other.extensionOverride
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + (extensionOverride?.hashCode() ?: 0)
        return result
    }
}

internal const val CHAT_MAX_IMAGE_DIMENSION = 1600
internal const val CHAT_IMAGE_JPEG_QUALITY = 82

internal fun computeScaledDimensions(
    width: Int,
    height: Int,
    maxDimension: Int = CHAT_MAX_IMAGE_DIMENSION,
): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return width to height
    val longest = max(width, height)
    if (longest <= maxDimension) return width to height
    val scale = maxDimension.toFloat() / longest.toFloat()
    val targetW = (width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (height * scale).roundToInt().coerceAtLeast(1)
    return targetW to targetH
}

internal fun pickSmallerOrOriginal(
    original: ByteArray,
    compressed: ByteArray?,
    extensionOverride: String,
): CompressedMedia {
    if (compressed != null && compressed.isNotEmpty() && compressed.size < original.size) {
        return CompressedMedia(bytes = compressed, extensionOverride = extensionOverride)
    }
    return CompressedMedia(bytes = original, extensionOverride = null)
}

expect suspend fun compressMediaForUpload(
    sourceUri: String,
    bytes: ByteArray,
    isVideo: Boolean,
): CompressedMedia
