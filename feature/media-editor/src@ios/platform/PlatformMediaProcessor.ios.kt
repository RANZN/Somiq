package com.ranjan.somiq.mediaeditor.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToFile
import kotlin.math.min
import kotlin.math.roundToInt

actual suspend fun decodeImageBitmap(uri: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val bytes = readUriToBytes(uri) ?: return@withContext null
    runCatching {
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun exportEditedImage(
    sourceUri: String,
    config: MediaEditConfig,
): String? = withContext(Dispatchers.IO) {
    if (!config.hasEdits) return@withContext sourceUri
    val bytes = readUriToBytes(sourceUri) ?: return@withContext null
    val sourceImage = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return@withContext null

    val normalizedRotation = ((config.rotationDegrees % 360) + 360) % 360
    val swapDims = normalizedRotation == 90 || normalizedRotation == 270
    val transW = if (swapDims) sourceImage.height else sourceImage.width
    val transH = if (swapDims) sourceImage.width else sourceImage.height

    val transformedSurface = Surface.makeRasterN32Premul(transW, transH)
    val tCanvas = transformedSurface.canvas
    tCanvas.save()
    tCanvas.translate(transW / 2f, transH / 2f)
    if (normalizedRotation != 0) {
        tCanvas.rotate(normalizedRotation.toFloat())
    }
    tCanvas.scale(
        if (config.flipHorizontal) -1f else 1f,
        if (config.flipVertical) -1f else 1f
    )
    tCanvas.translate(-sourceImage.width / 2f, -sourceImage.height / 2f)
    tCanvas.drawImage(sourceImage, 0f, 0f)
    tCanvas.restore()
    val transformedImage = transformedSurface.makeImageSnapshot()

    // 2. Crop
    val rect = config.cropRect.clamped()
    val cropX = (rect.left * transW).roundToInt().coerceIn(0, transW - 1)
    val cropY = (rect.top * transH).roundToInt().coerceIn(0, transH - 1)
    val cropW = (rect.width * transW).roundToInt().coerceIn(1, transW - cropX)
    val cropH = (rect.height * transH).roundToInt().coerceIn(1, transH - cropY)

    val outputSurface = Surface.makeRasterN32Premul(cropW, cropH)
    val canvas = outputSurface.canvas

    // Skia ColorMatrix uses 0..1 normalized translation values in indices 4, 9, 14, 19
    val rawMatrix = buildColorMatrixValues(config.filter, config.adjustments)
    val skiaMatrix = rawMatrix.copyOf().apply {
        this[4] = this[4] / 255f
        this[9] = this[9] / 255f
        this[14] = this[14] / 255f
        this[19] = this[19] / 255f
    }
    val imagePaint = Paint().apply {
        colorFilter = ColorFilter.makeMatrix(ColorMatrix(skiaMatrix))
    }
    canvas.drawImageRect(
        image = transformedImage,
        src = Rect.makeXYWH(cropX.toFloat(), cropY.toFloat(), cropW.toFloat(), cropH.toFloat()),
        dst = Rect.makeWH(cropW.toFloat(), cropH.toFloat()),
        paint = imagePaint
    )

    val minDim = min(cropW, cropH).toFloat()

    // 3. Draw strokes
    val strokePaint = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeCap = PaintStrokeCap.ROUND
    }
    for (stroke in config.strokes) {
        if (stroke.points.isEmpty()) continue
        strokePaint.color = stroke.colorArgb.toInt()
        strokePaint.strokeWidth = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f)
        if (stroke.points.size == 1) {
            val pt = stroke.points.first()
            strokePaint.mode = PaintMode.FILL
            canvas.drawCircle(pt.x * cropW, pt.y * cropH, strokePaint.strokeWidth / 2f, strokePaint)
            strokePaint.mode = PaintMode.STROKE
        } else {
            for (i in 1 until stroke.points.size) {
                val prev = stroke.points[i - 1]
                val pt = stroke.points[i]
                canvas.drawLine(
                    prev.x * cropW,
                    prev.y * cropH,
                    pt.x * cropW,
                    pt.y * cropH,
                    strokePaint
                )
            }
        }
    }

    // 4. Draw text overlays
    val textPaint = Paint().apply { isAntiAlias = true }
    val bgPaint = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.FILL
    }
    for (overlay in config.textOverlays) {
        if (overlay.text.isBlank()) continue
        val fontSize = (minDim * 0.055f * overlay.scale).coerceIn(16f, 160f)
        val font = Font(null, fontSize)
        val metrics = font.metrics
        val lineHeight = (metrics.descent - metrics.ascent) * 1.15f
        val lines = overlay.text.split("\n")
        val totalHeight = lineHeight * lines.size
        val maxLineWidth = lines.maxOfOrNull { font.measureTextWidth(it) } ?: 0f
        val cx = overlay.x * cropW
        val cy = overlay.y * cropH

        if (overlay.hasBackground) {
            val padX = fontSize * 0.45f
            val padY = fontSize * 0.25f
            val corner = fontSize * 0.35f
            bgPaint.color = overlay.backgroundArgb.toInt()
            canvas.drawRRect(
                RRect.makeXYWH(
                    cx - maxLineWidth / 2f - padX,
                    cy - totalHeight / 2f - padY,
                    maxLineWidth + padX * 2f,
                    totalHeight + padY * 2f,
                    corner
                ),
                bgPaint
            )
        }

        textPaint.color = overlay.colorArgb.toInt()
        val startY = cy - totalHeight / 2f - metrics.ascent
        lines.forEachIndexed { idx, line ->
            val w = font.measureTextWidth(line)
            canvas.drawString(line, cx - w / 2f, startY + idx * lineHeight, font, textPaint)
        }
    }

    val encodedBytes = outputSurface
        .makeImageSnapshot()
        .encodeToData(EncodedImageFormat.JPEG, 92)
        ?.bytes ?: return@withContext null

    val tempPath = NSTemporaryDirectory() + NSUUID().UUIDString + ".jpg"
    val nsData = encodedBytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = encodedBytes.size.toULong())
    }
    nsData.writeToFile(tempPath, atomically = true)
    "file://$tempPath"
}
