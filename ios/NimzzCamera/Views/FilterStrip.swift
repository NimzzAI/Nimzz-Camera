import SwiftUI

struct FilterStrip: View {
    @ObservedObject var session: EditSession
    let presets: [FilterPreset]

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            FilmRail {
                HStack(spacing: 6) {
                    ForEach(Array(presets.enumerated()), id: \.element.id) { index, preset in
                        cell(index: index, preset: preset)
                    }
                }
                .padding(.horizontal, 8)
            }
            .fixedSize(horizontal: true, vertical: false)
        }
        .clipShape(RoundedRectangle(cornerRadius: 6))
    }

    private func cell(index: Int, preset: FilterPreset) -> some View {
        let selected: Bool = session.recipe.filterID == preset.id
        return Button(action: {
            session.apply { $0.filterID = preset.id }
        }) {
            VStack(spacing: 3) {
                ZStack {
                    if let img = session.filterThumbs[preset.id] {
                        Image(uiImage: img)
                            .resizable()
                            .scaledToFill()
                    } else {
                        Image("SampleLandscape")
                            .resizable()
                            .scaledToFill()
                            .opacity(0.35)
                    }
                }
                .frame(width: 68, height: 68)
                .clipped()
                .overlay(Rectangle().stroke(selected ? Theme.paper : Color.clear, lineWidth: 2))
                HStack {
                    Text(String(index + 1))
                        .font(NZFont.mono(8))
                        .foregroundColor(Theme.amber.opacity(0.8))
                    Spacer()
                    Text(preset.shortCode)
                        .font(NZFont.mono(8))
                        .foregroundColor(selected ? Theme.paper : Theme.muted)
                }
                .frame(width: 68)
                Text(preset.name)
                    .font(NZFont.medium(10))
                    .foregroundColor(selected ? Theme.paper : Theme.silver)
                    .lineLimit(1)
                    .frame(width: 68)
            }
        }
        .buttonStyle(.plain)
    }
}
