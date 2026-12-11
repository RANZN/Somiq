package com.ranjan.somiq.feed.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.feed.ui.FeedContract.Intent
import com.ranjan.somiq.feed.ui.FeedContract.UiState
import com.ranjan.somiq.feed.ui.components.CommentsBottomSheet
import com.ranjan.somiq.feed.ui.components.LikesBottomSheet
import com.ranjan.somiq.feed.ui.components.PaginatedLazyList
import com.ranjan.somiq.feed.ui.components.PostItem
import com.ranjan.somiq.feed.ui.components.StoriesSection
import com.ranjan.somiq.feed.ui.components.UploadProgressBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            uiState.showLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            uiState.showError -> {
                val pullToRefreshState = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = uiState.refreshing,
                    onRefresh = { onIntent(Intent.RefreshFeed) },
                    state = pullToRefreshState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .padding(16.dp)
                                .clickable { onIntent(Intent.Retry) }
                        ) {
                            Text(
                                text = uiState.error?.asString().orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Tap to retry or pull to refresh",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }

            else -> {
                val listState = rememberLazyListState()
                LaunchedEffect(scrollToTopTrigger) {
                    if (scrollToTopTrigger > 0) {
                        listState.animateScrollToItem(0)
                    }
                }
                PaginatedLazyList(
                    items = uiState.posts,
                    isLoading = uiState.loadingMore,
                    hasMore = uiState.hasMore,
                    onLoadMore = { onIntent(Intent.LoadMore) },
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                    key = { it.id },
                    contentPadding = PaddingValues(bottom = 84.dp),
                    isRefreshing = uiState.refreshing,
                    onRefresh = { onIntent(Intent.RefreshFeed) },
                    topContent = {
                        item(key = "stories") {
                            StoriesSection(
                                stories = uiState.stories,
                                modifier = Modifier.fillMaxWidth(),
                                showAddStoryItem = true,
                                onAddStoryClick = { onIntent(Intent.OnAddStoryClick) },
                                onStoryClick = { storyId -> onIntent(Intent.OnStoryClick(storyId)) }
                            )
                        }

                        // Display post upload progress loader directly below stories
                        item(key = "upload_progress") {
                            UploadProgressBanner(
                                state = uiState.uploadState,
                                onSuccessFinished = { onIntent(Intent.DismissUploadProgress) },
                                onRetryClick = { onIntent(Intent.RetryUpload) }
                            )
                        }
                    },
                    itemContent = { post ->
                        PostItem(
                            post = post,
                            onPostClick = { onIntent(Intent.OnPostClick(post.id)) },
                            onLikesClick = { onIntent(Intent.OnLikesClick(post.id)) },
                            onLikeClick = { onIntent(Intent.ToggleLike(post.id)) },
                            onCommentClick = { onIntent(Intent.OnCommentClick(post.id)) },
                            onShareClick = { onIntent(Intent.OnShareClick(post.id)) },
                            onSaveClick = { onIntent(Intent.ToggleBookmark(post.id)) },
                            onMoreClick = { onIntent(Intent.OnMoreClick(post.id)) },
                            onUserClick = { onIntent(Intent.OnUserClick(post.authorId)) }
                        )
                    }
                )
            }
        }
    }

    val optionsPost = uiState.optionsPost
    if (optionsPost != null) {
        val isOwnPost = uiState.currentUserId != null && uiState.currentUserId == optionsPost.authorId
        ModalBottomSheet(
            onDismissRequest = { onIntent(Intent.DismissPostOptions) }
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (isOwnPost) {
                    ListItem(
                        headlineContent = { Text("Edit post") },
                        leadingContent = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        },
                        modifier = Modifier.clickable {
                            onIntent(Intent.OnEditPostClick(optionsPost.id))
                        }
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
                        modifier = Modifier.clickable {
                            onIntent(Intent.RequestDeletePost(optionsPost.id))
                        }
                    )
                }
                ListItem(
                    headlineContent = {
                        Text(if (optionsPost.isBookmarked) "Remove from saved" else "Save post")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = if (optionsPost.isBookmarked) {
                                Icons.Default.Bookmark
                            } else {
                                Icons.Default.BookmarkBorder
                            },
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.clickable {
                        onIntent(Intent.ToggleBookmark(optionsPost.id))
                        onIntent(Intent.DismissPostOptions)
                    }
                )
                ListItem(
                    headlineContent = { Text("View post details") },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        onIntent(Intent.DismissPostOptions)
                        onIntent(Intent.OnPostClick(optionsPost.id))
                    }
                )
            }
        }
    }

    if (uiState.deleteConfirmPostId != null) {
        AlertDialog(
            onDismissRequest = { onIntent(Intent.DismissDeleteConfirmation) },
            title = { Text("Delete post?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onIntent(Intent.ConfirmDeletePost) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(Intent.DismissDeleteConfirmation) }) {
                    Text("Cancel")
                }
            }
        )
    }

    val commentsPost = uiState.commentsSheetPost
    if (commentsPost != null) {
        CommentsBottomSheet(
            comments = uiState.comments,
            isLoading = uiState.isLoadingComments,
            isPosting = uiState.isPostingComment,
            commentText = uiState.commentDraft,
            commentsDisabled = commentsPost.commentsDisabled,
            loadError = uiState.commentsLoadError,
            actionError = uiState.commentsActionError,
            onRetryLoad = { onIntent(Intent.RetryComments) },
            onDismissActionError = { onIntent(Intent.DismissCommentsError) },
            onCommentTextChange = { onIntent(Intent.UpdateCommentDraft(it)) },
            onPostComment = { onIntent(Intent.SubmitComment) },
            onToggleCommentLike = { onIntent(Intent.ToggleCommentLike(it)) },
            onAuthorClick = { userId ->
                onIntent(Intent.DismissCommentsSheet)
                onIntent(Intent.OnUserClick(userId))
            },
            onDismiss = { onIntent(Intent.DismissCommentsSheet) },
        )
    }

    val likesPost = uiState.likesSheetPost
    if (likesPost != null) {
        LikesBottomSheet(
            likers = uiState.postLikers,
            totalLikesCount = likesPost.likesCount,
            isLoading = uiState.isLoadingLikes,
            onUserClick = { userId ->
                onIntent(Intent.DismissLikesSheet)
                onIntent(Intent.OnUserClick(userId))
            },
            onDismiss = { onIntent(Intent.DismissLikesSheet) },
        )
    }
}
