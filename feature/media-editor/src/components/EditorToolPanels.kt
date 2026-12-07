package com.ranjan.somiq.mediaeditor.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.mediaeditor.model.ColorAdjustments
import com.ranjan.somiq.mediaeditor.model.CropAspectRatio
import com.ranjan.somiq.mediaeditor.model.MediaFilter
import com.ranjan.somiq.mediaeditor.model.TextOverlay
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import com.ranjan.somiq.mediaeditor.state.EDITOR_COLOR_PALETTE
import kotlin.math.roundToInt

@Composable
fun CropToolPanel(
    selectedAspectRatio: CropAspectRatio,
    onSelectAspectRatio: (CropAspectRatio) -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(CropAspectRatio.entries) { ratio ->
                val selected = ratio == selectedAspectRatio
                FilterChip(
                    selected = selected,
                    onClick = { onSelectAspectRatio(ratio) },
                    label = { Text(ratio.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = Color.White.copy(alpha = 0.1f),
                        labelColor = Color.White,
                    ),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TransformActionButton(
                icon = Icons.AutoMirrored.Filled.RotateLeft,
                label = "-90°",
                onClick = onRotateLeft,
            )
            TransformActionButton(
                icon = Icons.AutoMirrored.Filled.RotateRight,
                label = "+90°",
                onClick = onRotateRight,
            )
            TransformActionButton(
                icon = Icons.Default.Flip,
                label = "Flip H",
                onClick = onFlipHorizontal,
            )
            TransformActionButton(
                icon = Icons.Default.Flip,
                label = "Flip V",
                onClick = onFlipVertical,
            )
        }
    }
}

@Composable
private fun TransformActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
        )
    }
}

@Composable
fun FiltersToolPanel(
    previewBitmap: ImageBitmap?,
    selectedFilter: MediaFilter,
    onSelectFilter: (MediaFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(MediaFilter.entries) { filter ->
            val selected = filter == selectedFilter
            val matrix = remember(filter) {
                buildColorMatrixValues(filter, ColorAdjustments())
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectFilter(filter) }
                    .padding(vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .background(Color.DarkGray),
                ) {
                    if (previewBitmap != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = previewBitmap,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(previewBitmap.width, previewBitmap.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                colorFilter = ColorFilter.colorMatrix(ColorMatrix(matrix)),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = filter.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun AdjustToolPanel(
    adjustments: ColorAdjustments,
    onAdjustmentsChange: (ColorAdjustments) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AdjustmentSliderRow(
            label = "Brightness",
            value = adjustments.brightness,
            valueRange = -0.4f..0.4f,
            displayText = "${(adjustments.brightness * 100).roundToInt()}",
            onValueChange = { onAdjustmentsChange(adjustments.copy(brightness = it)) },
        )
        AdjustmentSliderRow(
            label = "Contrast",
            value = adjustments.contrast,
            valueRange = 0.6f..1.6f,
            displayText = "${((adjustments.contrast - 1f) * 100).roundToInt()}",
            onValueChange = { onAdjustmentsChange(adjustments.copy(contrast = it)) },
        )
        AdjustmentSliderRow(
            label = "Saturation",
            value = adjustments.saturation,
            valueRange = 0f..2f,
            displayText = "${((adjustments.saturation - 1f) * 100).roundToInt()}",
            onValueChange = { onAdjustmentsChange(adjustments.copy(saturation = it)) },
        )
        if (!adjustments.isDefault) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { onAdjustmentsChange(ColorAdjustments()) }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset adjustments",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Adjustments")
                }
            }
        }
    }
}

@Composable
private fun AdjustmentSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayText: String,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.width(78.dp),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        )
        Text(
            text = displayText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.width(34.dp),
        )
    }
}

@Composable
fun DrawToolPanel(
    selectedColor: Long,
    selectedWidth: Float,
    canUndo: Boolean,
    onSelectColor: (Long) -> Unit,
    onSelectWidth: (Float) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brushSizes = listOf(
        0.008f to "Thin",
        0.014f to "Med",
        0.026f to "Bold",
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ColorPaletteRow(
            selectedColor = selectedColor,
            onSelectColor = onSelectColor,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                brushSizes.forEach { (width, label) ->
                    FilterChip(
                        selected = selectedWidth == width,
                        onClick = { onSelectWidth(width) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = Color.White.copy(alpha = 0.1f),
                            labelColor = Color.White,
                        ),
                    )
                }
            }
            Row {
                IconButton(onClick = onUndo, enabled = canUndo) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo stroke",
                        tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                    )
                }
                IconButton(onClick = onClear, enabled = canUndo) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear strokes",
                        tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                    )
                }
            }
        }
    }
}

@Composable
fun TextToolPanel(
    selectedOverlay: TextOverlay?,
    overlayCount: Int,
    onAddTextClick: () -> Unit,
    onEditSelectedClick: (TextOverlay) -> Unit,
    onDeleteSelectedClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (overlayCount == 0) {
                "Add text and drag it anywhere on the photo"
            } else {
                "Drag text to move • Tap twice to edit"
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.75f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onAddTextClick) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Text")
            }
            if (selectedOverlay != null) {
                TextButton(onClick = { onEditSelectedClick(selectedOverlay) }) {
                    Text("Edit Selected", color = Color.White)
                }
                TextButton(onClick = { onDeleteSelectedClick(selectedOverlay.id) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun ColorPaletteRow(
    selectedColor: Long,
    onSelectColor: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(EDITOR_COLOR_PALETTE) { colorArgb ->
            val selected = colorArgb == selectedColor
            Box(
                modifier = Modifier
                    .size(if (selected) 34.dp else 30.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                        shape = CircleShape,
                    )
                    .clickable { onSelectColor(colorArgb) },
            )
        }
    }
}

@Composable
fun TextOverlayEditorDialog(
    initialOverlay: TextOverlay?,
    onDismiss: () -> Unit,
    onConfirm: (TextOverlay) -> Unit,
) {
    var text by remember(initialOverlay) { mutableStateOf(initialOverlay?.text.orEmpty()) }
    var colorArgb by remember(initialOverlay) { mutableStateOf(initialOverlay?.colorArgb ?: 0xFFFFFFFF) }
    var hasBackground by remember(initialOverlay) { mutableStateOf(initialOverlay?.hasBackground ?: true) }
    var scale by remember(initialOverlay) { mutableStateOf(initialOverlay?.scale ?: 1f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialOverlay == null) "Add Text" else "Edit Text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Type something...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Color", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EDITOR_COLOR_PALETTE) { paletteColor ->
                        val selected = paletteColor == colorArgb
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(paletteColor))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .clickable { colorArgb = paletteColor },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Background pill", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = hasBackground,
                        onCheckedChange = { hasBackground = it },
                    )
                }

                Column {
                    Text("Size", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = scale,
                        onValueChange = { scale = it },
                        valueRange = 0.6f..1.8f,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = (initialOverlay ?: TextOverlay(id = "", text = "")).copy(
                        text = text.trim(),
                        colorArgb = colorArgb,
                        hasBackground = hasBackground,
                        scale = scale,
                    )
                    onConfirm(result)
                },
                enabled = text.isNotBlank(),
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
