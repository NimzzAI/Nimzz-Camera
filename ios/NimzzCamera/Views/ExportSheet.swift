import SwiftUI
import Photos

struct ExportSheet: View {
    let asset: PHAsset
    let recipe: EditRecipe

    @Environment(\.dismiss) private var dismiss
    @State private var options = ExportOptions.fromDefaults()
    @State private var busy = false
    @State private var message: String? = nil
    @State private var shareItem: ShareItem? = nil

    var body: some View {
        ZStack {
            Theme.chassis.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(L("export.title"))
                        .font(NZFont.semibold(20))
                        .foregroundColor(Theme.paper)
                    Spacer()
                    NZIconButton(icon: "xmark", size: 16) { dismiss() }
                }
                ExportOptionsForm(options: $options)
                if let message = message {
                    Text(message)
                        .font(NZFont.medium(13))
                        .foregroundColor(Theme.silver)
                }
                HStack(spacing: 10) {
                    NZPrimaryButton(title: L("export.share"), icon: "arrow-up-from-bracket", filled: false, action: share)
                    NZPrimaryButton(title: L("export.save"), icon: "download", action: save)
                }
                .opacity(busy ? 0.4 : 1)
                .disabled(busy)
                if busy {
                    ProgressView().tint(Theme.paper).frame(maxWidth: .infinity)
                }
                Spacer()
            }
            .padding(20)
        }
        .preferredColorScheme(.dark)
        .sheet(item: $shareItem) { item in
            ShareSheet(items: item.items)
        }
    }

    private func save() {
        busy = true
        message = nil
        ExportService.shared.saveToPhotos(asset: asset, recipe: recipe, options: options) { ok in
            busy = false
            message = ok ? L("export.saved") : L("export.failed")
        }
    }

    private func share() {
        busy = true
        message = nil
        ExportService.shared.writeTemporary(asset: asset, recipe: recipe, options: options) { url in
            busy = false
            if let url = url {
                shareItem = ShareItem(items: [url])
            } else {
                message = L("export.failed")
            }
        }
    }
}
