package com.ranjan.somiq.chat

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.chat.chatlist.DesktopChatSplitHost
import com.ranjan.somiq.chat.conversation.ConversationScreenHost
import com.ranjan.somiq.chat.newchat.NewChatScreenHost
import com.ranjan.somiq.chat.videocall.VideoCallScreenHost
import com.ranjan.somiq.chat.voicecall.VoiceCallScreenHost
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig
import com.ranjan.somiq.navigation.ChatUiProvider

object DesktopChatUiProvider : ChatUiProvider {
    @Composable
    override fun ChatList(
        onConfigureUi: (ScreenUiConfig) -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        onNewChat: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
    ) {
        DesktopChatSplitHost(
            onConfigureUi = onConfigureUi,
            onStartVoiceCall = onStartVoiceCall,
            onStartVideoCall = onStartVideoCall,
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
            listOverlay = { listState ->
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                )
            },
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
        ConversationScreenHost(
            conversationId = conversationId,
            targetUserId = targetUserId,
            initialTitle = initialTitle,
            showBackButton = true,
            enableSecondaryClickMenu = true,
            listOverlay = { listState ->
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    reverseLayout = true,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                )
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
