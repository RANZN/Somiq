package com.ranjan.somiq.core.platform

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetExportPreset1280x720
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVURLAsset
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.math.roundToInt

actual suspend fun compressMediaForUpload(
    sourceUri: String,
    bytes: ByteArray,
    isVideo: Boolean,
): CompressedMedia {
    if (bytes.isEmpty()) return CompressedMedia(bytes = bytes, extensionOverride = null)
    return if (isVideo) {
        compressVideoIos(sourceUri, bytes)
    } else {
        compressImageIos(bytes)
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private suspend fun compressImageIos(bytes: ByteArray): CompressedMedia = withContext(Dispatchers.Default) {
    val nsData = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    val image = UIImage.imageWithData(nsData) ?: return@withContext CompressedMedia(bytes, null)
    val (origW, origH) = image.size.useContents { width.roundToInt() to height.roundToInt() }
    val (targetW, targetH) = computeScaledDimensions(origW, origH)

    val resizedImage = if (targetW != origW || targetH != origH) {
        val targetSize = CGSizeMake(targetW.toDouble(), targetH.toDouble())
        UIGraphicsBeginImageContextWithOptions(targetSize, false, 1.0)
        try {
            image.drawInRect(CGRectMake(0.0, 0.0, targetW.toDouble(), targetH.toDouble()))
            UIGraphicsGetImageFromCurrentImageContext() ?: image
        } finally {
            UIGraphicsEndImageContext()
        }
    } else {
        image
    }

    val jpegData = UIImageJPEGRepresentation(resizedImage, CHAT_IMAGE_JPEG_QUALITY / 100.0)
        ?: return@withContext CompressedMedia(bytes, null)
    val jpegBytes = jpegData.toByteArray()
    pickSmallerOrOriginal(bytes, jpegBytes, "jpg")
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun compressVideoIos(
    sourceUri: String,
    originalBytes: ByteArray,
): CompressedMedia = withContext(Dispatchers.IO) {
    val inputUrl = NSURL.URLWithString(sourceUri)
        ?: return@withContext CompressedMedia(originalBytes, null)
    val asset = AVURLAsset(uRL = inputUrl, options = null)
    val session = AVAssetExportSession(
        asset = asset,
        presetName = AVAssetExportPreset1280x720,
    )

    val outPath = NSTemporaryDirectory() + NSUUID().UUIDString + ".mp4"
    val outUrl = NSURL.fileURLWithPath(outPath)
    session.outputURL = outUrl
    session.outputFileType = AVFileTypeMPEG4
    session.shouldOptimizeForNetworkUse = true

    val exported = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            session.cancelExport()
        }
        session.exportAsynchronouslyWithCompletionHandler {
            cont.resume(session.status == AVAssetExportSessionStatusCompleted)
        }
    }

    try {
        if (!exported) return@withContext CompressedMedia(originalBytes, null)
        val outData = NSData.dataWithContentsOfURL(outUrl)
            ?: return@withContext CompressedMedia(originalBytes, null)
        pickSmallerOrOriginal(originalBytes, outData.toByteArray(), "mp4")
    } finally {
        NSFileManager.defaultManager.removeItemAtURL(outUrl, null)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val result = ByteArray(len)
    val src = bytes ?: return ByteArray(0)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), src, len.toULong())
    }
    return result
}
