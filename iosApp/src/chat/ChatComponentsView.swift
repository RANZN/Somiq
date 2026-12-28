import SwiftUI
import UIKit
import AVKit

struct ChatAvatarView: View {
    let imageUrl: String?
    let initial: String
    let isGroup: Bool
    var size: CGFloat = 48

    var body: some View {
        ZStack {
            Circle()
                .fill(Color.accentColor.opacity(0.16))

            if let imageUrl, !imageUrl.isEmpty {
                ChatMediaImageView(urlString: imageUrl, contentMode: .fill) {
                    fallbackView
                }
            } else {
                fallbackView
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
    }

    @ViewBuilder
    private var fallbackView: some View {
        if isGroup {
            Image(systemName: "person.2.fill")
                .font(.system(size: size * 0.42, weight: .semibold))
                .foregroundStyle(Color.accentColor)
        } else {
            Text(initial)
                .font(.system(size: size * 0.4, weight: .bold))
                .foregroundStyle(Color.accentColor)
        }
    }
}

struct ChatMediaImageView<Fallback: View>: View {
    let urlString: String
    var contentMode: ContentMode = .fill
    @ViewBuilder let fallback: () -> Fallback

    var body: some View {
        if let localImage = loadLocalImage(urlString: urlString) {
            Image(uiImage: localImage)
                .resizable()
                .aspectRatio(contentMode: contentMode)
        } else if let remoteURL = URL(string: urlString), urlString.hasPrefix("http") {
            AsyncImage(url: remoteURL) { phase in
                switch phase {
                case .success(let image):
                    image
                        .resizable()
                        .aspectRatio(contentMode: contentMode)
                case .empty:
                    ProgressView()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                case .failure:
                    fallback()
                @unknown default:
                    fallback()
                }
            }
        } else {
            fallback()
        }
    }

    private func loadLocalImage(urlString: String) -> UIImage? {
        if urlString.hasPrefix("file://"), let url = URL(string: urlString) {
            return UIImage(contentsOfFile: url.path)
        }
        if urlString.hasPrefix("/") && FileManager.default.fileExists(atPath: urlString) {
            return UIImage(contentsOfFile: urlString)
        }
        return nil
    }
}

struct ChatFullscreenImageSheet: View {
    let urlString: String
    let closeLabel: String
    let onClose: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.ignoresSafeArea()

            ChatMediaImageView(urlString: urlString, contentMode: .fit) {
                Image(systemName: "photo")
                    .font(.largeTitle)
                    .foregroundStyle(.white.opacity(0.7))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .onTapGesture(perform: onClose)

            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill")
                    .font(.system(size: 30))
                    .foregroundStyle(.white, Color.black.opacity(0.55))
                    .padding(16)
            }
            .accessibilityLabel(closeLabel)
        }
    }
}

struct ChatVideoPlayerSheet: View {
    let url: URL
    let onClose: () -> Void

    @State private var player: AVPlayer?

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.ignoresSafeArea()
            if let player {
                VideoPlayer(player: player)
                    .ignoresSafeArea()
            } else {
                ProgressView()
            }

            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill")
                    .font(.system(size: 30))
                    .foregroundStyle(.white, Color.black.opacity(0.55))
                    .padding(16)
            }
        }
        .onAppear {
            let avPlayer = AVPlayer(url: url)
            player = avPlayer
            avPlayer.play()
        }
        .onDisappear {
            player?.pause()
            player = nil
        }
    }
}
