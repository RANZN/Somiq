package com.ranjan.somiq.app.home.ui

import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiIntent

object HomeContract {
    data class UiState(
        val selectedTab: HomeTab = HomeTab.Updates,
        val searchQuery: String = "",
        val scrollToTopKey: Int = 0
    )sealed interface Intent : BaseUiIntent {
        data class SelectTab(val tab: HomeTab) : Intent
        data class SearchQueryChange(val query: String) : Intent
        data object Setting : Intent
        // Navigation Intents
        data class NavigateToUser(val userId: String) : Intent
        data class NavigateToPost(val postId: String) : Intent
        data class NavigateToComments(val postId: String) : Intent
        data class NavigateToStory(val storyId: String) : Intent
        data class ShowShareDialog(val postId: String) : Intent
        data class ShowMoreOptions(val postId: String) : Intent
        data class NavigateToEditProfile(val userId: String) : Intent
        data class NavigateToSettings(val userId: String) : Intent
        data class NavigateToFollowers(val userId: String) : Intent
        data class NavigateToFollowing(val userId: String) : Intent
        data class NavigateToConversation(
            val conversationId: String,
            val otherUserId: String? = null,
            val title: String? = null,
        ) : Intent
        data object NavigateToNotifications : Intent
        data object CreatePost : Intent
        data class NavigateToEditPost(val postId: String) : Intent
        data object NewChat : Intent
        data object NavigateToCreateStory : Intent
    }
    sealed interface Effect : BaseUiEffect {
        data object Setting : Effect
        // Navigation Effects
        data class NavigateToUser(val userId: String) : Effect
        data class NavigateToPost(val postId: String) : Effect
        data class NavigateToComments(val postId: String) : Effect
        data class NavigateToStory(val storyId: String) : Effect
        data class ShowShareDialog(val postId: String) : Effect
        data class ShowMoreOptions(val postId: String) : Effect
        data class NavigateToEditProfile(val userId: String) : Effect
        data class NavigateToSettings(val userId: String) : Effect
        data class NavigateToFollowers(val userId: String) : Effect
        data class NavigateToFollowing(val userId: String) : Effect
        data class NavigateToConversation(
            val conversationId: String,
            val otherUserId: String? = null,
            val title: String? = null,
        ) : Effect
        data object NavigateToNotifications : Effect
        data object NavigateToCreatePost : Effect
        data class NavigateToEditPost(val postId: String) : Effect
        data object NavigateToCreateStory : Effect
        data object NavigateToNewChat : Effect
    }
}
