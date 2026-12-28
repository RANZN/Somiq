import SwiftUI
import KotlinModules

struct ChatListView: View {
    @StateObject private var store: ChatListStore

    init(bridge: IosChatListBridge) {
        _store = StateObject(wrappedValue: ChatListStore(bridge: bridge))
    }

    var body: some View {
        Group {
            if let state = store.snapshot {
                VStack(spacing: 0) {
                    headerBar(strings: state.strings)

                    if let banner = state.connectionBannerText, !banner.isEmpty {
                        Text(banner)
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 6)
                            .background(Color(.secondarySystemBackground))
                    }

                    contentBody(state: state)
                }
                .background(Color(.systemBackground))
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }

    @ViewBuilder
    private func headerBar(strings: IosChatStrings) -> some View {
        HStack {
            Text(strings.chatsTitle)
                .font(.system(size: 28, weight: .bold))
            Spacer()
            Button {
                store.openNewChat()
            } label: {
                Image(systemName: "square.and.pencil")
                    .font(.system(size: 20, weight: .semibold))
                    .padding(8)
            }
            .accessibilityLabel(strings.newMessageLabel)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(.bar)
    }

    @ViewBuilder
    private func contentBody(state: IosChatListSnapshot) -> some View {
        if state.showLoading {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.showError {
            VStack(spacing: 10) {
                Text(state.errorText ?? "")
                    .font(.body)
                    .foregroundStyle(.red)
                    .multilineTextAlignment(.center)
                Button(state.strings.tapToRetryLabel) {
                    store.retry()
                }
                .buttonStyle(.borderedProminent)
            }
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.isEmpty {
            ScrollView {
                VStack(spacing: 12) {
                    Image(systemName: "bubble.left.and.bubble.right.fill")
                        .font(.system(size: 46))
                        .foregroundStyle(Color.accentColor)
                    Text(state.strings.noConversationsTitle)
                        .font(.headline)
                    Text(state.strings.noConversationsSubtitle)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                    Button(state.strings.startConversationLabel) {
                        store.openNewChat()
                    }
                    .buttonStyle(.borderedProminent)
                    .padding(.top, 4)
                }
                .padding(32)
                .frame(maxWidth: .infinity, minHeight: 380)
            }
            .refreshable {
                store.refresh()
            }
        } else {
            List {
                ForEach(Array(state.items.enumerated()), id: \.element.id) { index, item in
                    Button {
                        store.openConversation(id: item.id)
                    } label: {
                        ConversationRowView(item: item)
                    }
                    .buttonStyle(.plain)
                    .listRowInsets(EdgeInsets(top: 10, leading: 16, bottom: 10, trailing: 16))
                    .onAppear {
                        if index >= state.items.count - 3 && state.canLoadMore {
                            store.loadMore()
                        }
                    }
                }

                if state.isLoadingMore {
                    HStack {
                        Spacer()
                        ProgressView()
                        Spacer()
                    }
                    .listRowSeparator(.hidden)
                }
            }
            .listStyle(.plain)
            .refreshable {
                store.refresh()
            }
        }
    }
}

private struct ConversationRowView: View {
    let item: IosChatListItem

    var body: some View {
        HStack(spacing: 12) {
            ChatAvatarView(
                imageUrl: item.avatarUrl,
                initial: item.initial,
                isGroup: item.isGroup,
                size: 50
            )

            VStack(alignment: .leading, spacing: 4) {
                HStack(alignment: .firstTextBaseline) {
                    Text(item.title)
                        .font(.body.weight(item.hasUnread ? .bold : .semibold))
                        .lineLimit(1)
                    Spacer(minLength: 8)
                    if !item.timeLabel.isEmpty {
                        Text(item.timeLabel)
                            .font(.caption.weight(item.hasUnread ? .semibold : .regular))
                            .foregroundStyle(item.hasUnread ? Color.accentColor : Color.secondary)
                    }
                }

                HStack(alignment: .center) {
                    Text(item.preview)
                        .font(.subheadline.weight(item.hasUnread || item.isTyping ? .medium : .regular))
                        .foregroundStyle(
                            item.isTyping
                            ? Color.accentColor
                            : (item.hasUnread ? Color.primary : Color.secondary)
                        )
                        .lineLimit(1)
                    Spacer(minLength: 8)
                    if let badge = item.unreadBadgeText {
                        Text(badge)
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(Capsule().fill(Color.accentColor))
                    }
                }
            }
        }
        .contentShape(Rectangle())
    }
}
