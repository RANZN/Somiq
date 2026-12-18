package com.ranjan.somiq.profile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.core.presentation.component.AppAsyncImage
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_message_user
import com.ranjan.somiq.feed.domain.model.Post
import com.ranjan.somiq.feed.domain.model.Story
import com.ranjan.somiq.feed.ui.components.UserAvatar
import com.ranjan.somiq.profile.domain.model.ProfileResponse
import com.ranjan.somiq.profile.ui.ProfileContract.Intent
import com.ranjan.somiq.profile.ui.ProfileContract.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    onPostClick: (String) -> Unit = {},
    onMessageClick: (() -> Unit)? = null,
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            gridState.animateScrollToItem(0)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when {
            uiState.isLoading && uiState.profile == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.error != null && uiState.profile == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .padding(16.dp)
                            .clickable { onIntent(Intent.Retry) },
                    ) {
                        Text(
                            text = uiState.error.asString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "Tap to retry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            uiState.profile != null -> {
                val profile = uiState.profile
                val activePosts = when {
                    uiState.isOwnProfile && uiState.selectedTab == ProfileTab.Saved -> uiState.savedPosts
                    else -> uiState.myPosts
                }
                val pullToRefreshState = rememberPullToRefreshState()

                PullToRefreshBox(
                    isRefreshing = uiState.refreshing,
                    onRefresh = { onIntent(Intent.RefreshProfile) },
                    state = pullToRefreshState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        item(
                            key = "profile_header",
                            span = { GridItemSpan(3) },
                        ) {
                            ProfileHeaderSection(
                                profile = profile,
                                stories = uiState.myStories,
                                actualPostsCount = uiState.myPosts.size,
                                onMessageClick = onMessageClick,
                            )
                        }

                        if (uiState.isOwnProfile) {
                            item(
                                key = "profile_tabs",
                                span = { GridItemSpan(3) },
                            ) {
                                val selectedTabIndex = when (uiState.selectedTab) {
                                    ProfileTab.MyPosts -> 0
                                    ProfileTab.Saved -> 1
                                }
                                Column {
                                    SecondaryTabRow(
                                        selectedTabIndex = selectedTabIndex,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Tab(
                                            selected = uiState.selectedTab == ProfileTab.MyPosts,
                                            onClick = { onIntent(Intent.SelectTab(ProfileTab.MyPosts)) },
                                            text = { Text("Posts (${uiState.myPosts.size})") },
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.GridOn,
                                                    contentDescription = "Posts",
                                                )
                                            },
                                        )
                                        Tab(
                                            selected = uiState.selectedTab == ProfileTab.Saved,
                                            onClick = { onIntent(Intent.SelectTab(ProfileTab.Saved)) },
                                            text = { Text("Saved (${uiState.savedPosts.size})") },
                                            icon = {
                                                Icon(
                                                    imageVector = if (uiState.selectedTab == ProfileTab.Saved) {
                                                        Icons.Default.Bookmark
                                                    } else {
                                                        Icons.Outlined.BookmarkBorder
                                                    },
                                                    contentDescription = "Saved",
                                                )
                                            },
                                        )
                                    }
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }

                        if (activePosts.isEmpty()) {
                            item(
                                key = "empty_posts",
                                span = { GridItemSpan(3) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = 24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (uiState.isOwnProfile && uiState.selectedTab == ProfileTab.Saved) {
                                                "No saved posts yet"
                                            } else {
                                                "No posts yet"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (uiState.isOwnProfile && uiState.selectedTab == ProfileTab.Saved) {
                                                "Bookmark posts from your feed to find them here"
                                            } else {
                                                "Posts shared here will appear in this grid"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = activePosts,
                                key = { it.id },
                            ) { post ->
                                PostGridThumbnail(
                                    post = post,
                                    onClick = { onPostClick(post.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeaderSection(
    profile: ProfileResponse,
    stories: List<Story>,
    actualPostsCount: Int,
    onMessageClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            UserAvatar(
                imageUrl = profile.user.profilePictureUrl,
                displayName = profile.user.name,
                size = 92.dp,
                showRing = true,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = profile.user.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            if (!profile.user.username.isNullOrBlank()) {
                Text(
                    text = "@${profile.user.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            if (!profile.user.bio.isNullOrBlank()) {
                Text(
                    text = profile.user.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, start = 12.dp, end = 12.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val displayedPosts = maxOf(profile.postsCount, actualPostsCount.toLong())
                    ProfileStat(displayedPosts.toString(), "Posts")
                    ProfileStat(profile.followersCount.toString(), "Followers")
                    ProfileStat(profile.followingCount.toString(), "Following")
                }
            }

            if (onMessageClick != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onMessageClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(org.jetbrains.compose.resources.stringResource(Res.string.chat_message_user))
                }
            }

            if (stories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = stories, key = { it.id }) { story ->
                        UserAvatar(
                            imageUrl = story.mediaUrl,
                            displayName = story.authorName,
                            size = 64.dp,
                            showRing = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(count: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PostGridThumbnail(
    post: Post,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        if (post.mediaUrls.isNotEmpty()) {
            AppAsyncImage(
                imageUrl = post.mediaUrls.first(),
                contentDescription = post.caption.takeIf { it.isNotBlank() },
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (post.mediaUrls.size > 1) {
                Icon(
                    imageVector = Icons.Default.Collections,
                    contentDescription = "Multiple images",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(18.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            )
                        )
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = post.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
