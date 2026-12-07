package com.ranjan.somiq.mediaeditor.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform.getKoin
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_DECODE_DIMENSION = 2048

actual suspend fun decodeImageBitmap(uri: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val bytes = readUriToBytes(uri) ?: return@withContext null
    decodeSampledBitmap(bytes)?.asImageBitmap()
}

actual suspend fun exportEditedImage(
    sourceUri: String,
    config: MediaEditConfig,
): String? = withContext(Dispatchers.IO) {
    if (!config.hasEdits) return@withContext sourceUri
    val bytes = readUriToBytes(sourceUri) ?: return@withContext null
    val sourceBitmap = decodeSampledBitmap(bytes) ?: return@withContext null

    var transformed: Bitmap? = null
    var cropped: Bitmap? = null
    var output: Bitmap? = null
    try {
        // 1. Rotate & flip
        val normalizedRotation = ((config.rotationDegrees % 360) + 360) % 360
        transformed = if (normalizedRotation != 0 || config.flipHorizontal || config.flipVertical) {
            val matrix = Matrix().apply {
                if (normalizedRotation != 0) postRotate(normalizedRotation.toFloat())
                val sx = if (config.flipHorizontal) -1f else 1f
                val sy = if (config.flipVertical) -1f else 1f
                if (sx != 1f || sy != 1f) postScale(sx, sy)
            }
            Bitmap.createBitmap(
                sourceBitmap,
                0,
                0,
                sourceBitmap.width,
                sourceBitmap.height,
                matrix,
                true
            )
        } else {
            sourceBitmap
        }

        // 2. Crop
        val rect = config.cropRect.clamped()
        val cropX = (rect.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
        val cropY = (rect.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
        val cropW = (rect.width * transformed.width).roundToInt().coerceIn(1, transformed.width - cropX)
        val cropH = (rect.height * transformed.height).roundToInt().coerceIn(1, transformed.height - cropY)

        cropped = Bitmap.createBitmap(transformed, cropX, cropY, cropW, cropH)

        // 3. Render color filter + strokes + text overlays
        output = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            val matrixValues = buildColorMatrixValues(config.filter, config.adjustments)
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
        }
        canvas.drawBitmap(cropped, 0f, 0f, imagePaint)

        val minDim = min(cropW, cropH).toFloat()

        // 4. Draw freehand strokes
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in config.strokes) {
            if (stroke.points.isEmpty()) continue
            strokePaint.color = stroke.colorArgb.toInt()
            strokePaint.strokeWidth = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f)
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                strokePaint.style = Paint.Style.FILL
                canvas.drawCircle(p.x * cropW, p.y * cropH, strokePaint.strokeWidth / 2f, strokePaint)
                strokePaint.style = Paint.Style.STROKE
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * cropW, first.y * cropH)
                for (i in 1 until stroke.points.size) {
                    val pt = stroke.points[i]
                    path.lineTo(pt.x * cropW, pt.y * cropH)
                }
                canvas.drawPath(path, strokePaint)
            }
        }

        // 5. Draw text overlays
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (overlay in config.textOverlays) {
            if (overlay.text.isBlank()) continue
            val textSize = (minDim * 0.055f * overlay.scale).coerceIn(18f, 160f)
            textPaint.textSize = textSize
            textPaint.color = overlay.colorArgb.toInt()

            val cx = overlay.x * cropW
            val cy = overlay.y * cropH
            val lines = overlay.text.split("\n")
            val lineHeight = textPaint.fontSpacing
            val totalHeight = lineHeight * lines.size
            val maxLineWidth = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f

            if (overlay.hasBackground) {
                val padX = textSize * 0.45f
                val padY = textSize * 0.25f
                val bgRect = RectF(
                    cx - maxLineWidth / 2f - padX,
                    cy - totalHeight / 2f - padY,
                    cx + maxLineWidth / 2f + padX,
                    cy + totalHeight / 2f + padY
                )
                bgPaint.color = overlay.backgroundArgb.toInt()
                val corner = textSize * 0.35f
                canvas.drawRoundRect(bgRect, corner, corner, bgPaint)
            }

            val fm = textPaint.fontMetrics
            val startY = cy - totalHeight / 2f - fm.ascent
            lines.forEachIndexed { index, line ->
                canvas.drawText(line, cx, startY + index * lineHeight, textPaint)
            }
        }

        val context = getKoin().get<Context>()
        val outFile = File(context.cacheDir, "somiq_edited_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, 92, stream)
        }
        Uri.fromFile(outFile).toString()
    } catch (_: Exception) {
        null
    } finally {
        if (output != null && !output.isRecycled) output.recycle()
        if (cropped != null && cropped !== transformed && !cropped.isRecycled) cropped.recycle()
        if (transformed != null && transformed !== sourceBitmap && !transformed.isRecycled) transformed.recycle()
        if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
    }
}

private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    var sampleSize = 1
    while (boundsOpts.outWidth / sampleSize > MAX_DECODE_DIMENSION ||
        boundsOpts.outHeight / sampleSize > MAX_DECODE_DIMENSION
    ) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}
