package com.ranjan.somiq.mediaeditor.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.mediaeditor.model.DrawPoint
import com.ranjan.somiq.mediaeditor.model.DrawStroke
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.TextOverlay
import com.ranjan.somiq.mediaeditor.state.EditorTab
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun EditedPreviewStage(
    transformedBitmap: ImageBitmap,
    config: MediaEditConfig,
    activeTab: EditorTab,
    colorFilter: ColorFilter?,
    brushColor: Long,
    brushWidth: Float,
    selectedTextId: String?,
    onStrokeComplete: (DrawStroke) -> Unit,
    onSelectText: (String?) -> Unit,
    onEditText: (TextOverlay) -> Unit,
    onMoveText: (String, Float, Float) -> Unit,
    onDeleteText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rect = config.cropRect.clamped()
    val cropX = (rect.left * transformedBitmap.width).roundToInt().coerceIn(0, transformedBitmap.width - 1)
    val cropY = (rect.top * transformedBitmap.height).roundToInt().coerceIn(0, transformedBitmap.height - 1)
    val cropW = (rect.width * transformedBitmap.width).roundToInt().coerceIn(1, transformedBitmap.width - cropX)
    val cropH = (rect.height * transformedBitmap.height).roundToInt().coerceIn(1, transformedBitmap.height - cropY)

    val currentBrushColor by rememberUpdatedState(brushColor)
    val currentBrushWidth by rememberUpdatedState(brushWidth)
    val onStrokeCompleteState by rememberUpdatedState(onStrokeComplete)
    val onMoveTextState by rememberUpdatedState(onMoveText)

    val activeStrokePoints = remember { mutableStateListOf<DrawPoint>() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgRatio = cropW.toFloat() / cropH.toFloat().coerceAtLeast(1f)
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

        val density = LocalDensity.current
        val boxWidthDp = with(density) { dispW.toDp() }
        val boxHeightDp = with(density) { dispH.toDp() }
        val minDim = min(dispW, dispH)

        Box(
            modifier = Modifier
                .size(boxWidthDp, boxHeightDp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (activeTab == EditorTab.DRAW) {
                        Modifier.pointerInput(dispW, dispH) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    activeStrokePoints.clear()
                                    activeStrokePoints.add(
                                        DrawPoint(
                                            x = (offset.x / dispW).coerceIn(0f, 1f),
                                            y = (offset.y / dispH).coerceIn(0f, 1f),
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    activeStrokePoints.add(
                                        DrawPoint(
                                            x = (pos.x / dispW).coerceIn(0f, 1f),
                                            y = (pos.y / dispH).coerceIn(0f, 1f),
                                        )
                                    )
                                },
                                onDragEnd = {
                                    if (activeStrokePoints.isNotEmpty()) {
                                        onStrokeCompleteState(
                                            DrawStroke(
                                                points = activeStrokePoints.toList(),
                                                colorArgb = currentBrushColor,
                                                strokeWidthFraction = currentBrushWidth,
                                            )
                                        )
                                        activeStrokePoints.clear()
                                    }
                                },
                                onDragCancel = {
                                    activeStrokePoints.clear()
                                },
                            )
                        }
                    } else if (activeTab == EditorTab.TEXT) {
                        Modifier.clickable { onSelectText(null) }
                    } else {
                        Modifier
                    }
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = transformedBitmap,
                    srcOffset = IntOffset(cropX, cropY),
                    srcSize = IntSize(cropW, cropH),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    colorFilter = colorFilter,
                )

                val renderStrokes = if (activeStrokePoints.isNotEmpty()) {
                    config.strokes + DrawStroke(
                        points = activeStrokePoints.toList(),
                        colorArgb = currentBrushColor,
                        strokeWidthFraction = currentBrushWidth,
                    )
                } else {
                    config.strokes
                }

                for (stroke in renderStrokes) {
                    if (stroke.points.isEmpty()) continue
                    val strokePx = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f)
                    val color = Color(stroke.colorArgb)
                    if (stroke.points.size == 1) {
                        val pt = stroke.points.first()
                        drawCircle(
                            color = color,
                            radius = strokePx / 2f,
                            center = Offset(pt.x * size.width, pt.y * size.height),
                        )
                    } else {
                        val path = Path().apply {
                            val first = stroke.points.first()
                            moveTo(first.x * size.width, first.y * size.height)
                            for (i in 1 until stroke.points.size) {
                                val pt = stroke.points[i]
                                lineTo(pt.x * size.width, pt.y * size.height)
                            }
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(
                                width = strokePx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }
            }

            // Text Overlays
            config.textOverlays.forEach { overlay ->
                val isSelected = activeTab == EditorTab.TEXT && selectedTextId == overlay.id
                val fontSizePx = (minDim * 0.055f * overlay.scale).coerceIn(14f, 96f)
                val fontSizeSp = with(density) { fontSizePx.toSp() }
                val padX = with(density) { (fontSizePx * 0.45f).toDp() }
                val padY = with(density) { (fontSizePx * 0.25f).toDp() }
                val corner = with(density) { (fontSizePx * 0.35f).toDp() }
                val currentOverlay by rememberUpdatedState(overlay)

                Box(
                    modifier = Modifier
                        .layout { measurable, childConstraints ->
                            val placeable = measurable.measure(childConstraints)
                            layout(placeable.width, placeable.height) {
                                val cx = (currentOverlay.x * dispW).roundToInt()
                                val cy = (currentOverlay.y * dispH).roundToInt()
                                placeable.placeRelative(
                                    x = cx - placeable.width / 2,
                                    y = cy - placeable.height / 2,
                                )
                            }
                        }
                        .then(
                            if (activeTab == EditorTab.TEXT) {
                                Modifier
                                    .pointerInput(overlay.id, dispW, dispH) {
                                        detectDragGestures(
                                            onDragStart = { onSelectText(overlay.id) },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                onMoveTextState(
                                                    currentOverlay.id,
                                                    currentOverlay.x + dragAmount.x / dispW,
                                                    currentOverlay.y + dragAmount.y / dispH,
                                                )
                                            },
                                        )
                                    }
                                    .clickable {
                                        if (isSelected) {
                                            onEditText(currentOverlay)
                                        } else {
                                            onSelectText(overlay.id)
                                        }
                                    }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = Color.White,
                                        shape = RoundedCornerShape(corner),
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .then(
                                if (overlay.hasBackground) {
                                    Modifier.background(
                                        color = Color(overlay.backgroundArgb),
                                        shape = RoundedCornerShape(corner),
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = padX, vertical = padY),
                    ) {
                        Text(
                            text = overlay.text,
                            color = Color(overlay.colorArgb),
                            fontSize = fontSizeSp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Red)
                                .clickable { onDeleteText(overlay.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete text",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
