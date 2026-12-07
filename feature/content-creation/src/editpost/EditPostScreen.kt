package com.ranjan.somiq.editpost

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.contentcreation.components.CaptionEditorSection
import com.ranjan.somiq.contentcreation.components.DiscardDraftDialog
import com.ranjan.somiq.contentcreation.components.PostMetadataSection
import com.ranjan.somiq.core.presentation.component.AppAsyncImage
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.createpost.CreatePostContract
import com.ranjan.somiq.editpost.EditPostContract.Intent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPostScreen(
    state: EditPostContract.UiState,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Post") },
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
                        onClick = { onIntent(Intent.Save) },
                        enabled = state.canSave,
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = "Save",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.canSave) {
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
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when {
                state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                state.error != null && state.initialCaption.isEmpty() && state.initialMediaUrls.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = state.error.asString(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = { onIntent(Intent.Load) }) {
                            Text("Retry")
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (state.mediaUrls.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(state.mediaUrls) { index, url ->
                                    Box(
                                        modifier = Modifier
                                            .size(120.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) {
                                        AppAsyncImage(
                                            imageUrl = url,
                                            contentDescription = "Post image ${index + 1}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                        if (state.mediaUrls.size > 1) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(6.dp)
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.65f))
                                                    .clickable { onIntent(Intent.RemoveMediaAt(index)) }
                                                    .align(Alignment.TopEnd),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Remove photo",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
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

                        state.error?.let { err ->
                            Text(
                                text = err.asString(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { onIntent(Intent.RequestDelete) },
                            enabled = !state.isSaving && !state.isDeleting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.isDeleting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete post",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Delete Post",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showDiscardDialog) {
        DiscardDraftDialog(
            title = "Discard changes?",
            message = "You have unsaved changes to this post.",
            onDismiss = { onIntent(Intent.DismissDiscardDialog) },
            onConfirmDiscard = { onIntent(Intent.ConfirmDiscard) },
        )
    }

    if (state.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { onIntent(Intent.DismissDeleteDialog) },
            title = { Text("Delete post?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onIntent(Intent.ConfirmDelete) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(Intent.DismissDeleteDialog) }) {
                    Text("Cancel")
                }
            },
        )
    }
}
