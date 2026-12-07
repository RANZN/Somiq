package com.ranjan.somiq.createpost

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.contentcreation.components.CaptionEditorSection
import com.ranjan.somiq.contentcreation.components.DiscardDraftDialog
import com.ranjan.somiq.contentcreation.components.PostMetadataSection
import com.ranjan.somiq.core.presentation.component.AppAsyncImage
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.createpost.CreatePostContract.Intent
import com.ranjan.somiq.mediaeditor.MediaEditorDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    state: CreatePostContract.UiState,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasImages = state.selectedMedia.isNotEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("New Post")
                        if (hasImages) {
                            Text(
                                text = "${state.selectedMedia.size}/${CreatePostContract.MAX_IMAGES}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onIntent(Intent.RequestBack) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onIntent(Intent.Post) },
                        enabled = !state.isLoading && hasImages,
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Text(
                                text = "Post",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasImages) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { paddingValues ->
        Column(
            modifier = modifier
                .padding(paddingValues)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!hasImages) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .clickable { onIntent(Intent.PickImage) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Tap to add photos from gallery",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Select up to ${CreatePostContract.MAX_IMAGES} photos • Crop, filter, draw & text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                val pagerState = rememberPagerState(
                    initialPage = state.focusedMediaIndex.coerceIn(0, state.selectedMedia.lastIndex),
                    pageCount = { state.selectedMedia.size },
                )

                LaunchedEffect(state.focusedMediaIndex, state.selectedMedia.size) {
                    if (state.selectedMedia.isNotEmpty()) {
                        val target = state.focusedMediaIndex.coerceIn(0, state.selectedMedia.lastIndex)
                        if (pagerState.currentPage != target) {
                            pagerState.animateScrollToPage(target)
                        }
                    }
                }
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }.collect { page ->
                        onIntent(Intent.SelectPreviewIndex(page))
                    }
                }

                // Large Interactive Carousel Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val item = state.selectedMedia[page]
                        Box(modifier = Modifier.fillMaxSize()) {
                            AppAsyncImage(
                                imageUrl = item.editedUri,
                                contentDescription = "Selected image ${page + 1}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { onIntent(Intent.OpenEditor(page)) },
                                contentScale = ContentScale.Crop,
                            )

                            // Top action bar over preview: Edit + Remove
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier.clickable { onIntent(Intent.OpenEditor(page)) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Edit",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { onIntent(Intent.RemoveImage(page)) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove image",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            if (item.isEdited) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = "Edited",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            if (state.selectedMedia.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = "${page + 1} / ${state.selectedMedia.size}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Thumbnail strip with reorder & add-more controls
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(
                        items = state.selectedMedia,
                        key = { _, item -> item.id },
                    ) { index, item ->
                        val isFocused = index == state.focusedMediaIndex
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (isFocused) 2.5.dp else 1.dp,
                                        color = if (isFocused) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { onIntent(Intent.SelectPreviewIndex(index)) },
                            ) {
                                AppAsyncImage(
                                    imageUrl = item.editedUri,
                                    contentDescription = "Thumbnail ${index + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )

                                Box(
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { onIntent(Intent.RemoveImage(index)) }
                                        .align(Alignment.TopEnd),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove image",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { onIntent(Intent.OpenEditor(index)) }
                                        .align(Alignment.BottomEnd),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit image",
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }

                            // Reorder arrows for focused thumbnail
                            if (state.selectedMedia.size > 1 && isFocused) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Move left",
                                        tint = if (index > 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                        },
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable(enabled = index > 0) {
                                                onIntent(Intent.MoveImage(index, index - 1))
                                            },
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Move right",
                                        tint = if (index < state.selectedMedia.lastIndex) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                        },
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable(enabled = index < state.selectedMedia.lastIndex) {
                                                onIntent(Intent.MoveImage(index, index + 1))
                                            },
                                    )
                                }
                            }
                        }
                    }

                    if (state.canAddMoreImages) {
                        item(key = "add_more_photo") {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = 1.dp,
                                        brush = SolidColor(MaterialTheme.colorScheme.outlineVariant),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                                    .clickable { onIntent(Intent.PickImage) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = "Add more",
                                        modifier = Modifier.size(24.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CaptionEditorSection(
                caption = state.caption,
                maxLength = CreatePostContract.MAX_CAPTION_LENGTH,
                isError = state.error != null,
                onCaptionChange = { onIntent(Intent.CaptionChange(it)) },
                onHashtagClick = { onIntent(Intent.AppendHashtag(it)) },
            )

            PostMetadataSection(
                location = state.location,
                tagInput = state.tagInput,
                tags = state.tags,
                commentsDisabled = state.commentsDisabled,
                onLocationChange = { onIntent(Intent.LocationChange(it)) },
                onTagInputChange = { onIntent(Intent.TagInputChange(it)) },
                onAddTag = { onIntent(Intent.AddTag) },
                onRemoveTag = { onIntent(Intent.RemoveTag(it)) },
                onCommentsDisabledChange = { onIntent(Intent.ToggleCommentsDisabled(it)) },
            )

            state.error?.let { error ->
                Text(
                    text = error.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    val editingIndex = state.editingMediaIndex
    if (editingIndex != null && editingIndex in state.selectedMedia.indices) {
        val editingItem = state.selectedMedia[editingIndex]
        MediaEditorDialog(
            sourceUri = editingItem.originalUri,
            initialConfig = editingItem.editConfig,
            onDismiss = { onIntent(Intent.DismissEditor) },
            onSave = { editedUri, config ->
                onIntent(Intent.SaveEditedMedia(editingIndex, editedUri, config))
            },
        )
    }

    if (state.showDiscardDialog) {
        DiscardDraftDialog(
            title = "Discard post?",
            message = "If you leave now, your selected photos, edits, and caption will be lost.",
            onDismiss = { onIntent(Intent.DismissDiscardDialog) },
            onConfirmDiscard = { onIntent(Intent.ConfirmDiscard) },
        )
    }
}
