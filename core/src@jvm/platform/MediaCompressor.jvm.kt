package com.ranjan.somiq.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream

actual suspend fun compressMediaForUpload(
    sourceUri: String,
    bytes: ByteArray,
    isVideo: Boolean,
): CompressedMedia = withContext(Dispatchers.IO) {
    if (isVideo || bytes.isEmpty()) {
        return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)
    }

    val source = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()
        ?: return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)

    ensureActive()
    val (targetW, targetH) = computeScaledDimensions(source.width, source.height)
    val rgbImage = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB)
    val g: Graphics2D = rgbImage.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.color = java.awt.Color.WHITE
        g.fillRect(0, 0, targetW, targetH)
        g.drawImage(source, 0, 0, targetW, targetH, null)
    } finally {
        g.dispose()
    }

    ensureActive()
    val out = ByteArrayOutputStream()
    val writer = ImageIO.getImageWritersByFormatName("jpeg").asSequence().firstOrNull()
        ?: return@withContext CompressedMedia(bytes = bytes, extensionOverride = null)
    try {
        val param = writer.defaultWriteParam.apply {
            if (canWriteCompressed()) {
                compressionMode = ImageWriteParam.MODE_EXPLICIT
                compressionQuality = CHAT_IMAGE_JPEG_QUALITY / 100f
            }
        }
        MemoryCacheImageOutputStream(out).use { imgOut ->
            writer.output = imgOut
            writer.write(null, IIOImage(rgbImage, null, null), param)
        }
    } finally {
        writer.dispose()
    }

    pickSmallerOrOriginal(bytes, out.toByteArray(), "jpg")
}
