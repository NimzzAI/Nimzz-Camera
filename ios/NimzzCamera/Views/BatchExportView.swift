import SwiftUI
import Photos

struct BatchExportView: View {
    let assets: [PHAsset]

    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = RecipeStore.shared
    @State private var options = ExportOptions.fromDefaults()
    @State private var useSaved = false
    @State private var savedID: String? = nil
    @State private var running = false
    @State private var done = 0
    @State private var finishedCount: Int? = nil

    var body: some View {
        ZStack {
            Theme.chassis.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Text(LF("batch.title", assets.count))
                            .font(NZFont.semibold(20))
                            .foregroundColor(Theme.paper)
                        Spacer()
                        NZIconButton(icon: "xmark", size: 16) { dismiss() }
                    }
                    NZSectionTitle(title: L("batch.edits"))
                    NZSegmented(items: [L("batch.own"), L("batch.saved")],
                                selection: Binding<Int>(get: { useSaved ? 1 : 0 }, set: { useSaved = ($0 == 1) }))
                    if useSaved {
                        savedList
                    }
                    ExportOptionsForm(options: $options)
                    if running || finishedCount != nil {
                        progressView
                    }
                    NZPrimaryButton(title: L("batch.start"), icon: "download", action: start)
                        .opacity(canStart ? 1 : 0.4)
                        .disabled(!canStart)
                }
                .padding(20)
            }
        }
        .preferredColorScheme(.dark)
    }

    private var canStart: Bool {
        if running { return false }
        if useSaved && savedID == nil { return false }
        return true
    }

    @ViewBuilder
    private var savedList: some View {
        if store.recipes.isEmpty {
            Text(L("recipe.empty"))
                .font(NZFont.regular(12))
                .foregroundColor(Theme.silver)
        } else {
            ForEach(store.recipes) { item in
                Button(action: { savedID = item.id }) {
                    HStack {
                        Text(item.name)
                            .font(NZFont.medium(14))
                            .foregroundColor(Theme.paper)
                        Spacer()
                        if savedID == item.id {
                            FAIcon("circle-check", size: 16, color: Theme.level)
                        }
                    }
                    .padding(12)
                    .background(RoundedRectangle(cornerRadius: 10).fill(Theme.surface))
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var progressView: some View {
        VStack(alignment: .leading, spacing: 6) {
            ProgressView(value: Double(done), total: Double(max(assets.count, 1)))
                .tint(Theme.paper)
            if let count = finishedCount {
                Text(LF("batch.finished", count, assets.count))
                    .font(NZFont.medium(13))
                    .foregroundColor(Theme.level)
            } else {
                Text(LF("batch.progress", done, assets.count))
                    .font(NZFont.mono(12))
                    .foregroundColor(Theme.silver)
            }
        }
    }

    private func start() {
        running = true
        done = 0
        finishedCount = nil
        var chosen: EditRecipe? = nil
        if useSaved, let id = savedID, let saved = store.find(id) { chosen = saved.recipe }
        let fixed = chosen
        ExportService.shared.runBatch(
            assets: assets,
            recipeFor: { asset in
                if let f = fixed { return f }
                return EditStore.shared.load(asset.localIdentifier) ?? EditRecipe()
            },
            options: options,
            progress: { count in
                DispatchQueue.main.async { done = count }
            },
            completion: { saved in
                DispatchQueue.main.async {
                    running = false
                    finishedCount = saved
                }
            }
        )
    }
}
