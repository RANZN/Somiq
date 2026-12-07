package com.ranjan.somiq.mediaeditor.model

import androidx.compose.runtime.Stable
import kotlin.math.abs

enum class CropAspectRatio(val label: String, val ratio: Float?) {
    ORIGINAL("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
    THREE_FOUR("3:4", 3f / 4f),
    LANDSCAPE("16:9", 16f / 9f),
    STORY("9:16", 9f / 16f),
}

@Stable
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    val isFull: Boolean
        get() = abs(left) < 0.001f &&
            abs(top) < 0.001f &&
            abs(right - 1f) < 0.001f &&
            abs(bottom - 1f) < 0.001f

    fun clamped(minSize: Float = 0.15f): NormalizedRect {
        val safeMin = minSize.coerceIn(0.05f, 0.9f)
        val l = left.coerceIn(0f, 1f - safeMin)
        val t = top.coerceIn(0f, 1f - safeMin)
        val r = right.coerceIn((l + safeMin).coerceAtMost(1f), 1f)
        val b = bottom.coerceIn((t + safeMin).coerceAtMost(1f), 1f)
        return NormalizedRect(l, t, r, b)
    }

    companion object {
        fun centeredForAspectRatio(
            imageWidth: Int,
            imageHeight: Int,
            targetRatio: Float?,
        ): NormalizedRect {
            if (targetRatio == null || imageWidth <= 0 || imageHeight <= 0) {
                return NormalizedRect()
            }
            val currentRatio = imageWidth.toFloat() / imageHeight.toFloat()
            return if (currentRatio > targetRatio) {
                // Image is wider than target; crop horizontally
                val normalizedW = (targetRatio / currentRatio).coerceIn(0.15f, 1f)
                val pad = (1f - normalizedW) / 2f
                NormalizedRect(left = pad, top = 0f, right = 1f - pad, bottom = 1f)
            } else {
                // Image is taller than target; crop vertically
                val normalizedH = (currentRatio / targetRatio).coerceIn(0.15f, 1f)
                val pad = (1f - normalizedH) / 2f
                NormalizedRect(left = 0f, top = pad, right = 1f, bottom = 1f - pad)
            }
        }
    }
}

enum class MediaFilter(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("B&W"),
    VINTAGE("Vintage"),
    FADE("Fade"),
    DRAMATIC("Contrast"),
}

@Stable
data class ColorAdjustments(
    val brightness: Float = 0f,   // -0.4f .. +0.4f
    val contrast: Float = 1f,     // 0.6f .. 1.6f
    val saturation: Float = 1f,   // 0f .. 2f
) {
    val isDefault: Boolean
        get() = abs(brightness) < 0.001f &&
            abs(contrast - 1f) < 0.001f &&
            abs(saturation - 1f) < 0.001f
}

@Stable
data class DrawPoint(
    val x: Float,
    val y: Float,
)

@Stable
data class DrawStroke(
    val points: List<DrawPoint>,
    val colorArgb: Long,
    val strokeWidthFraction: Float = 0.012f,
)

@Stable
data class TextOverlay(
    val id: String,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val colorArgb: Long = 0xFFFFFFFF,
    val hasBackground: Boolean = true,
    val backgroundArgb: Long = 0xB3000000,
    val scale: Float = 1f,
)

@Stable
data class MediaEditConfig(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val aspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    val cropRect: NormalizedRect = NormalizedRect(),
    val filter: MediaFilter = MediaFilter.NONE,
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val strokes: List<DrawStroke> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
) {
    val hasEdits: Boolean
        get() = (rotationDegrees % 360) != 0 ||
            flipHorizontal ||
            flipVertical ||
            !cropRect.isFull ||
            filter != MediaFilter.NONE ||
            !adjustments.isDefault ||
            strokes.isNotEmpty() ||
            textOverlays.isNotEmpty()
}
