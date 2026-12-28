package com.ranjan.somiq.chat

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitViewController
import com.ranjan.somiq.chat.ui.chatlist.ChatListContract
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.chat.ui.conversation.ConversationArgs
import com.ranjan.somiq.chat.ui.conversation.ConversationContract
import com.ranjan.somiq.chat.ui.conversation.ConversationViewModel
import com.ranjan.somiq.chat.ui.newchat.NewChatContract
import com.ranjan.somiq.chat.ui.newchat.NewChatViewModel
import com.ranjan.somiq.chat.ui.videocall.VideoCallContract
import com.ranjan.somiq.chat.ui.videocall.VideoCallViewModel
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallContract
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallViewModel
import com.ranjan.somiq.core.presentation.model.ScreenUiConfig
import com.ranjan.somiq.core.presentation.util.collectEffects
import com.ranjan.somiq.navigation.ChatUiProvider
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import platform.UIKit.UIViewController

/**
 * Registry populated from Swift at app launch (`iosApp.swift`) with pure SwiftUI
 * `UIHostingController` view-controller factories for each Chat destination.
 */
object IosChatSwiftRegistry {
    var makeChatListVC: ((IosChatListBridge) -> UIViewController)? = null
    var makeNewChatVC: ((IosNewChatBridge) -> UIViewController)? = null
    var makeConversationVC: ((IosConversationBridge) -> UIViewController)? = null
    var makeVoiceCallVC: ((IosVoiceCallBridge) -> UIViewController)? = null
    var makeVideoCallVC: ((IosVideoCallBridge) -> UIViewController)? = null
}

object IosChatUiProvider : ChatUiProvider {
    @Composable
    override fun ChatList(
        onConfigureUi: (ScreenUiConfig) -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        onNewChat: () -> Unit,
        onStartVoiceCall: (userId: String, userName: String) -> Unit,
        onStartVideoCall: (userId: String, userName: String) -> Unit,
    ) {
        val viewModel: ChatListViewModel = koinViewModel()
        val bridge = remember(viewModel) { IosChatListBridge(viewModel) }

        LaunchedEffect(Unit) {
            onConfigureUi(ScreenUiConfig())
        }

        viewModel.collectEffects { effect ->
            when (effect) {
                is ChatListContract.Effect.NavigateToConversation -> onNavigateToConversation(
                    effect.conversationId,
                    effect.otherUserId,
                    effect.title,
                )
                ChatListContract.Effect.NavigateToNewChat -> onNewChat()
            }
        }

        UIKitViewController(
            factory = {
                IosChatSwiftRegistry.makeChatListVC?.invoke(bridge) ?: UIViewController(nibName = null, bundle = null)
            },
            onRelease = { bridge.dispose() },
            modifier = Modifier.fillMaxSize(),
        )
    }

    @Composable
    override fun NewChat(
        onNavigateBack: () -> Unit,
        onNavigateToConversation: (conversationId: String, otherUserId: String?, title: String?) -> Unit,
        modifier: Modifier,
    ) {
        val viewModel: NewChatViewModel = koinViewModel()
        val bridge = remember(viewModel) { IosNewChatBridge(viewModel) }

        viewModel.collectEffects { effect ->
            when (effect) {
                NewChatContract.Effect.NavigateBack -> onNavigateBack()
                is NewChatContract.Effect.NavigateToConversation -> onNavigateToConversation(
                    effect.conversationId,
                    effect.otherUserId,
                    effect.title,
                )
            }
        }

        UIKitViewController(
            factory = {
                IosChatSwiftRegistry.makeNewChatVC?.invoke(bridge) ?: UIViewController(nibName = null, bundle = null)
            },
            onRelease = { bridge.dispose() },
            modifier = modifier.fillMaxSize(),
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
        val viewModel: ConversationViewModel = koinViewModel(
            key = "${conversationId.orEmpty()}_${targetUserId.orEmpty()}",
            parameters = {
                parametersOf(
                    ConversationArgs(
                        conversationId = conversationId,
                        targetUserId = targetUserId,
                        initialTitle = initialTitle,
                    )
                )
            },
        )
        val bridge = remember(viewModel) { IosConversationBridge(viewModel) }

        viewModel.collectEffects { effect ->
            when (effect) {
                ConversationContract.Effect.NavigateBack -> onNavigateBack()
                is ConversationContract.Effect.ScrollToMessageIndex -> bridge.emitScrollToIndex(effect.index)
                is ConversationContract.Effect.StartVoiceCall -> onStartVoiceCall(effect.userId, effect.userName)
                is ConversationContract.Effect.StartVideoCall -> onStartVideoCall(effect.userId, effect.userName)
            }
        }

        UIKitViewController(
            factory = {
                IosChatSwiftRegistry.makeConversationVC?.invoke(bridge)
                    ?: UIViewController(nibName = null, bundle = null)
            },
            onRelease = { bridge.dispose() },
            modifier = modifier.fillMaxSize(),
        )
    }

    @Composable
    override fun VoiceCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    ) {
        val viewModel: VoiceCallViewModel = koinViewModel(
            parameters = { parametersOf(otherUserId, otherUserName) }
        )
        val bridge = remember(viewModel) { IosVoiceCallBridge(viewModel) }

        viewModel.collectEffects { effect ->
            when (effect) {
                VoiceCallContract.Effect.CallEnded -> onCallEnded()
            }
        }

        UIKitViewController(
            factory = {
                IosChatSwiftRegistry.makeVoiceCallVC?.invoke(bridge) ?: UIViewController(nibName = null, bundle = null)
            },
            onRelease = { bridge.dispose() },
            modifier = modifier.fillMaxSize(),
        )
    }

    @Composable
    override fun VideoCall(
        otherUserId: String,
        otherUserName: String,
        onCallEnded: () -> Unit,
        modifier: Modifier,
    ) {
        val viewModel: VideoCallViewModel = koinViewModel(
            parameters = { parametersOf(otherUserId, otherUserName) }
        )
        val bridge = remember(viewModel) { IosVideoCallBridge(viewModel) }

        viewModel.collectEffects { effect ->
            when (effect) {
                VideoCallContract.Effect.CallEnded -> onCallEnded()
            }
        }

        UIKitViewController(
            factory = {
                IosChatSwiftRegistry.makeVideoCallVC?.invoke(bridge) ?: UIViewController(nibName = null, bundle = null)
            },
            onRelease = { bridge.dispose() },
            modifier = modifier.fillMaxSize(),
        )
    }
}
