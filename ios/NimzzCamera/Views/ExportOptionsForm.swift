import SwiftUI

func indexBinding<T: Equatable>(_ all: [T], get: @escaping () -> T, set: @escaping (T) -> Void) -> Binding<Int> {
    return Binding<Int>(
        get: { all.firstIndex(of: get()) ?? 0 },
        set: { i in
            if i >= 0 && i < all.count { set(all[i]) }
        }
    )
}

struct ExportOptionsForm: View {
    @Binding var options: ExportOptions

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            NZSectionTitle(title: L("export.format"))
            NZSegmented(items: ExportFormat.allCases.map { $0.title },
                        selection: indexBinding(ExportFormat.allCases, get: { options.format }, set: { options.format = $0 }))
            NZSlider(title: L("export.quality"), value: $options.quality, range: 0.5...1, neutral: 0.9)
            NZSectionTitle(title: L("export.max_side"))
            NZSegmented(items: ExportMaxSide.allCases.map { $0.title },
                        selection: indexBinding(ExportMaxSide.allCases, get: { options.maxSide }, set: { options.maxSide = $0 }))
            NZSectionTitle(title: L("export.color_space"))
            NZSegmented(items: ["Display P3", "sRGB"],
                        selection: Binding<Int>(get: { options.displayP3 ? 0 : 1 }, set: { options.displayP3 = ($0 == 0) }))
        }
    }
}
