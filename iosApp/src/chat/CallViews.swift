import SwiftUI
import KotlinModules

struct VoiceCallView: View {
    @StateObject private var store: VoiceCallStore
    @State private var isMuted = false
    @State private var isSpeakerOn = false

    init(bridge: IosVoiceCallBridge) {
        _store = StateObject(wrappedValue: VoiceCallStore(bridge: bridge))
    }

    var body: some View {
        Group {
            if let state = store.snapshot {
                VStack(spacing: 24) {
                    Spacer()

                    Image(systemName: "phone.circle.fill")
                        .font(.system(size: 86))
                        .foregroundStyle(Color.accentColor)

                    Text(state.otherUserName)
                        .font(.largeTitle.weight(.bold))

                    Text(state.strings.voiceCallLabel)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                    if state.isConnecting {
                        ProgressView()
                            .padding(.top, 8)
                    } else if state.isActive {
                        Text(state.strings.callInProgressLabel)
                            .font(.headline)
                            .foregroundStyle(.green)
                    }

                    Spacer()

                    HStack(spacing: 28) {
                        Button {
                            isMuted.toggle()
                            store.muteToggle()
                        } label: {
                            Image(systemName: isMuted ? "mic.slash.fill" : "mic.fill")
                                .font(.title2)
                                .frame(width: 56, height: 56)
                                .background(Circle().fill(Color(.secondarySystemBackground)))
                        }
                        .accessibilityLabel(isMuted ? state.strings.unmuteLabel : state.strings.muteLabel)

                        if !state.isActive && !state.isConnecting {
                            Button {
                                store.startCall()
                            } label: {
                                Image(systemName: "phone.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white)
                                    .frame(width: 64, height: 64)
                                    .background(Circle().fill(Color.green))
                            }
                            .accessibilityLabel(state.strings.startCallLabel)
                        }

                        Button {
                            store.endCall()
                        } label: {
                            Image(systemName: "phone.down.fill")
                                .font(.title2)
                                .foregroundStyle(.white)
                                .frame(width: 64, height: 64)
                                .background(Circle().fill(Color.red))
                        }
                        .accessibilityLabel(state.strings.endCallLabel)

                        Button {
                            isSpeakerOn.toggle()
                            store.speakerToggle()
                        } label: {
                            Image(systemName: isSpeakerOn ? "speaker.wave.2.fill" : "speaker.fill")
                                .font(.title2)
                                .frame(width: 56, height: 56)
                                .background(Circle().fill(Color(.secondarySystemBackground)))
                        }
                    }
                    .padding(.bottom, 48)
                }
                .padding(24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(.systemBackground))
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }
}

struct VideoCallView: View {
    @StateObject private var store: VideoCallStore

    init(bridge: IosVideoCallBridge) {
        _store = StateObject(wrappedValue: VideoCallStore(bridge: bridge))
    }

    var body: some View {
        Group {
            if let state = store.snapshot {
                VStack(spacing: 24) {
                    Spacer()

                    Image(systemName: state.isCameraOn ? "video.circle.fill" : "video.slash.circle.fill")
                        .font(.system(size: 86))
                        .foregroundStyle(Color.accentColor)

                    Text(state.otherUserName)
                        .font(.largeTitle.weight(.bold))

                    Text(state.strings.videoCallLabel)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                    if state.isConnecting {
                        ProgressView()
                    } else if state.isActive {
                        Text(state.strings.videoCallInProgressLabel)
                            .font(.headline)
                            .foregroundStyle(.green)
                    }

                    Spacer()

                    HStack(spacing: 28) {
                        if state.isActive {
                            Button {
                                store.toggleCamera()
                            } label: {
                                Image(systemName: state.isCameraOn ? "video.fill" : "video.slash.fill")
                                    .font(.title2)
                                    .frame(width: 56, height: 56)
                                    .background(Circle().fill(Color(.secondarySystemBackground)))
                            }
                            .accessibilityLabel(state.isCameraOn ? state.strings.turnOffCameraLabel : state.strings.turnOnCameraLabel)

                            Button {
                                store.toggleMic()
                            } label: {
                                Image(systemName: state.isMicOn ? "mic.fill" : "mic.slash.fill")
                                    .font(.title2)
                                    .frame(width: 56, height: 56)
                                    .background(Circle().fill(Color(.secondarySystemBackground)))
                            }
                            .accessibilityLabel(state.isMicOn ? state.strings.muteLabel : state.strings.unmuteLabel)
                        }

                        if !state.isActive && !state.isConnecting {
                            Button {
                                store.startCall()
                            } label: {
                                Image(systemName: "phone.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white)
                                    .frame(width: 64, height: 64)
                                    .background(Circle().fill(Color.green))
                            }
                            .accessibilityLabel(state.strings.startCallLabel)
                        }

                        Button {
                            store.endCall()
                        } label: {
                            Image(systemName: "phone.down.fill")
                                .font(.title2)
                                .foregroundStyle(.white)
                                .frame(width: 64, height: 64)
                                .background(Circle().fill(Color.red))
                        }
                        .accessibilityLabel(state.strings.endCallLabel)
                    }
                    .padding(.bottom, 48)
                }
                .padding(24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(.systemBackground))
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }
}
