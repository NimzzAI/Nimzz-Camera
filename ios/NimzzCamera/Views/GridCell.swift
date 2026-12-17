import SwiftUI
import Photos

struct GridCell: View {
    let asset: PHAsset
    let selecting: Bool
    let selected: Bool
    let edited: Bool

    @State private var image: UIImage? = nil
    @State private var requestID: PHImageRequestID = PHInvalidImageRequestID

    var body: some View {
        Color.clear
            .aspectRatio(1, contentMode: .fit)
            .overlay(
                ZStack {
                    Theme.surface
                    if let image = image {
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFill()
                    }
                }
            )
            .clipped()
            .overlay(alignment: .bottomLeading) {
                if asset.mediaType == .video {
                    HStack(spacing: 4) {
                        FAIcon("play", size: 9)
                        Text(durationText)
                            .font(NZFont.mono(10))
                            .foregroundColor(Theme.paper)
                    }
                    .padding(.horizontal, 6)
                    .padding(.vertical, 3)
                    .background(Capsule().fill(Color.black.opacity(0.6)))
                    .padding(5)
                }
            }
            .overlay(alignment: .topLeading) {
                if edited && asset.mediaType == .image {
                    FAIcon("sliders", size: 11, color: Theme.amber)
                        .padding(6)
                        .shadow(color: .black, radius: 2)
                }
            }
            .overlay(alignment: .topTrailing) {
                if selecting {
                    ZStack {
                        Circle().fill(selected ? Theme.paper : Color.black.opacity(0.45))
                        Circle().stroke(Theme.paper, lineWidth: 1.5)
                        if selected {
                            FAIcon("check", size: 11, color: Theme.shutterBlack)
                        }
                    }
                    .frame(width: 22, height: 22)
                    .padding(6)
                }
            }
            .overlay(
                Rectangle().stroke(Theme.paper, lineWidth: selected ? 2 : 0)
            )
            .onAppear { load() }
            .onChange(of: asset.localIdentifier) { _ in load() }
            .onDisappear {
                if requestID != PHInvalidImageRequestID {
                    PhotoLibraryService.shared.cancelThumbnail(requestID)
                    requestID = PHInvalidImageRequestID
                }
            }
    }

    private var durationText: String {
        let total = Int(asset.duration.rounded())
        return String(format: "%d:%02d", total / 60, total % 60)
    }

    private func load() {
        requestID = PhotoLibraryService.shared.requestThumbnail(for: asset, side: 320) { img in
            if let img = img { self.image = img }
        }
    }
}
