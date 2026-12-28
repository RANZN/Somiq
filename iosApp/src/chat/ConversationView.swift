import SwiftUI
import KotlinModules

struct ConversationView: View {
    @StateObject private var store: ConversationStore
    @State private var activeVideoURL: URL?
    @State private var isNearBottom: Bool = true
    @FocusState private var isComposerFocused: Bool

    init(bridge: IosConversationBridge) {
        _store = StateObject(wrappedValue: ConversationStore(bridge: bridge))
    }

    var body: some View {
        Group {
            if let state = store.snapshot {
                ZStack {
                    VStack(spacing: 0) {
                        headerView(state: state)
                        Divider()
                        messagesArea(state: state)
                        Divider()
                        composerSection(state: state)
                    }
                    .background(Color(.systemGroupedBackground))

                    if let toast = store.toastMessage {
                        VStack {
                            Spacer()
                            Text(toast)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 10)
                                .background(Capsule().fill(Color.black.opacity(0.8)))
                                .padding(.bottom, 76)
                        }
                        .transition(.opacity)
                    }
                }
                .fullScreenCover(
                    isPresented: Binding(
                        get: { state.previewImageUrl != nil },
                        set: { if !$0 { store.closeImagePreview() } }
                    )
                ) {
                    if let url = state.previewImageUrl {
                        ChatFullscreenImageSheet(
                            urlString: url,
                            closeLabel: state.strings.cancelLabel,
                            onClose: { store.closeImagePreview() }
                        )
                    }
                }
                .sheet(
                    isPresented: Binding(
                        get: { activeVideoURL != nil },
                        set: { if !$0 { activeVideoURL = nil } }
                    )
                ) {
                    if let videoURL = activeVideoURL {
                        ChatVideoPlayerSheet(url: videoURL) {
                            activeVideoURL = nil
                        }
                    }
                }
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }

    @ViewBuilder
    private func headerView(state: IosConversationSnapshot) -> some View {
        if let selected = state.selectedMessage {
            HStack(spacing: 12) {
                Button {
                    store.dismissMessageActions()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 17, weight: .semibold))
                        .padding(6)
                }
                .accessibilityLabel(state.strings.cancelLabel)

                Text(state.selectedCountLabel ?? "1")
                    .font(.headline)

                Spacer()

                Button {
                    store.startReply(messageId: selected.id)
                    isComposerFocused = true
                } label: {
                    Image(systemName: "arrowshape.turn.up.left")
                        .font(.system(size: 17))
                        .padding(6)
                }
                .accessibilityLabel(state.strings.replyLabel)

                if selected.canCopy {
                    Button {
                        store.copyMessage(selected)
                    } label: {
                        Image(systemName: "doc.on.doc")
                            .font(.system(size: 17))
                            .padding(6)
                    }
                    .accessibilityLabel(state.strings.copyLabel)
                }

                if selected.canEdit {
                    Button {
                        store.startEdit(messageId: selected.id)
                        isComposerFocused = true
                    } label: {
                        Image(systemName: "pencil")
                            .font(.system(size: 17))
                            .padding(6)
                    }
                    .accessibilityLabel(state.strings.editLabel)
                }

                if selected.canDelete {
                    Button(role: .destructive) {
                        store.deleteMessage(messageId: selected.id)
                    } label: {
                        Image(systemName: "trash")
                            .font(.system(size: 17))
                            .foregroundStyle(.red)
                            .padding(6)
                    }
                    .accessibilityLabel(state.strings.deleteLabel)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Color(.secondarySystemBackground))
        } else {
            HStack(spacing: 10) {
                Button {
                    store.navigateBack()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .semibold))
                        .padding(6)
                }
                .accessibilityLabel(state.strings.backLabel)

                ChatAvatarView(
                    imageUrl: state.avatarUrl,
                    initial: state.initial,
                    isGroup: state.isGroup,
                    size: 38
                )

                VStack(alignment: .leading, spacing: 1) {
                    Text(state.title)
                        .font(.headline)
                        .lineLimit(1)
                    if !state.subtitle.isEmpty {
                        Text(state.subtitle)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                }

                Spacer()

                Button {
                    store.startVoiceCall()
                } label: {
                    Image(systemName: "phone")
                        .font(.system(size: 18))
                        .padding(6)
                }
                .accessibilityLabel(state.strings.voiceCallLabel)

                Button {
                    store.startVideoCall()
                } label: {
                    Image(systemName: "video")
                        .font(.system(size: 18))
                        .padding(6)
                }
                .accessibilityLabel(state.strings.videoCallLabel)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .background(.bar)
        }
    }

    @ViewBuilder
    private func messagesArea(state: IosConversationSnapshot) -> some View {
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
        } else if state.messages.isEmpty {
            Text(state.strings.noMessagesYetLabel)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .onTapGesture {
                    isComposerFocused = false
                    store.dismissMessageActions()
                }
        } else {
            ScrollViewReader { proxy in
                ZStack(alignment: .bottomTrailing) {
                    ScrollView {
                        LazyVStack(spacing: 4) {
                            if state.canLoadMore {
                                if state.isLoadingMore {
                                    ProgressView()
                                        .padding(.vertical, 8)
                                } else {
                                    Button(state.strings.loadOlderMessagesLabel) {
                                        store.loadMore()
                                    }
                                    .font(.caption.weight(.medium))
                                    .padding(.vertical, 8)
                                }
                            }

                            ForEach(state.messages, id: \.id) { message in
                                VStack(spacing: 4) {
                                    if let dateLabel = message.dateHeaderLabel, !dateLabel.isEmpty {
                                        Text(dateLabel)
                                            .font(.caption.weight(.medium))
                                            .foregroundStyle(.secondary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 4)
                                            .background(Capsule().fill(Color(.secondarySystemBackground)))
                                            .padding(.vertical, 6)
                                    }

                                    MessageBubbleRowView(
                                        message: message,
                                        strings: state.strings,
                                        quickEmojis: state.quickEmojis,
                                        onTapImage: {
                                            store.openImagePreview(url: message.content)
                                        },
                                        onTapVideo: {
                                            if let resolved = message.resolvedMediaUrl,
                                               let url = URL(string: resolved) {
                                                activeVideoURL = url
                                            }
                                        },
                                        onRetry: {
                                            store.retryMessage(clientMessageId: message.clientMessageId)
                                        },
                                        onCancelUpload: {
                                            store.cancelMediaUpload(clientMessageId: message.clientMessageId)
                                        },
                                        onOpenActions: {
                                            store.openMessageActions(messageId: message.id)
                                        },
                                        onReply: {
                                            store.startReply(messageId: message.id)
                                            isComposerFocused = true
                                        },
                                        onEdit: {
                                            store.startEdit(messageId: message.id)
                                            isComposerFocused = true
                                        },
                                        onDelete: {
                                            store.deleteMessage(messageId: message.id)
                                        },
                                        onCopy: {
                                            store.copyMessage(message)
                                        },
                                        onToggleReaction: { emoji in
                                            store.toggleReaction(messageId: message.id, emoji: emoji)
                                        },
                                        onTapReplyQuote: { targetId in
                                            store.jumpToMessage(messageId: targetId)
                                        }
                                    )
                                }
                                .id(message.id)
                                .padding(.top, message.sameClusterAsOlder ? 0 : 6)
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                    }
                    .onTapGesture {
                        isComposerFocused = false
                        if state.selectedMessage != nil {
                            store.dismissMessageActions()
                        }
                    }
                    .onAppear {
                        if let lastId = state.messages.last?.id {
                            proxy.scrollTo(lastId, anchor: .bottom)
                        }
                    }
                    .onChange(of: state.messages.last?.id) { _, lastId in
                        if let lastId, isNearBottom {
                            withAnimation(.easeOut(duration: 0.2)) {
                                proxy.scrollTo(lastId, anchor: .bottom)
                            }
                        }
                    }
                    .onChange(of: store.scrollToMessageId) { _, targetId in
                        if let targetId {
                            withAnimation(.easeInOut(duration: 0.25)) {
                                proxy.scrollTo(targetId, anchor: .center)
                            }
                            store.scrollToMessageId = nil
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func composerSection(state: IosConversationSnapshot) -> some View {
        VStack(spacing: 6) {
            if state.isEditing || state.replyingToName != nil {
                HStack(spacing: 8) {
                    RoundedRectangle(cornerRadius: 2)
                        .fill(Color.accentColor)
                        .frame(width: 3, height: 32)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(state.isEditing ? state.strings.editingMessageLabel : (state.replyingToName ?? ""))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(Color.accentColor)
                        Text(state.isEditing ? (state.editingContent ?? "") : (state.replyingToPreview ?? ""))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button {
                        if state.isEditing {
                            store.cancelEdit()
                        } else {
                            store.cancelReply()
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.top, 8)
            }

            HStack(alignment: .bottom, spacing: 8) {
                Button {
                    store.attachMedia()
                } label: {
                    Image(systemName: "plus.circle.fill")
                        .font(.system(size: 28))
                        .foregroundStyle(Color.accentColor)
                }
                .accessibilityLabel(state.strings.attachMediaLabel)
                .padding(.bottom, 4)

                TextField(state.strings.messagePlaceholder, text: store.messageTextBinding, axis: .vertical)
                    .lineLimit(1...5)
                    .focused($isComposerFocused)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(
                        RoundedRectangle(cornerRadius: 20)
                            .fill(Color(.secondarySystemBackground))
                    )
                    .submitLabel(.send)
                    .onSubmit {
                        if state.canSend {
                            store.sendMessage()
                        }
                    }

                Button {
                    store.sendMessage()
                } label: {
                    Image(systemName: state.isEditing ? "checkmark.circle.fill" : "arrow.up.circle.fill")
                        .font(.system(size: 32))
                        .foregroundStyle(state.canSend ? Color.accentColor : Color.secondary.opacity(0.45))
                }
                .disabled(!state.canSend)
                .accessibilityLabel(state.isEditing ? state.strings.saveEditLabel : state.strings.sendLabel)
                .padding(.bottom, 2)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
        }
        .background(.bar)
    }
}

private struct MessageBubbleRowView: View {
    let message: IosChatMessageItem
    let strings: IosChatStrings
    let quickEmojis: [String]
    let onTapImage: () -> Void
    let onTapVideo: () -> Void
    let onRetry: () -> Void
    let onCancelUpload: () -> Void
    let onOpenActions: () -> Void
    let onReply: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onCopy: () -> Void
    let onToggleReaction: (String) -> Void
    let onTapReplyQuote: (String) -> Void

    @State private var dragOffsetX: CGFloat = 0

    var body: some View {
        HStack {
            if message.isFromMe {
                Spacer(minLength: 56)
            }

            VStack(alignment: message.isFromMe ? .trailing : .leading, spacing: 4) {
                if let sender = message.senderName, !sender.isEmpty {
                    Text(sender)
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(Color.accentColor)
                        .padding(.horizontal, 6)
                }

                bubbleCard
                    .offset(x: dragOffsetX)
                    .gesture(
                        message.canInteract ?
                        DragGesture(minimumDistance: 16)
                            .onChanged { value in
                                if value.translation.width > 0 && abs(value.translation.width) > abs(value.translation.height) {
                                    dragOffsetX = min(value.translation.width * 0.5, 52)
                                }
                            }
                            .onEnded { value in
                                let shouldReply = value.translation.width >= 56
                                withAnimation(.spring(response: 0.25, dampingFraction: 0.7)) {
                                    dragOffsetX = 0
                                }
                                if shouldReply {
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                    onReply()
                                }
                            } : nil
                    )

                if !message.isDeleted && !message.reactions.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(message.reactions, id: \.emoji) { reaction in
                            Button {
                                onToggleReaction(reaction.emoji)
                            } label: {
                                HStack(spacing: 3) {
                                    Text(reaction.emoji)
                                        .font(.caption)
                                    if reaction.count > 1 {
                                        Text("\(reaction.count)")
                                            .font(.caption2.weight(.semibold))
                                    }
                                }
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(
                                    Capsule()
                                        .fill(reaction.isMine ? Color.accentColor.opacity(0.2) : Color(.secondarySystemBackground))
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }

            if !message.isFromMe {
                Spacer(minLength: 56)
            }
        }
    }

    @ViewBuilder
    private var bubbleCard: some View {
        let bubbleBg: Color = if message.isHighlighted {
            Color.accentColor.opacity(0.25)
        } else if message.isFromMe {
            Color.accentColor
        } else {
            Color(.secondarySystemBackground)
        }

        let foreground: Color = (message.isFromMe && !message.isHighlighted) ? .white : .primary

        VStack(alignment: message.isFromMe ? .trailing : .leading, spacing: 5) {
            if !message.isDeleted, let quote = message.replyQuote {
                Button {
                    onTapReplyQuote(quote.messageId)
                } label: {
                    HStack(spacing: 6) {
                        Rectangle()
                            .fill(message.isFromMe ? Color.white.opacity(0.85) : Color.accentColor)
                            .frame(width: 3)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(quote.senderName)
                                .font(.caption2.weight(.bold))
                            Text(quote.previewText)
                                .font(.caption2)
                                .lineLimit(2)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(6)
                    .background(RoundedRectangle(cornerRadius: 8).fill(Color.black.opacity(0.08)))
                }
                .buttonStyle(.plain)
            }

            if message.isDeleted {
                Label(strings.messageDeletedLabel, systemImage: "nosign")
                    .font(.subheadline.italic())
                    .foregroundStyle(foreground.opacity(0.8))
            } else if message.isImage {
                ZStack {
                    ChatMediaImageView(urlString: message.resolvedMediaUrl ?? message.content, contentMode: .fill) {
                        Image(systemName: "photo")
                            .font(.title)
                    }
                    .frame(width: 220, height: 220)
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                    if message.isSending {
                        Color.black.opacity(0.35)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        HStack(spacing: 10) {
                            ProgressView()
                                .tint(.white)
                            Button(action: onCancelUpload) {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white)
                            }
                            .accessibilityLabel(strings.cancelUploadLabel)
                        }
                    }
                }
                .onTapGesture {
                    if message.isFailed { onRetry() } else if !message.isSending { onTapImage() }
                }
            } else if message.isVideo {
                ZStack {
                    RoundedRectangle(cornerRadius: 12)
                        .fill(Color.black.opacity(0.75))
                        .frame(width: 220, height: 150)

                    if message.isSending {
                        HStack(spacing: 10) {
                            ProgressView()
                                .tint(.white)
                            Button(action: onCancelUpload) {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white)
                            }
                        }
                    } else {
                        VStack(spacing: 6) {
                            Image(systemName: "play.circle.fill")
                                .font(.system(size: 40))
                                .foregroundStyle(.white)
                            Text(strings.openVideoLabel)
                                .font(.caption)
                                .foregroundStyle(.white.opacity(0.85))
                        }
                    }
                }
                .onTapGesture {
                    if message.isFailed { onRetry() } else if !message.isSending { onTapVideo() }
                }
            } else if message.isAudio || message.isFile {
                Label(
                    message.isAudio ? strings.mediaAudioLabel : strings.mediaFileLabel,
                    systemImage: message.isAudio ? "waveform" : "doc.fill"
                )
                .font(.subheadline)
            } else {
                Text(message.content)
                    .font(.body)
            }

            // Metadata footer
            HStack(spacing: 4) {
                if message.isEdited && !message.isDeleted {
                    Text(strings.editedLabel)
                        .font(.caption2)
                        .foregroundStyle(foreground.opacity(0.75))
                }
                if message.isFailed {
                    Button(strings.failedTapRetryLabel, action: onRetry)
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.red)
                } else if message.isSending {
                    Text(strings.sendingLabel)
                        .font(.caption2)
                        .foregroundStyle(foreground.opacity(0.75))
                } else if !message.timeLabel.isEmpty {
                    Text(message.timeLabel)
                        .font(.caption2)
                        .foregroundStyle(foreground.opacity(0.75))
                    if message.isSeen {
                        Text("• \(strings.seenLabel)")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(foreground.opacity(0.9))
                    }
                }
            }
        }
        .foregroundStyle(foreground)
        .padding(.horizontal, (message.isImage || message.isVideo) ? 6 : 12)
        .padding(.vertical, (message.isImage || message.isVideo) ? 6 : 8)
        .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(bubbleBg))
        .onTapGesture {
            if message.isFailed { onRetry() }
        }
        .onLongPressGesture(minimumDuration: 0.35) {
            if message.canInteract {
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                onOpenActions()
            }
        }
        .contextMenu {
            if message.canInteract {
                Section {
                    ForEach(quickEmojis, id: \.self) { emoji in
                        Button(emoji) {
                            onToggleReaction(emoji)
                        }
                    }
                }
                Button {
                    onReply()
                } label: {
                    Label(strings.replyLabel, systemImage: "arrowshape.turn.up.left")
                }
                if message.canCopy {
                    Button {
                        onCopy()
                    } label: {
                        Label(strings.copyLabel, systemImage: "doc.on.doc")
                    }
                }
                if message.canEdit {
                    Button {
                        onEdit()
                    } label: {
                        Label(strings.editLabel, systemImage: "pencil")
                    }
                }
                if message.canDelete {
                    Button(role: .destructive) {
                        onDelete()
                    } label: {
                        Label(strings.deleteLabel, systemImage: "trash")
                    }
                }
            }
        }
    }
}
