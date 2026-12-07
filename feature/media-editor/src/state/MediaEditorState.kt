package com.ranjan.somiq.mediaeditor.state

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.ranjan.somiq.mediaeditor.model.ColorAdjustments
import com.ranjan.somiq.mediaeditor.model.CropAspectRatio
import com.ranjan.somiq.mediaeditor.model.DrawStroke
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.MediaFilter
import com.ranjan.somiq.mediaeditor.model.NormalizedRect
import com.ranjan.somiq.mediaeditor.model.TextOverlay

enum class EditorTab(val label: String) {
    CROP("Crop"),
    FILTERS("Filters"),
    ADJUST("Adjust"),
    DRAW("Draw"),
    TEXT("Text"),
}

val EDITOR_COLOR_PALETTE: List<Long> = listOf(
    0xFFFFFFFF,
    0xFF000000,
    0xFFFF3B30,
    0xFFFF9500,
    0xFFFFCC00,
    0xFF34C759,
    0xFF007AFF,
    0xFFAF52DE,
    0xFFFF2D55,
)

@Stable
data class MediaEditorUiState(
    val sourceUri: String,
    val config: MediaEditConfig = MediaEditConfig(),
    val activeTab: EditorTab = EditorTab.CROP,
    val selectedBrushColor: Long = 0xFFFFFFFF,
    val selectedBrushWidth: Float = 0.014f,
    val selectedTextId: String? = null,
    val textDialogOverlay: TextOverlay? = null,
    val showTextDialog: Boolean = false,
    val showDiscardDialog: Boolean = false,
    val isExporting: Boolean = false,
    val errorMessage: String? = null,
)

object MediaEditorReducer {
    fun rotateBy(config: MediaEditConfig, deltaDegrees: Int): MediaEditConfig {
        val next = ((config.rotationDegrees + deltaDegrees) % 360 + 360) % 360
        return config.copy(
            rotationDegrees = next,
            cropRect = NormalizedRect(),
            aspectRatio = CropAspectRatio.ORIGINAL,
        )
    }

    fun toggleFlipHorizontal(config: MediaEditConfig): MediaEditConfig =
        config.copy(flipHorizontal = !config.flipHorizontal)

    fun toggleFlipVertical(config: MediaEditConfig): MediaEditConfig =
        config.copy(flipVertical = !config.flipVertical)

    fun selectAspectRatio(
        config: MediaEditConfig,
        aspectRatio: CropAspectRatio,
        imageWidth: Int,
        imageHeight: Int,
    ): MediaEditConfig {
        val nextRect = NormalizedRect.centeredForAspectRatio(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            targetRatio = aspectRatio.ratio,
        )
        return config.copy(aspectRatio = aspectRatio, cropRect = nextRect)
    }

    fun updateCropRect(config: MediaEditConfig, rect: NormalizedRect): MediaEditConfig =
        config.copy(cropRect = rect.clamped())

    fun selectFilter(config: MediaEditConfig, filter: MediaFilter): MediaEditConfig =
        config.copy(filter = filter)

    fun updateAdjustments(config: MediaEditConfig, adjustments: ColorAdjustments): MediaEditConfig =
        config.copy(adjustments = adjustments)

    fun addStroke(config: MediaEditConfig, stroke: DrawStroke): MediaEditConfig =
        if (stroke.points.isEmpty()) config else config.copy(strokes = config.strokes + stroke)

    fun undoStroke(config: MediaEditConfig): MediaEditConfig =
        if (config.strokes.isEmpty()) config else config.copy(strokes = config.strokes.dropLast(1))

    fun clearStrokes(config: MediaEditConfig): MediaEditConfig =
        config.copy(strokes = emptyList())

    fun upsertTextOverlay(config: MediaEditConfig, overlay: TextOverlay): MediaEditConfig {
        val trimmed = overlay.text.trim()
        if (trimmed.isEmpty()) return config
        val sanitized = overlay.copy(text = trimmed)
        val existingIndex = config.textOverlays.indexOfFirst { it.id == sanitized.id }
        val updated = if (existingIndex >= 0) {
            config.textOverlays.toMutableList().apply { set(existingIndex, sanitized) }
        } else {
            config.textOverlays + sanitized
        }
        return config.copy(textOverlays = updated)
    }

    fun moveTextOverlay(config: MediaEditConfig, id: String, x: Float, y: Float): MediaEditConfig {
        val updated = config.textOverlays.map { overlay ->
            if (overlay.id == id) {
                overlay.copy(
                    x = x.coerceIn(0.05f, 0.95f),
                    y = y.coerceIn(0.05f, 0.95f),
                )
            } else {
                overlay
            }
        }
        return config.copy(textOverlays = updated)
    }

    fun removeTextOverlay(config: MediaEditConfig, id: String): MediaEditConfig =
        config.copy(textOverlays = config.textOverlays.filterNot { it.id == id })

    fun resetAll(): MediaEditConfig = MediaEditConfig()
}

fun transformBitmapForPreview(
    source: ImageBitmap,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
): ImageBitmap {
    val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
    if (normalizedRotation == 0 && !flipHorizontal && !flipVertical) return source
    val swapDims = normalizedRotation == 90 || normalizedRotation == 270
    val outW = if (swapDims) source.height else source.width
    val outH = if (swapDims) source.width else source.height
    val out = ImageBitmap(outW, outH)
    val canvas = Canvas(out)
    canvas.save()
    canvas.translate(outW / 2f, outH / 2f)
    if (normalizedRotation != 0) {
        canvas.rotate(normalizedRotation.toFloat())
    }
    canvas.scale(
        if (flipHorizontal) -1f else 1f,
        if (flipVertical) -1f else 1f,
    )
    canvas.translate(-source.width / 2f, -source.height / 2f)
    canvas.drawImage(source, Offset.Zero, Paint())
    canvas.restore()
    return out
}
