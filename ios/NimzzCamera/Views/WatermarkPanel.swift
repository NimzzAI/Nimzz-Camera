import SwiftUI

struct WatermarkPanel: View {
    @ObservedObject var session: EditSession
    @State private var section = 0

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            NZSegmented(items: [L("wm.title"), L("wm.double"), L("wm.half")], selection: $section)
            if section == 0 {
                WatermarkTextSection(session: session)
            } else {
                CombinePanel(session: session, half: section == 2)
            }
        }
    }
}

struct WatermarkTextSection: View {
    @ObservedObject var session: EditSession

    private let swatches: [RGBAColor] = [
        RGBAColor(r: 1, g: 1, b: 1, a: 1),
        RGBAColor(r: 0, g: 0, b: 0, a: 1),
        RGBAColor(r: 1, g: 0.69, b: 0.13, a: 1),
        RGBAColor(r: 0.9, g: 0.22, b: 0.18, a: 1),
        RGBAColor(r: 0.34, g: 0.66, b: 0.85, a: 1),
        RGBAColor(r: 0.37, g: 0.83, b: 0.55, a: 1)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            NZToggleRow(title: L("wm.enable"), isOn: session.discrete(\.watermark.enabled))
            TextField(L("wm.text_placeholder"), text: session.binding(\.watermark.text))
                .font(NZFont.regular(15))
                .foregroundColor(Theme.paper)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 8).fill(Theme.surface))
            NZToggleRow(title: L("wm.logo"), isOn: session.discrete(\.watermark.showLogo))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(WatermarkFont.allCases, id: \.self) { f in
                        NZChip(title: f.title, selected: session.recipe.watermark.font == f) {
                            session.apply { $0.watermark.font = f }
                        }
                    }
                }
            }
            session.slider(L("wm.size"), \.watermark.size, 0.015...0.1, neutral: 0.035, format: { String(Int(($0 * 1000).rounded())) })
            session.slider(L("wm.opacity"), \.watermark.opacity, 0.1...1, neutral: 0.85)
            HStack(spacing: 10) {
                ForEach(0..<swatches.count, id: \.self) { i in
                    let c = swatches[i]
                    Button(action: { session.apply { $0.watermark.color = c } }) {
                        Circle()
                            .fill(Color(.sRGB, red: c.r, green: c.g, blue: c.b, opacity: 1))
                            .frame(width: 28, height: 28)
                            .overlay(Circle().stroke(session.recipe.watermark.color == c ? Theme.amber : Theme.hairline,
                                                     lineWidth: session.recipe.watermark.color == c ? 2.5 : 1))
                    }
                    .buttonStyle(.plain)
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(WatermarkPosition.allCases, id: \.self) { p in
                        NZChip(title: p.title, selected: session.recipe.watermark.position == p) {
                            session.apply { $0.watermark.position = p }
                        }
                    }
                }
            }
            Text(L("wm.drag_hint"))
                .font(NZFont.regular(11))
                .foregroundColor(Theme.muted)
        }
    }
}
