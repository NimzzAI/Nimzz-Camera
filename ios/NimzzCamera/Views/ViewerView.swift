import SwiftUI
import Photos

struct ViewerView: View {
    let asset: PHAsset
    let onEdit: (PHAsset) -> Void
    let onClose: () -> Void

    @State private var image: UIImage? = nil
    @State private var shareItem: ShareItem? = nil
    @State private var busy = false
    @State private var message: String? = nil

    var body: some View {
        ZStack {
            Theme.shutterBlack.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack {
                    NZIconButton(icon: "xmark", size: 18, action: onClose)
                    Spacer()
                    Text(titleText)
                        .font(NZFont.mono(12))
                        .foregroundColor(Theme.muted)
                    Spacer()
                    Color.clear.frame(width: 44, height: 44)
                }
                .padding(.horizontal, 8)
                mediaArea
                HStack(spacing: 10) {
                    actionButton(icon: "arrow-up-from-bracket", title: L("viewer.share"), action: share)
                    if asset.mediaType == .image {
                        actionButton(icon: "pen-to-square", title: L("viewer.edit")) { onEdit(asset) }
                    }
                    actionButton(icon: "trash", title: L("viewer.delete"), tint: Theme.record, action: delete)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Theme.chassis)
            }
            if busy {
                ProgressView().tint(Theme.paper)
            }
            if let message = message {
                VStack {
                    Spacer()
                    NZToast(message: message).padding(.bottom, 90)
                }
            }
        }
        .onAppear { loadImage() }
        .sheet(item: $shareItem) { item in
            ShareSheet(items: item.items)
        }
    }

    @ViewBuilder
    private var mediaArea: some View {
        if asset.mediaType == .video {
            VideoViewer(asset: asset)
        } else if let image = image {
            Image(uiImage: image)
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ProgressView().tint(Theme.paper).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    private var titleText: String {
        guard let d = asset.creationDate else { return "" }
        let f = DateFormatter()
        f.dateStyle = .medium
        f.timeStyle = .short
        return f.string(from: d)
    }

    private func actionButton(icon: String, title: String, tint: Color = Theme.paper, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 5) {
                FAIcon(icon, size: 18, color: tint)
                Text(title)
                    .font(NZFont.medium(11))
                    .foregroundColor(tint)
            }
            .frame(maxWidth: .infinity, minHeight: 48)
        }
        .buttonStyle(.plain)
    }

    private func loadImage() {
        if asset.mediaType != .image { return }
        PhotoLibraryService.shared.loadPreviewCGImage(asset: asset, maxSide: 2400) { cg in
            if let cg = cg { image = UIImage(cgImage: cg) }
        }
    }

    private func share() {
        busy = true
        PhotoLibraryService.shared.shareFile(for: asset) { url in
            busy = false
            if let url = url {
                shareItem = ShareItem(items: [url])
            } else {
                flash(L("viewer.share_failed"))
            }
        }
    }

    private func delete() {
        PhotoLibraryService.shared.delete([asset]) { ok in
            if ok {
                EditStore.shared.remove(asset.localIdentifier)
                onClose()
            }
        }
    }

    private func flash(_ text: String) {
        message = text
        DispatchQueue.main.asyncAfter(deadline: .now() + 2) { message = nil }
    }
}
