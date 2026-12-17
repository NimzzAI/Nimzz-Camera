import SwiftUI
import AVKit
import Photos

struct VideoViewer: View {
    let asset: PHAsset
    @State private var player: AVPlayer? = nil

    var body: some View {
        ZStack {
            Color.black
            if let player = player {
                VideoPlayer(player: player)
            } else {
                ProgressView().tint(Theme.paper)
            }
        }
        .onAppear {
            PhotoLibraryService.shared.requestPlayerItem(for: asset) { item in
                guard let item = item else { return }
                let p = AVPlayer(playerItem: item)
                player = p
                p.play()
            }
        }
        .onDisappear {
            player?.pause()
        }
    }
}
