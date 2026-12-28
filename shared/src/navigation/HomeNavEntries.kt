package com.ranjan.somiq.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.ranjan.somiq.app.home.ui.HomeNavigationHost
import com.ranjan.somiq.app.postDetail.ui.PostDetailHostScreen
import com.ranjan.somiq.collections.CollectionsScreen
import com.ranjan.somiq.feed.ui.storyview.StoryViewScreenHost
import com.ranjan.somiq.navigation.AppNavGraph.Collections
import com.ranjan.somiq.navigation.AppNavGraph.Conversation
import com.ranjan.somiq.navigation.AppNavGraph.CreatePostScreen
import com.ranjan.somiq.navigation.AppNavGraph.CreateStoryScreen
import com.ranjan.somiq.navigation.AppNavGraph.EditPostScreen
import com.ranjan.somiq.navigation.AppNavGraph.HomeGraph
import com.ranjan.somiq.navigation.AppNavGraph.NewChat
import com.ranjan.somiq.navigation.AppNavGraph.Notifications
import com.ranjan.somiq.navigation.AppNavGraph.PostDetail
import com.ranjan.somiq.navigation.AppNavGraph.Profile
import com.ranjan.somiq.navigation.AppNavGraph.Settings
import com.ranjan.somiq.navigation.AppNavGraph.StoryView
import com.ranjan.somiq.navigation.AppNavGraph.VideoCall
import com.ranjan.somiq.navigation.AppNavGraph.VoiceCall
import com.ranjan.somiq.notifications.NotificationsScreenHost
import com.ranjan.somiq.profile.ui.ProfileScreenHost
import com.ranjan.somiq.createpost.CreatePostScreenHost
import com.ranjan.somiq.createstory.CreateStoryScreenHost
import com.ranjan.somiq.editpost.EditPostScreenHost

fun EntryProviderScope<NavKey>.homeEntries(backStack: NavBackStack<NavKey>) {
    entry<HomeGraph> {
        HomeNavigationHost(
            onNavigateToUser = { backStack.add(Profile(it)) },
            onNavigateToPost = { postId -> backStack.add(PostDetail(postId)) },
            onNavigateToComments = { postId -> backStack.add(PostDetail(postId)) },
            onNavigateToStory = { storyId -> backStack.add(StoryView(storyId)) },
            onShowShareDialog = { },
            onShowMoreOptions = { },
            onNavigateToEditProfile = { },
            onNavigateToSettings = { },
            onNavigateToFollowers = { },
            onNavigateToFollowing = { },
            onNavigateToConversation = { conversationId, otherUserId, title ->
                backStack.add(
                    Conversation(
                        conversationId = conversationId,
                        targetUserId = otherUserId,
                        title = title,
                    )
                )
            },
            onNavigateToNewChat = { backStack.add(NewChat) },
            onStartVoiceCall = { userId, userName -> backStack.add(VoiceCall(userId, userName)) },
            onStartVideoCall = { userId, userName -> backStack.add(VideoCall(userId, userName)) },
            onNavigateToNotifications = { backStack.add(Notifications) },
            onNavigateToCreatePost = { backStack.add(CreatePostScreen) },
            onNavigateToEditPost = { postId -> backStack.add(EditPostScreen(postId)) },
            onNavigateToCreateStory = { backStack.add(CreateStoryScreen) },
            navigateToSettings = { backStack.add(Settings) }
        )
    }

    entry<CreatePostScreen> {
        CreatePostScreenHost(onBack = { backStack.removeLastOrNull() })
    }

    entry<EditPostScreen> { key: EditPostScreen ->
        EditPostScreenHost(
            postId = key.postId,
            onBack = { backStack.removeLastOrNull() },
            onPostDeleted = {
                backStack.removeLastOrNull()
                if (backStack.lastOrNull() is PostDetail) {
                    backStack.removeLastOrNull()
                }
            },
        )
    }

    entry<CreateStoryScreen> {
        CreateStoryScreenHost(onBack = { backStack.removeLastOrNull() })
    }

    entry<StoryView> { key: StoryView ->
        StoryViewScreenHost(
            storyId = key.storyId,
            onBack = { backStack.removeLastOrNull() },
        )
    }

    entry<Profile> { key: Profile ->
        ProfileScreenWithBack(
            userId = key.userId,
            onBack = { backStack.removeLastOrNull() },
            onNavigateToUser = { uid -> backStack.add(Profile(uid)) },
            onNavigateToPost = { postId -> backStack.add(PostDetail(postId)) },
            onNavigateToEditProfile = { },
            onNavigateToSettings = { },
            onNavigateToFollowers = { },
            onNavigateToFollowing = { },
            onMessageUser = { uid, name ->
                backStack.add(Conversation(targetUserId = uid, title = name.ifBlank { null }))
            },
        )
    }

    entry<NewChat> {
        LocalChatUiProvider.current?.NewChat(
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToConversation = { conversationId, otherUserId, title ->
                backStack.removeLastOrNull()
                backStack.add(
                    Conversation(
                        conversationId = conversationId,
                        targetUserId = otherUserId,
                        title = title,
                    )
                )
            },
            modifier = Modifier,
        )
    }

    entry<Conversation> { key: Conversation ->
        LocalChatUiProvider.current?.Conversation(
            conversationId = key.conversationId,
            targetUserId = key.targetUserId,
            initialTitle = key.title,
            onNavigateBack = { backStack.removeLastOrNull() },
            onStartVoiceCall = { userId, userName -> backStack.add(VoiceCall(userId, userName)) },
            onStartVideoCall = { userId, userName -> backStack.add(VideoCall(userId, userName)) },
            modifier = Modifier,
        )
    }

    entry<VoiceCall> { key: VoiceCall ->
        LocalChatUiProvider.current?.VoiceCall(
            otherUserId = key.userId,
            otherUserName = key.userName,
            onCallEnded = { backStack.removeLastOrNull() },
            modifier = Modifier,
        )
    }

    entry<VideoCall> { key: VideoCall ->
        LocalChatUiProvider.current?.VideoCall(
            otherUserId = key.userId,
            otherUserName = key.userName,
            onCallEnded = { backStack.removeLastOrNull() },
            modifier = Modifier,
        )
    }

    entry<PostDetail> { key: PostDetail ->
        PostDetailHostScreen(
            postId = key.postId,
            onBackClick = { backStack.removeLastOrNull() },
            onNavigateToEditPost = { postId -> backStack.add(EditPostScreen(postId)) },
            onNavigateToUser = { userId -> backStack.add(Profile(userId)) },
        )
    }

    entry<Notifications> {
        NotificationsScreenHost(
            onBackClick = { backStack.removeLastOrNull() },
        )
    }

    entry<Collections> {
        CollectionsScreen()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileScreenWithBack(
    userId: String?,
    onBack: () -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToPost: (String) -> Unit,
    onNavigateToEditProfile: (String) -> Unit,
    onNavigateToSettings: (String) -> Unit,
    onNavigateToFollowers: (String) -> Unit,
    onNavigateToFollowing: (String) -> Unit,
    onMessageUser: ((userId: String, name: String) -> Unit)? = null,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            ProfileScreenHost(
                userId = userId,
                onNavigateToEditProfile = onNavigateToEditProfile,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToFollowers = onNavigateToFollowers,
                onNavigateToFollowing = onNavigateToFollowing,
                onNavigateToPost = onNavigateToPost,
                onMessageUser = onMessageUser,
            )
        }
    }
}
