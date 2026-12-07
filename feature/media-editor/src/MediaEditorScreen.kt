package com.ranjan.somiq.mediaeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ranjan.somiq.mediaeditor.components.AdjustToolPanel
import com.ranjan.somiq.mediaeditor.components.CropStage
import com.ranjan.somiq.mediaeditor.components.CropToolPanel
import com.ranjan.somiq.mediaeditor.components.DrawToolPanel
import com.ranjan.somiq.mediaeditor.components.EditedPreviewStage
import com.ranjan.somiq.mediaeditor.components.FiltersToolPanel
import com.ranjan.somiq.mediaeditor.components.TextOverlayEditorDialog
import com.ranjan.somiq.mediaeditor.components.TextToolPanel
import com.ranjan.somiq.mediaeditor.model.CropAspectRatio
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.platform.decodeImageBitmap
import com.ranjan.somiq.mediaeditor.platform.exportEditedImage
import com.ranjan.somiq.mediaeditor.state.EditorTab
import com.ranjan.somiq.mediaeditor.state.MediaEditorReducer
import com.ranjan.somiq.mediaeditor.state.MediaEditorUiState
import com.ranjan.somiq.mediaeditor.state.transformBitmapForPreview
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import kotlinx.coroutines.launch

@Composable
fun MediaEditorDialog(
    sourceUri: String,
    initialConfig: MediaEditConfig = MediaEditConfig(),
    defaultAspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    onDismiss: () -> Unit,
    onSave: (editedUri: String, config: MediaEditConfig) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        MediaEditorScreen(
            sourceUri = sourceUri,
            initialConfig = initialConfig,
            defaultAspectRatio = defaultAspectRatio,
            onCancel = onDismiss,
            onSave = onSave,
        )
    }
}

@Composable
fun MediaEditorScreen(
    sourceUri: String,
    initialConfig: MediaEditConfig = MediaEditConfig(),
    defaultAspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    onCancel: () -> Unit,
    onSave: (editedUri: String, config: MediaEditConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var uiState by remember(sourceUri) {
        mutableStateOf(
            MediaEditorUiState(
                sourceUri = sourceUri,
                config = initialConfig,
            )
        )
    }
    var sourceBitmap by remember(sourceUri) { mutableStateOf<ImageBitmap?>(null) }
    var isDecoding by remember(sourceUri) { mutableStateOf(true) }
    var nextTextIdCounter by remember { mutableIntStateOf(1) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(sourceUri) {
        isDecoding = true
        val decoded = decodeImageBitmap(sourceUri)
        sourceBitmap = decoded
        if (decoded != null && !initialConfig.hasEdits && defaultAspectRatio != CropAspectRatio.ORIGINAL) {
            uiState = uiState.copy(
                config = MediaEditorReducer.selectAspectRatio(
                    config = uiState.config,
                    aspectRatio = defaultAspectRatio,
                    imageWidth = decoded.width,
                    imageHeight = decoded.height,
                )
            )
        }
        isDecoding = false
    }

    val transformedBitmap = remember(
        sourceBitmap,
        uiState.config.rotationDegrees,
        uiState.config.flipHorizontal,
        uiState.config.flipVertical,
    ) {
        sourceBitmap?.let { bmp ->
            transformBitmapForPreview(
                source = bmp,
                rotationDegrees = uiState.config.rotationDegrees,
                flipHorizontal = uiState.config.flipHorizontal,
                flipVertical = uiState.config.flipVertical,
            )
        }
    }

    val colorMatrixValues = remember(uiState.config.filter, uiState.config.adjustments) {
        buildColorMatrixValues(uiState.config.filter, uiState.config.adjustments)
    }
    val activeColorFilter = remember(colorMatrixValues) {
        ColorFilter.colorMatrix(ColorMatrix(colorMatrixValues))
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0E0E10),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = {
                        if (uiState.config.hasEdits) {
                            uiState = uiState.copy(showDiscardDialog = true)
                        } else {
                            onCancel()
                        }
                    },
                    enabled = !uiState.isExporting,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close editor",
                        tint = Color.White,
                    )
                }

                Text(
                    text = "Edit Photo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.config.hasEdits) {
                        TextButton(
                            onClick = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.resetAll(),
                                    selectedTextId = null,
                                )
                            },
                            enabled = !uiState.isExporting,
                        ) {
                            Text("Reset", color = Color.White.copy(alpha = 0.8f))
                        }
                    }

                    TextButton(
                        onClick = {
                            if (uiState.isExporting) return@TextButton
                            if (!uiState.config.hasEdits) {
                                onSave(sourceUri, uiState.config)
                                return@TextButton
                            }
                            uiState = uiState.copy(isExporting = true, errorMessage = null)
                            coroutineScope.launch {
                                val exportedUri = exportEditedImage(sourceUri, uiState.config)
                                if (exportedUri != null) {
                                    uiState = uiState.copy(isExporting = false)
                                    onSave(exportedUri, uiState.config)
                                } else {
                                    uiState = uiState.copy(
                                        isExporting = false,
                                        errorMessage = "Could not export edited photo",
                                    )
                                }
                            }
                        },
                        enabled = !isDecoding && transformedBitmap != null && !uiState.isExporting,
                    ) {
                        if (uiState.isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = "Done",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Main Preview Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isDecoding -> {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    transformedBitmap == null -> {
                        Text(
                            text = "Unable to load image for editing",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    uiState.activeTab == EditorTab.CROP -> {
                        CropStage(
                            bitmap = transformedBitmap,
                            cropRect = uiState.config.cropRect,
                            aspectRatio = uiState.config.aspectRatio,
                            colorFilter = activeColorFilter,
                            onCropChange = { nextRect ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.updateCropRect(uiState.config, nextRect)
                                )
                            },
                        )
                    }
                    else -> {
                        EditedPreviewStage(
                            transformedBitmap = transformedBitmap,
                            config = uiState.config,
                            activeTab = uiState.activeTab,
                            colorFilter = activeColorFilter,
                            brushColor = uiState.selectedBrushColor,
                            brushWidth = uiState.selectedBrushWidth,
                            selectedTextId = uiState.selectedTextId,
                            onStrokeComplete = { stroke ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.addStroke(uiState.config, stroke)
                                )
                            },
                            onSelectText = { id ->
                                uiState = uiState.copy(selectedTextId = id)
                            },
                            onEditText = { overlay ->
                                uiState = uiState.copy(
                                    textDialogOverlay = overlay,
                                    showTextDialog = true,
                                )
                            },
                            onMoveText = { id, nx, ny ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.moveTextOverlay(uiState.config, id, nx, ny)
                                )
                            },
                            onDeleteText = { id ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.removeTextOverlay(uiState.config, id),
                                    selectedTextId = null,
                                )
                            },
                        )
                    }
                }

                uiState.errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(8.dp),
                    )
                }
            }

            // Active Tool Controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17171A))
                    .padding(vertical = 12.dp),
            ) {
                when (uiState.activeTab) {
                    EditorTab.CROP -> {
                        val bmp = transformedBitmap
                        CropToolPanel(
                            selectedAspectRatio = uiState.config.aspectRatio,
                            onSelectAspectRatio = { ratio ->
                                if (bmp != null) {
                                    uiState = uiState.copy(
                                        config = MediaEditorReducer.selectAspectRatio(
                                            config = uiState.config,
                                            aspectRatio = ratio,
                                            imageWidth = bmp.width,
                                            imageHeight = bmp.height,
                                        )
                                    )
                                }
                            },
                            onRotateLeft = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.rotateBy(uiState.config, -90)
                                )
                            },
                            onRotateRight = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.rotateBy(uiState.config, 90)
                                )
                            },
                            onFlipHorizontal = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.toggleFlipHorizontal(uiState.config)
                                )
                            },
                            onFlipVertical = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.toggleFlipVertical(uiState.config)
                                )
                            },
                        )
                    }
                    EditorTab.FILTERS -> {
                        FiltersToolPanel(
                            previewBitmap = transformedBitmap,
                            selectedFilter = uiState.config.filter,
                            onSelectFilter = { filter ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.selectFilter(uiState.config, filter)
                                )
                            },
                        )
                    }
                    EditorTab.ADJUST -> {
                        AdjustToolPanel(
                            adjustments = uiState.config.adjustments,
                            onAdjustmentsChange = { adj ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.updateAdjustments(uiState.config, adj)
                                )
                            },
                        )
                    }
                    EditorTab.DRAW -> {
                        DrawToolPanel(
                            selectedColor = uiState.selectedBrushColor,
                            selectedWidth = uiState.selectedBrushWidth,
                            canUndo = uiState.config.strokes.isNotEmpty(),
                            onSelectColor = { color ->
                                uiState = uiState.copy(selectedBrushColor = color)
                            },
                            onSelectWidth = { width ->
                                uiState = uiState.copy(selectedBrushWidth = width)
                            },
                            onUndo = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.undoStroke(uiState.config)
                                )
                            },
                            onClear = {
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.clearStrokes(uiState.config)
                                )
                            },
                        )
                    }
                    EditorTab.TEXT -> {
                        val selectedOverlay = uiState.config.textOverlays
                            .firstOrNull { it.id == uiState.selectedTextId }
                        TextToolPanel(
                            selectedOverlay = selectedOverlay,
                            overlayCount = uiState.config.textOverlays.size,
                            onAddTextClick = {
                                uiState = uiState.copy(
                                    textDialogOverlay = null,
                                    showTextDialog = true,
                                )
                            },
                            onEditSelectedClick = { overlay ->
                                uiState = uiState.copy(
                                    textDialogOverlay = overlay,
                                    showTextDialog = true,
                                )
                            },
                            onDeleteSelectedClick = { id ->
                                uiState = uiState.copy(
                                    config = MediaEditorReducer.removeTextOverlay(uiState.config, id),
                                    selectedTextId = null,
                                )
                            },
                        )
                    }
                }
            }

            // Bottom Mode Selector Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E0E10))
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                EditorTab.entries.forEach { tab ->
                    val selected = tab == uiState.activeTab
                    val icon = tabIcon(tab)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                uiState = uiState.copy(activeTab = tab, selectedTextId = null)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
    }

    if (uiState.showTextDialog) {
        TextOverlayEditorDialog(
            initialOverlay = uiState.textDialogOverlay,
            onDismiss = {
                uiState = uiState.copy(showTextDialog = false, textDialogOverlay = null)
            },
            onConfirm = { overlay ->
                val resolved = if (overlay.id.isBlank()) {
                    val id = "text_${nextTextIdCounter++}"
                    overlay.copy(id = id)
                } else {
                    overlay
                }
                uiState = uiState.copy(
                    config = MediaEditorReducer.upsertTextOverlay(uiState.config, resolved),
                    selectedTextId = resolved.id,
                    showTextDialog = false,
                    textDialogOverlay = null,
                )
            },
        )
    }

    if (uiState.showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { uiState = uiState.copy(showDiscardDialog = false) },
            title = { Text("Discard edits?") },
            text = { Text("You have unsaved photo edits. Going back will discard them.") },
            confirmButton = {
                TextButton(onClick = {
                    uiState = uiState.copy(showDiscardDialog = false)
                    onCancel()
                }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { uiState = uiState.copy(showDiscardDialog = false) }) {
                    Text("Keep Editing")
                }
            },
        )
    }
}

private fun tabIcon(tab: EditorTab): ImageVector = when (tab) {
    EditorTab.CROP -> Icons.Default.Crop
    EditorTab.FILTERS -> Icons.Default.FilterVintage
    EditorTab.ADJUST -> Icons.Default.Tune
    EditorTab.DRAW -> Icons.Default.Brush
    EditorTab.TEXT -> Icons.Default.TextFields
}
