package com.ranjan.somiq.mediaeditor.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.mediaeditor.model.CropAspectRatio
import com.ranjan.somiq.mediaeditor.model.NormalizedRect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropDragMode {
    NONE,
    MOVE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
}

@Composable
fun CropStage(
    bitmap: ImageBitmap,
    cropRect: NormalizedRect,
    aspectRatio: CropAspectRatio,
    colorFilter: ColorFilter?,
    onCropChange: (NormalizedRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCrop by rememberUpdatedState(cropRect)
    val currentRatio by rememberUpdatedState(aspectRatio.ratio)
    val onCropChangeState by rememberUpdatedState(onCropChange)
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 28.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgRatio = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val stageRatio = stageW / stageH

        val dispW: Float
        val dispH: Float
        if (imgRatio > stageRatio) {
            dispW = stageW
            dispH = stageW / imgRatio
        } else {
            dispH = stageH
            dispW = stageH * imgRatio
        }
        val dispLeft = (stageW - dispW) / 2f
        val dispTop = (stageH - dispH) / 2f

        var dragMode by remember { mutableStateOf(CropDragMode.NONE) }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(dispLeft, dispTop, dispW, dispH) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val r = currentCrop
                            val l = dispLeft + r.left * dispW
                            val t = dispTop + r.top * dispH
                            val ri = dispLeft + r.right * dispW
                            val b = dispTop + r.bottom * dispH

                            dragMode = when {
                                hypot(start.x - l, start.y - t) <= hitRadiusPx -> CropDragMode.TOP_LEFT
                                hypot(start.x - ri, start.y - t) <= hitRadiusPx -> CropDragMode.TOP_RIGHT
                                hypot(start.x - l, start.y - b) <= hitRadiusPx -> CropDragMode.BOTTOM_LEFT
                                hypot(start.x - ri, start.y - b) <= hitRadiusPx -> CropDragMode.BOTTOM_RIGHT
                                start.x in l..ri && start.y in t..b -> CropDragMode.MOVE
                                else -> CropDragMode.NONE
                            }
                        },
                        onDragEnd = { dragMode = CropDragMode.NONE },
                        onDragCancel = { dragMode = CropDragMode.NONE },
                        onDrag = { change, dragAmount ->
                            if (dragMode == CropDragMode.NONE) return@detectDragGestures
                            change.consume()
                            val dx = dragAmount.x / dispW
                            val dy = dragAmount.y / dispH
                            val r = currentCrop
                            val minFrac = 0.15f

                            val next = when (dragMode) {
                                CropDragMode.MOVE -> {
                                    val w = r.width
                                    val h = r.height
                                    val nl = (r.left + dx).coerceIn(0f, 1f - w)
                                    val nt = (r.top + dy).coerceIn(0f, 1f - h)
                                    NormalizedRect(nl, nt, nl + w, nt + h)
                                }
                                CropDragMode.TOP_LEFT -> resizeCorner(
                                    anchorX = r.right,
                                    anchorY = r.bottom,
                                    movingX = (r.left + dx).coerceIn(0f, r.right - minFrac),
                                    movingY = (r.top + dy).coerceIn(0f, r.bottom - minFrac),
                                    isLeft = true,
                                    isTop = true,
                                    targetRatio = currentRatio,
                                    dispW = dispW,
                                    dispH = dispH,
                                    minFrac = minFrac,
                                )
                                CropDragMode.TOP_RIGHT -> resizeCorner(
                                    anchorX = r.left,
                                    anchorY = r.bottom,
                                    movingX = (r.right + dx).coerceIn(r.left + minFrac, 1f),
                                    movingY = (r.top + dy).coerceIn(0f, r.bottom - minFrac),
                                    isLeft = false,
                                    isTop = true,
                                    targetRatio = currentRatio,
                                    dispW = dispW,
                                    dispH = dispH,
                                    minFrac = minFrac,
                                )
                                CropDragMode.BOTTOM_LEFT -> resizeCorner(
                                    anchorX = r.right,
                                    anchorY = r.top,
                                    movingX = (r.left + dx).coerceIn(0f, r.right - minFrac),
                                    movingY = (r.bottom + dy).coerceIn(r.top + minFrac, 1f),
                                    isLeft = true,
                                    isTop = false,
                                    targetRatio = currentRatio,
                                    dispW = dispW,
                                    dispH = dispH,
                                    minFrac = minFrac,
                                )
                                CropDragMode.BOTTOM_RIGHT -> resizeCorner(
                                    anchorX = r.left,
                                    anchorY = r.top,
                                    movingX = (r.right + dx).coerceIn(r.left + minFrac, 1f),
                                    movingY = (r.bottom + dy).coerceIn(r.top + minFrac, 1f),
                                    isLeft = false,
                                    isTop = false,
                                    targetRatio = currentRatio,
                                    dispW = dispW,
                                    dispH = dispH,
                                    minFrac = minFrac,
                                )
                                CropDragMode.NONE -> r
                            }
                            onCropChangeState(next.clamped(minFrac))
                        }
                    )
                }
        ) {
            // 1. Draw image
            drawImage(
                image = bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bitmap.width, bitmap.height),
                dstOffset = IntOffset(dispLeft.roundToInt(), dispTop.roundToInt()),
                dstSize = IntSize(dispW.roundToInt(), dispH.roundToInt()),
                colorFilter = colorFilter,
            )

            // 2. Crop coordinates in canvas px
            val cLeft = dispLeft + cropRect.left * dispW
            val cTop = dispTop + cropRect.top * dispH
            val cRight = dispLeft + cropRect.right * dispW
            val cBottom = dispTop + cropRect.bottom * dispH
            val cW = cRight - cLeft
            val cH = cBottom - cTop

            // 3. Darkened scrim outside crop rect
            val scrim = Color.Black.copy(alpha = 0.58f)
            if (cTop > dispTop) {
                drawRect(scrim, Offset(dispLeft, dispTop), Size(dispW, cTop - dispTop))
            }
            if (cBottom < dispTop + dispH) {
                drawRect(scrim, Offset(dispLeft, cBottom), Size(dispW, dispTop + dispH - cBottom))
            }
            if (cLeft > dispLeft) {
                drawRect(scrim, Offset(dispLeft, cTop), Size(cLeft - dispLeft, cH))
            }
            if (cRight < dispLeft + dispW) {
                drawRect(scrim, Offset(cRight, cTop), Size(dispLeft + dispW - cRight, cH))
            }

            // 4. Rule-of-thirds grid
            val gridColor = Color.White.copy(alpha = 0.4f)
            for (i in 1..2) {
                val gx = cLeft + cW * (i / 3f)
                drawLine(gridColor, Offset(gx, cTop), Offset(gx, cBottom), strokeWidth = 1f)
                val gy = cTop + cH * (i / 3f)
                drawLine(gridColor, Offset(cLeft, gy), Offset(cRight, gy), strokeWidth = 1f)
            }

            // 5. Outer border
            drawRect(
                color = Color.White,
                topLeft = Offset(cLeft, cTop),
                size = Size(cW, cH),
                style = Stroke(width = 2.dp.toPx()),
            )

            // 6. Corner handles
            val handleLen = min(20.dp.toPx(), min(cW, cH) / 3f)
            val handleStroke = 3.5.dp.toPx()
            // Top-left
            drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft + handleLen, cTop), handleStroke)
            drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft, cTop + handleLen), handleStroke)
            // Top-right
            drawLine(Color.White, Offset(cRight - handleLen, cTop), Offset(cRight, cTop), handleStroke)
            drawLine(Color.White, Offset(cRight, cTop), Offset(cRight, cTop + handleLen), handleStroke)
            // Bottom-left
            drawLine(Color.White, Offset(cLeft, cBottom), Offset(cLeft + handleLen, cBottom), handleStroke)
            drawLine(Color.White, Offset(cLeft, cBottom - handleLen), Offset(cLeft, cBottom), handleStroke)
            // Bottom-right
            drawLine(Color.White, Offset(cRight - handleLen, cBottom), Offset(cRight, cBottom), handleStroke)
            drawLine(Color.White, Offset(cRight, cBottom - handleLen), Offset(cRight, cBottom), handleStroke)
        }
    }
}

private fun resizeCorner(
    anchorX: Float,
    anchorY: Float,
    movingX: Float,
    movingY: Float,
    isLeft: Boolean,
    isTop: Boolean,
    targetRatio: Float?,
    dispW: Float,
    dispH: Float,
    minFrac: Float,
): NormalizedRect {
    if (targetRatio == null) {
        return NormalizedRect(
            left = if (isLeft) movingX else anchorX,
            top = if (isTop) movingY else anchorY,
            right = if (isLeft) anchorX else movingX,
            bottom = if (isTop) anchorY else movingY,
        )
    }

    val rawW = abs(anchorX - movingX).coerceAtLeast(minFrac)
    val rawH = abs(anchorY - movingY).coerceAtLeast(minFrac)
    val maxW = if (isLeft) anchorX else (1f - anchorX)
    val maxH = if (isTop) anchorY else (1f - anchorY)

    // Convert normalized width -> height under targetRatio: (w * dispW) / (h * dispH) = targetRatio
    // => h = w * (dispW / (dispH * targetRatio))
    val factor = dispW / (dispH * targetRatio)
    var w = rawW
    var h = w * factor
    if (h < minFrac || rawH * (1f / factor) > w) {
        // Fit within both maxW and maxH
        w = min(rawW, maxW)
        h = w * factor
    }
    if (h > maxH) {
        h = maxH
        w = h / factor
    }
    if (w > maxW) {
        w = maxW
        h = w * factor
    }
    val finalLeft = if (isLeft) anchorX - w else anchorX
    val finalTop = if (isTop) anchorY - h else anchorY
    val finalRight = if (isLeft) anchorX else anchorX + w
    val finalBottom = if (isTop) anchorY else anchorY + h
    return NormalizedRect(finalLeft, finalTop, finalRight, finalBottom)
}
