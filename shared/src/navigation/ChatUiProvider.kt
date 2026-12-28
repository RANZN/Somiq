package com.ranjan.somiq.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig

/**
 * Platform-specific UI provider for the Chat feature.
 *
 * Each platform target supplies its own implementation:
 * - Android: Material 3 mobile Compose screens
 * - Desktop: Desktop Compose master-detail split & keyboard UX
 * - iOS: UIKitViewController bridges hosting pure SwiftUI views
 */
interface ChatUiProvider {
    @Composable
    fun ChatList(
        onConfigureUi: (ScreenUiConfig) -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        onNewChat: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
    )

    @Composable
    fun NewChat(
        onNavigateBack: () -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        modifier: Modifier,
    )

    @Composable
    fun Conversation(
        conversationId: String?,
        targetUserId: String?,
        initialTitle: String?,
        onNavigateBack: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
        modifier: Modifier,
    )

    @Composable
    fun VoiceCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    )

    @Composable
    fun VideoCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    )
}

val LocalChatUiProvider = staticCompositionLocalOf<ChatUiProvider?> { null }
