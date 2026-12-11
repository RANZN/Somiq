package com.ranjan.somiq.app.postDetail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.Intent
import com.ranjan.somiq.app.postDetail.ui.PostDetailContract.UiState
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.feed.data.model.CommentResponse
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.ui.components.CommentComposerBar
import com.ranjan.somiq.feed.ui.components.CommentRow
import com.ranjan.somiq.feed.ui.components.LikesBottomSheet
import com.ranjan.somiq.feed.ui.components.PostItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    uiState: UiState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onIntent: (Intent) -> Unit = {}
) {
    val post = uiState.post

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Post",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            if (post != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    if (!post.commentsDisabled) {
                        CommentComposerBar(
                            value = uiState.commentText,
                            isSending = uiState.isPostingComment,
                            onValueChange = { onIntent(Intent.UpdateCommentText(it)) },
                            onSend = { onIntent(Intent.PostComment) },
                        )
                    } else {
                        Text(
                            text = "Comments are turned off for this post",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading && post == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.error != null && post == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = uiState.error.asString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { onIntent(Intent.Refresh) }) {
                                Text("Retry")
                            }
                        }
                    }
                }

                post != null -> {
                    val pullToRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { onIntent(Intent.Refresh) },
                        state = pullToRefreshState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
                        ) {
                            item(key = "post") {
                                PostItem(
                                    post = post,
                                    expandCaption = true,
                                    commentsCount = uiState.comments.size,
                                    onLikeClick = { onIntent(Intent.ToggleLike) },
                                    onLikesClick = { onIntent(Intent.OpenLikesSheet) },
                                    onSaveClick = { onIntent(Intent.ToggleBookmark) },
                                    onMoreClick = { onIntent(Intent.ShowMoreOptions) },
                                    onUserClick = { onIntent(Intent.OnUserClick(post.authorId)) },
                                )
                            }

                            item(key = "likes_summary") {
                                LikesSummaryBar(
                                    likesCount = post.likesCount,
                                    onClick = { onIntent(Intent.OpenLikesSheet) },
                                )
                            }

                            item(key = "comments_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Comments",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${uiState.comments.size}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (uiState.isLoadingComments && uiState.comments.isEmpty()) {
                                item(key = "comments_loading") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                    }
                                }
                            } else if (uiState.comments.isEmpty()) {
                                item(key = "comments_empty") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = "No comments yet",
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                text = if (post.commentsDisabled) {
                                                    "Comments are turned off for this post"
                                                } else {
                                                    "Be the first to share what you think"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(
                                    items = uiState.comments,
                                    key = { it.id },
                                ) { comment ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 3.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        CommentRow(
                                            comment = comment,
                                            onLikeClick = { onIntent(Intent.ToggleCommentLike(comment.id)) },
                                            onAuthorClick = { onIntent(Intent.OnUserClick(comment.authorId)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showLikesSheet && post != null) {
        LikesBottomSheet(
            likers = uiState.postLikers,
            totalLikesCount = post.likesCount,
            isLoading = uiState.isLoadingLikes,
            onUserClick = { userId ->
                onIntent(Intent.DismissLikesSheet)
                onIntent(Intent.OnUserClick(userId))
            },
            onDismiss = { onIntent(Intent.DismissLikesSheet) },
        )
    }

    if (uiState.showOptionsSheet && post != null) {
        val isOwnPost = uiState.currentUserId != null && uiState.currentUserId == post.authorId
        ModalBottomSheet(onDismissRequest = { onIntent(Intent.DismissMoreOptions) }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (isOwnPost) {
                    ListItem(
                        headlineContent = { Text("Edit post") },
                        leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                        modifier = Modifier.clickable { onIntent(Intent.EditPost) }
                    )
                    ListItem(
                        headlineContent = {
                            Text("Delete post", color = MaterialTheme.colorScheme.error)
                        },
                        leadingContent = {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier.clickable { onIntent(Intent.RequestDeletePost) }
                    )
                }
                ListItem(
                    headlineContent = {
                        Text(if (post.isBookmarked) "Remove from saved" else "Save post")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = if (post.isBookmarked) {
                                Icons.Default.Bookmark
                            } else {
                                Icons.Default.BookmarkBorder
                            },
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.clickable {
                        onIntent(Intent.ToggleBookmark)
                        onIntent(Intent.DismissMoreOptions)
                    }
                )
            }
        }
    }

    if (uiState.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { onIntent(Intent.DismissDeleteDialog) },
            title = { Text("Delete post?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onIntent(Intent.ConfirmDeletePost) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(Intent.DismissDeleteDialog) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LikesSummaryBar(
    likesCount: Long,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (likesCount == 1L) "Liked by 1 person" else "Liked by $likesCount people",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = "View all",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
@Preview
fun PostDetailScreenPreview() {
    MaterialTheme {
        PostDetailScreen(
            uiState = UiState(
                post = Post(
                    id = "1",
                    caption = "This is a preview post caption showing the amazing details!",
                    authorId = "user1",
                    authorName = "John Doe",
                    authorUsername = "johndoe",
                    authorProfilePictureUrl = null,
                    createdAt = 1625097600000L,
                    updatedAt = null,
                    mediaUrls = emptyList(),
                    likesCount = 42,
                    bookmarksCount = 5,
                    isLiked = true,
                    isBookmarked = false
                ),
                comments = listOf(
                    CommentResponse(
                        id = "c1",
                        content = "Wow, this looks incredible! Thanks for sharing.",
                        authorId = "user2",
                        authorName = "Jane Smith",
                        authorUsername = "janesmith",
                        authorProfilePictureUrl = null,
                        createdAt = 1625098600000L,
                        updatedAt = null,
                        likesCount = 3,
                        repliesCount = 0
                    )
                )
            ),
            onBackClick = {},
            onIntent = {}
        )
    }
}
