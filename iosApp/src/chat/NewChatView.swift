import SwiftUI
import KotlinModules

struct NewChatView: View {
    @StateObject private var store: NewChatStore

    init(bridge: IosNewChatBridge) {
        _store = StateObject(wrappedValue: NewChatStore(bridge: bridge))
    }

    var body: some View {
        Group {
            if let state = store.snapshot {
                VStack(spacing: 0) {
                    topBar(state: state)

                    if state.isCreating {
                        ProgressView()
                            .progressViewStyle(.linear)
                    }

                    if state.isGroupMode {
                        TextField(state.strings.groupNamePlaceholder, text: store.groupTitleBinding)
                            .textFieldStyle(.roundedBorder)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 6)

                        if !state.selectedUsers.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(state.selectedUsers, id: \.id) { user in
                                        Button {
                                            store.removeSelectedUser(userId: user.id)
                                        } label: {
                                            HStack(spacing: 4) {
                                                Text(user.name)
                                                    .font(.subheadline)
                                                Image(systemName: "xmark.circle.fill")
                                                    .font(.caption)
                                            }
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(Capsule().fill(Color.accentColor.opacity(0.15)))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                                .padding(.horizontal, 16)
                                .padding(.vertical, 4)
                            }
                        }
                    }

                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .foregroundStyle(.secondary)
                        TextField(state.strings.searchUsersPlaceholder, text: store.queryBinding)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(RoundedRectangle(cornerRadius: 14).fill(Color(.secondarySystemBackground)))
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)

                    Divider()

                    resultsContent(state: state)
                }
                .background(Color(.systemBackground))
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }

    @ViewBuilder
    private func topBar(state: IosNewChatSnapshot) -> some View {
        HStack {
            Button {
                store.navigateBack()
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 18, weight: .semibold))
                    .padding(6)
            }
            .accessibilityLabel(state.strings.backLabel)

            Text(state.isGroupMode ? state.strings.newGroupTitle : state.strings.newChatTitle)
                .font(.headline)

            Spacer()

            if state.isGroupMode {
                Button(state.strings.createGroupLabel) {
                    store.createGroup()
                }
                .buttonStyle(.borderedProminent)
                .disabled(!state.canCreateGroup)
            } else {
                Button {
                    store.toggleGroupMode()
                } label: {
                    Label(state.strings.newGroupTitle, systemImage: "person.2.badge.plus")
                        .font(.subheadline.weight(.medium))
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(.bar)
    }

    @ViewBuilder
    private func resultsContent(state: IosNewChatSnapshot) -> some View {
        if state.isSearching {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let errorText = state.errorText, !errorText.isEmpty {
            VStack(spacing: 8) {
                Text(errorText)
                    .font(.body)
                    .foregroundStyle(.red)
                Button(state.strings.tapToRetryLabel) {
                    store.retrySearch()
                }
                .buttonStyle(.bordered)
            }
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && state.displayedUsers.isEmpty {
            Text(state.strings.searchUsersPrompt)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.displayedUsers.isEmpty {
            Text(state.strings.noUsersFoundLabel)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            List(state.displayedUsers, id: \.id) { user in
                Button {
                    store.clickUser(id: user.id)
                } label: {
                    HStack(spacing: 12) {
                        ChatAvatarView(
                            imageUrl: user.avatarUrl,
                            initial: user.initial,
                            isGroup: false,
                            size: 44
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text(user.name)
                                .font(.body.weight(.semibold))
                                .lineLimit(1)
                            if let handle = user.usernameHandle {
                                Text(handle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                        }
                        Spacer()
                        if state.isGroupMode {
                            Image(systemName: user.isSelected ? "checkmark.circle.fill" : "circle")
                                .font(.title3)
                                .foregroundStyle(user.isSelected ? Color.accentColor : Color.secondary)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .listStyle(.plain)
        }
    }
}
