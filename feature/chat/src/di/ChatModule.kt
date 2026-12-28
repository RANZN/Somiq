package com.ranjan.somiq.chat.di

import com.ranjan.somiq.chat.data.local.ChatLocalDataSource
import com.ranjan.somiq.chat.data.local.InMemoryChatLocalDataSource
import com.ranjan.somiq.chat.data.remote.ChatWebSocketClient
import com.ranjan.somiq.chat.data.remote.KtorChatWebSocketClient
import com.ranjan.somiq.chat.data.repository.ChatRepositoryImpl
import com.ranjan.somiq.chat.domain.repository.ChatRepository
import com.ranjan.somiq.chat.domain.usecase.ChatRealtimeUseCase
import com.ranjan.somiq.chat.domain.usecase.CreateConversationUseCase
import com.ranjan.somiq.chat.domain.usecase.DeleteMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.EditMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.GetConversationsUseCase
import com.ranjan.somiq.chat.domain.usecase.GetMessagesUseCase
import com.ranjan.somiq.chat.domain.usecase.MarkAsReadUseCase
import com.ranjan.somiq.chat.domain.usecase.SearchChatUsersUseCase
import com.ranjan.somiq.chat.domain.usecase.SendMessageUseCase
import com.ranjan.somiq.chat.domain.usecase.ToggleReactionUseCase
import com.ranjan.somiq.chat.domain.usecase.UploadChatMediaUseCase
import com.ranjan.somiq.chat.ui.chatlist.ChatListViewModel
import com.ranjan.somiq.chat.ui.conversation.ConversationArgs
import com.ranjan.somiq.chat.ui.conversation.ConversationViewModel
import com.ranjan.somiq.chat.ui.newchat.NewChatViewModel
import com.ranjan.somiq.chat.ui.videocall.VideoCallViewModel
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallViewModel
import com.ranjan.somiq.core.di.WsClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val chatModule = module {
    single<ChatWebSocketClient> {
        KtorChatWebSocketClient(
            wsHttpClient = get<HttpClient>(WsClient),
            tokenProvider = get(),
            tokenRefresher = get(),
            authStateManager = get(),
            appScope = get<CoroutineScope>(),
        )
    }

    single<ChatRepository> {
        ChatRepositoryImpl(
            httpClient = get<HttpClient>(),
            webSocketClient = get(),
            authStateManager = get(),
            appScope = get<CoroutineScope>(),
            localDataSource = getOrNull<ChatLocalDataSource>() ?: InMemoryChatLocalDataSource(),
        )
    }

    factoryOf(::ChatRealtimeUseCase)
    factoryOf(::GetConversationsUseCase)
    factoryOf(::GetMessagesUseCase)
    factoryOf(::SendMessageUseCase)
    factoryOf(::EditMessageUseCase)
    factoryOf(::DeleteMessageUseCase)
    factoryOf(::ToggleReactionUseCase)
    factoryOf(::CreateConversationUseCase)
    factoryOf(::MarkAsReadUseCase)
    factoryOf(::SearchChatUsersUseCase)
    factoryOf(::UploadChatMediaUseCase)

    viewModelOf(::ChatListViewModel)
    viewModelOf(::NewChatViewModel)

    viewModel { params ->
        val args = params.get<ConversationArgs>()
        ConversationViewModel(
            initialConversationId = args.conversationId,
            targetUserId = args.targetUserId,
            initialTitle = args.initialTitle,
            chatRealtimeUseCase = get(),
            getConversationsUseCase = get(),
            createConversationUseCase = get(),
            getMessagesUseCase = get(),
            sendMessageUseCase = get(),
            editMessageUseCase = get(),
            deleteMessageUseCase = get(),
            toggleReactionUseCase = get(),
            markAsReadUseCase = get(),
            uploadChatMediaUseCase = get(),
            authStateManager = get(),
            mediaPicker = get(),
        )
    }

    viewModel { params ->
        VoiceCallViewModel(
            otherUserId = params.get(),
            otherUserName = params.get(),
        )
    }

    viewModel { params ->
        VideoCallViewModel(
            otherUserId = params.get(),
            otherUserName = params.get(),
        )
    }
}
