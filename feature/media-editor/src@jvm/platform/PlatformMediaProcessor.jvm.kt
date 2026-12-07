package com.ranjan.somiq.mediaeditor.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ranjan.somiq.core.platform.readUriToBytes
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.min
import kotlin.math.roundToInt

actual suspend fun decodeImageBitmap(uri: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val bytes = readUriToBytes(uri) ?: return@withContext null
    runCatching {
        ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
    }.getOrNull()
}

actual suspend fun exportEditedImage(
    sourceUri: String,
    config: MediaEditConfig,
): String? = withContext(Dispatchers.IO) {
    if (!config.hasEdits) return@withContext sourceUri
    val bytes = readUriToBytes(sourceUri) ?: return@withContext null
    val source = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: return@withContext null

    // 1. Rotate & flip
    val normalizedRotation = ((config.rotationDegrees % 360) + 360) % 360
    val swapDims = normalizedRotation == 90 || normalizedRotation == 270
    val transW = if (swapDims) source.height else source.width
    val transH = if (swapDims) source.width else source.height

    val transformed = BufferedImage(transW, transH, BufferedImage.TYPE_INT_ARGB)
    val tg = transformed.createGraphics()
    tg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    val at = AffineTransform()
    at.translate(transW / 2.0, transH / 2.0)
    if (normalizedRotation != 0) {
        at.rotate(Math.toRadians(normalizedRotation.toDouble()))
    }
    at.scale(
        if (config.flipHorizontal) -1.0 else 1.0,
        if (config.flipVertical) -1.0 else 1.0
    )
    at.translate(-source.width / 2.0, -source.height / 2.0)
    tg.drawImage(source, at, null)
    tg.dispose()

    // 2. Crop
    val rect = config.cropRect.clamped()
    val cropX = (rect.left * transW).roundToInt().coerceIn(0, transW - 1)
    val cropY = (rect.top * transH).roundToInt().coerceIn(0, transH - 1)
    val cropW = (rect.width * transW).roundToInt().coerceIn(1, transW - cropX)
    val cropH = (rect.height * transH).roundToInt().coerceIn(1, transH - cropY)

    val cropped = transformed.getSubimage(cropX, cropY, cropW, cropH)
    val output = BufferedImage(cropW, cropH, BufferedImage.TYPE_INT_RGB)
    val g = output.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.drawImage(cropped, 0, 0, null)

    // 3. Apply color matrix
    val m = buildColorMatrixValues(config.filter, config.adjustments)
    if (!isIdentityColorMatrix(m)) {
        for (y in 0 until cropH) {
            for (x in 0 until cropW) {
                val rgb = output.getRGB(x, y)
                val r = ((rgb shr 16) and 0xFF).toFloat()
                val gChan = ((rgb shr 8) and 0xFF).toFloat()
                val b = (rgb and 0xFF).toFloat()
                val nr = (m[0] * r + m[1] * gChan + m[2] * b + m[4]).roundToInt().coerceIn(0, 255)
                val ng = (m[5] * r + m[6] * gChan + m[7] * b + m[9]).roundToInt().coerceIn(0, 255)
                val nb = (m[10] * r + m[11] * gChan + m[12] * b + m[14]).roundToInt().coerceIn(0, 255)
                output.setRGB(x, y, (nr shl 16) or (ng shl 8) or nb)
            }
        }
    }

    val minDim = min(cropW, cropH).toFloat()

    // 4. Draw strokes
    for (stroke in config.strokes) {
        if (stroke.points.isEmpty()) continue
        val strokeW = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f)
        g.color = argbToAwtColor(stroke.colorArgb)
        g.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        if (stroke.points.size == 1) {
            val pt = stroke.points.first()
            val d = strokeW.toInt()
            g.fillOval((pt.x * cropW - d / 2f).roundToInt(), (pt.y * cropH - d / 2f).roundToInt(), d, d)
        } else {
            val path = Path2D.Float()
            val first = stroke.points.first()
            path.moveTo((first.x * cropW).toDouble(), (first.y * cropH).toDouble())
            for (i in 1 until stroke.points.size) {
                val pt = stroke.points[i]
                path.lineTo((pt.x * cropW).toDouble(), (pt.y * cropH).toDouble())
            }
            g.draw(path)
        }
    }

    // 5. Draw text overlays
    drawJvmTextOverlays(g, config, cropW, cropH, minDim)
    g.dispose()

    runCatching {
        val tempFile = Files.createTempFile("somiq_edited_", ".jpg").toFile()
        ImageIO.write(output, "jpg", tempFile)
        tempFile.toURI().toString()
    }.getOrNull()
}

private fun drawJvmTextOverlays(
    g: Graphics2D,
    config: MediaEditConfig,
    cropW: Int,
    cropH: Int,
    minDim: Float,
) {
    for (overlay in config.textOverlays) {
        if (overlay.text.isBlank()) continue
        val fontSize = (minDim * 0.055f * overlay.scale).roundToInt().coerceIn(16, 160)
        g.font = Font(Font.SANS_SERIF, Font.BOLD, fontSize)
        val fm = g.fontMetrics
        val lines = overlay.text.split("\n")
        val lineHeight = fm.height
        val totalHeight = lineHeight * lines.size
        val maxWidth = lines.maxOfOrNull { fm.stringWidth(it) } ?: 0
        val cx = (overlay.x * cropW).roundToInt()
        val cy = (overlay.y * cropH).roundToInt()

        if (overlay.hasBackground) {
            val padX = (fontSize * 0.45f).roundToInt()
            val padY = (fontSize * 0.25f).roundToInt()
            val corner = (fontSize * 0.35f).roundToInt()
            g.color = argbToAwtColor(overlay.backgroundArgb)
            g.fillRoundRect(
                cx - maxWidth / 2 - padX,
                cy - totalHeight / 2 - padY,
                maxWidth + padX * 2,
                totalHeight + padY * 2,
                corner,
                corner
            )
        }

        g.color = argbToAwtColor(overlay.colorArgb)
        val startY = cy - totalHeight / 2 + fm.ascent
        lines.forEachIndexed { idx, line ->
            val w = fm.stringWidth(line)
            g.drawString(line, cx - w / 2, startY + idx * lineHeight)
        }
    }
}

private fun argbToAwtColor(argb: Long): Color {
    val a = ((argb shr 24) and 0xFF).toInt()
    val r = ((argb shr 16) and 0xFF).toInt()
    val g = ((argb shr 8) and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()
    return Color(r, g, b, a)
}

private fun isIdentityColorMatrix(m: FloatArray): Boolean {
    return m[0] == 1f && m[6] == 1f && m[12] == 1f &&
        m[1] == 0f && m[2] == 0f && m[4] == 0f &&
        m[5] == 0f && m[7] == 0f && m[9] == 0f &&
        m[10] == 0f && m[11] == 0f && m[14] == 0f
}
