import SwiftUI

struct FilterPanel: View {
    @ObservedObject var session: EditSession
    @State private var category: PresetCategory? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    NZChip(title: L("cat.all"), selected: category == nil) { category = nil }
                    ForEach(Presets.categories, id: \.self) { c in
                        NZChip(title: c.title, selected: category == c) { category = c }
                    }
                }
            }
            FilterStrip(session: session, presets: Presets.presets(in: category))
            session.slider(L("filters.intensity"), \.filterIntensity, 0...1, neutral: 1)
        }
    }
}
