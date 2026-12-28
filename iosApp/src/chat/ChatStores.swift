import Combine
import Foundation
import SwiftUI
import UIKit
import KotlinModules

@MainActor
final class ChatListStore: ObservableObject {
    @Published var snapshot: IosChatListSnapshot?
    private let bridge: IosChatListBridge
    private var cancellable: IosChatCancellable?

    init(bridge: IosChatListBridge) {
        self.bridge = bridge
        self.cancellable = bridge.observe { [weak self] state in
            self?.snapshot = state
        }
    }

    deinit {
        cancellable?.cancel()
    }

    func refresh() { bridge.refresh() }
    func loadMore() { bridge.loadMore() }
    func retry() { bridge.retry() }
    func openNewChat() { bridge.openNewChat() }
    func openConversation(id: String) { bridge.openConversation(conversationId: id) }
}

@MainActor
final class NewChatStore: ObservableObject {
    @Published var snapshot: IosNewChatSnapshot?
    private let bridge: IosNewChatBridge
    private var cancellable: IosChatCancellable?

    init(bridge: IosNewChatBridge) {
        self.bridge = bridge
        self.cancellable = bridge.observe { [weak self] state in
            self?.snapshot = state
        }
    }

    deinit {
        cancellable?.cancel()
    }

    var queryBinding: Binding<String> {
        Binding(
            get: { self.snapshot?.query ?? "" },
            set: { self.bridge.onQueryChange(query: $0) }
        )
    }

    var groupTitleBinding: Binding<String> {
        Binding(
            get: { self.snapshot?.groupTitle ?? "" },
            set: { self.bridge.onGroupTitleChange(title: $0) }
        )
    }

    func retrySearch() { bridge.retrySearch() }
    func toggleGroupMode() { bridge.toggleGroupMode() }
    func removeSelectedUser(userId: String) { bridge.removeSelectedUser(userId: userId) }
    func createGroup() { bridge.createGroup() }
    func navigateBack() { bridge.navigateBack() }
    func clickUser(id: String) { bridge.clickUser(userId: id) }
}

@MainActor
final class ConversationStore: ObservableObject {
    @Published var snapshot: IosConversationSnapshot?
    @Published var scrollToMessageId: String?
    @Published var toastMessage: String?

    private let bridge: IosConversationBridge
    private var cancellable: IosChatCancellable?

    init(bridge: IosConversationBridge) {
        self.bridge = bridge
        self.cancellable = bridge.observe(
            onState: { [weak self] state in
                self?.snapshot = state
            },
            onScrollToMessageId: { [weak self] messageId in
                DispatchQueue.main.async {
                    self?.scrollToMessageId = messageId
                }
            }
        )
    }

    deinit {
        cancellable?.cancel()
    }

    var messageTextBinding: Binding<String> {
        Binding(
            get: { self.snapshot?.messageText ?? "" },
            set: { self.bridge.onMessageTextChange(text: $0) }
        )
    }

    func loadMore() { bridge.loadMore() }
    func retry() { bridge.retry() }
    func sendMessage() { bridge.sendMessage() }
    func attachMedia() { bridge.attachMedia() }
    func retryMessage(clientMessageId: String) { bridge.retryMessage(clientMessageId: clientMessageId) }
    func cancelMediaUpload(clientMessageId: String) { bridge.cancelMediaUpload(clientMessageId: clientMessageId) }
    func openImagePreview(url: String) { bridge.openImagePreview(rawOrResolvedUrl: url) }
    func closeImagePreview() { bridge.closeImagePreview() }
    func openMessageActions(messageId: String) { bridge.openMessageActions(messageId: messageId) }
    func dismissMessageActions() { bridge.dismissMessageActions() }
    func startReply(messageId: String) { bridge.startReply(messageId: messageId) }
    func cancelReply() { bridge.cancelReply() }
    func startEdit(messageId: String) { bridge.startEdit(messageId: messageId) }
    func cancelEdit() { bridge.cancelEdit() }
    func deleteMessage(messageId: String) { bridge.deleteMessage(messageId: messageId) }
    func toggleReaction(messageId: String, emoji: String) { bridge.toggleReaction(messageId: messageId, emoji: emoji) }
    func jumpToMessage(messageId: String) { bridge.jumpToMessage(messageId: messageId) }
    func navigateBack() { bridge.navigateBack() }
    func startVoiceCall() { bridge.startVoiceCall() }
    func startVideoCall() { bridge.startVideoCall() }

    func copyMessage(_ message: IosChatMessageItem) {
        UIPasteboard.general.string = message.content
        bridge.copiedMessage()
        if let copiedText = snapshot?.strings.copiedLabel, !copiedText.isEmpty {
            toastMessage = copiedText
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) { [weak self] in
                if self?.toastMessage == copiedText {
                    self?.toastMessage = nil
                }
            }
        }
    }
}

@MainActor
final class VoiceCallStore: ObservableObject {
    @Published var snapshot: IosVoiceCallSnapshot?
    private let bridge: IosVoiceCallBridge
    private var cancellable: IosChatCancellable?

    init(bridge: IosVoiceCallBridge) {
        self.bridge = bridge
        self.cancellable = bridge.observe { [weak self] state in
            self?.snapshot = state
        }
    }

    deinit { cancellable?.cancel() }

    func startCall() { bridge.startCall() }
    func endCall() { bridge.endCall() }
    func muteToggle() { bridge.muteToggle() }
    func speakerToggle() { bridge.speakerToggle() }
}

@MainActor
final class VideoCallStore: ObservableObject {
    @Published var snapshot: IosVideoCallSnapshot?
    private let bridge: IosVideoCallBridge
    private var cancellable: IosChatCancellable?

    init(bridge: IosVideoCallBridge) {
        self.bridge = bridge
        self.cancellable = bridge.observe { [weak self] state in
            self?.snapshot = state
        }
    }

    deinit { cancellable?.cancel() }

    func startCall() { bridge.startCall() }
    func endCall() { bridge.endCall() }
    func toggleCamera() { bridge.toggleCamera() }
    func toggleMic() { bridge.toggleMic() }
}

func registerIosChatScreens() {
    IosChatSwiftRegistry.shared.makeChatListVC = { bridge in
        UIHostingController(rootView: ChatListView(bridge: bridge))
    }
    IosChatSwiftRegistry.shared.makeNewChatVC = { bridge in
        UIHostingController(rootView: NewChatView(bridge: bridge))
    }
    IosChatSwiftRegistry.shared.makeConversationVC = { bridge in
        UIHostingController(rootView: ConversationView(bridge: bridge))
    }
    IosChatSwiftRegistry.shared.makeVoiceCallVC = { bridge in
        UIHostingController(rootView: VoiceCallView(bridge: bridge))
    }
    IosChatSwiftRegistry.shared.makeVideoCallVC = { bridge in
        UIHostingController(rootView: VideoCallView(bridge: bridge))
    }
}
