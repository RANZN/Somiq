package com.ranjan.somiq.chat

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.ranjan.somiq.chat.chatlist.ChatListScreenHost
import com.ranjan.somiq.chat.conversation.ConversationScreenHost
import com.ranjan.somiq.chat.newchat.NewChatScreenHost
import com.ranjan.somiq.chat.ui.conversation.ConversationContract.Intent
import com.ranjan.somiq.chat.videocall.VideoCallScreenHost
import com.ranjan.somiq.chat.voicecall.VoiceCallScreenHost
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig
import com.ranjan.somiq.navigation.ChatUiProvider

object AndroidChatUiProvider : ChatUiProvider {
    @Composable
    override fun ChatList(
        onConfigureUi: (ScreenUiConfig) -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        onNewChat: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
    ) {
        ChatListScreenHost(
            onConfigureUi = onConfigureUi,
            onNavigateToConversation = onNavigateToConversation,
            onNewChat = onNewChat,
        )
    }

    @Composable
    override fun NewChat(
        onNavigateBack: () -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        modifier: Modifier,
    ) {
        NewChatScreenHost(
            onNavigateBack = onNavigateBack,
            onNavigateToConversation = onNavigateToConversation,
            modifier = modifier,
        )
    }

    @Composable
    override fun Conversation(
        conversationId: String?,
        targetUserId: String?,
        initialTitle: String?,
        onNavigateBack: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
        modifier: Modifier,
    ) {
        val haptic = LocalHapticFeedback.current
        ConversationScreenHost(
            conversationId = conversationId,
            targetUserId = targetUserId,
            initialTitle = initialTitle,
            showBackButton = true,
            enableSecondaryClickMenu = false,
            onLongPressHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onSystemBackEffect = { uiState, onIntent ->
                BackHandler(
                    enabled = uiState.previewImageUrl != null ||
                        uiState.selectedActionMessage != null ||
                        uiState.editingMessage != null ||
                        uiState.replyingTo != null,
                ) {
                    when {
                        uiState.previewImageUrl != null -> onIntent(Intent.CloseImagePreview)
                        uiState.selectedActionMessage != null -> onIntent(Intent.DismissMessageActions)
                        uiState.editingMessage != null -> onIntent(Intent.CancelEdit)
                        uiState.replyingTo != null -> onIntent(Intent.CancelReply)
                    }
                }
            },
            onNavigateBack = onNavigateBack,
            onStartVoiceCall = onStartVoiceCall,
            onStartVideoCall = onStartVideoCall,
            modifier = modifier,
        )
    }

    @Composable
    override fun VoiceCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    ) {
        VoiceCallScreenHost(
            otherUserId = otherUserId,
            otherUserName = otherUserName,
            onCallEnded = onCallEnded,
            modifier = modifier,
        )
    }

    @Composable
    override fun VideoCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    ) {
        VideoCallScreenHost(
            otherUserId = otherUserId,
            otherUserName = otherUserName,
            onCallEnded = onCallEnded,
            modifier = modifier,
        )
    }
}
