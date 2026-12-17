import SwiftUI

struct HSLPanel: View {
    @ObservedObject var session: EditSession
    @State private var band = 0

    private let swatches: [Color] = [
        Color(hex: 0xE5392F), Color(hex: 0xF08A24), Color(hex: 0xF2D230), Color(hex: 0x4CB65A),
        Color(hex: 0x3CC8C8), Color(hex: 0x3F6FE0), Color(hex: 0x8A4FD0), Color(hex: 0xD04FA8)
    ]

    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                ForEach(0..<8, id: \.self) { i in
                    Button(action: { band = i }) {
                        Circle()
                            .fill(swatches[i])
                            .frame(width: 28, height: 28)
                            .overlay(Circle().stroke(band == i ? Theme.paper : Theme.hairline, lineWidth: band == i ? 2.5 : 1))
                            .overlay(changedDot(i))
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(maxWidth: .infinity)
            Text(bandName)
                .font(NZFont.medium(12))
                .foregroundColor(Theme.silver)
            session.slider(L("hsl.hue"), \EditRecipe.hsl.bands[band].hue, -1...1, format: formatSigned)
            session.slider(L("hsl.saturation"), \EditRecipe.hsl.bands[band].sat, -1...1, format: formatSigned)
            session.slider(L("hsl.luminance"), \EditRecipe.hsl.bands[band].lum, -1...1, format: formatSigned)
        }
    }

    @ViewBuilder
    private func changedDot(_ i: Int) -> some View {
        let b = session.recipe.hsl.bands[i]
        if b.hue != 0 || b.sat != 0 || b.lum != 0 {
            Circle().fill(Theme.amber).frame(width: 7, height: 7)
        }
    }

    private var bandName: String {
        switch band {
        case 0: return L("hsl.red")
        case 1: return L("hsl.orange")
        case 2: return L("hsl.yellow")
        case 3: return L("hsl.green")
        case 4: return L("hsl.aqua")
        case 5: return L("hsl.blue")
        case 6: return L("hsl.purple")
        default: return L("hsl.magenta")
        }
    }
}
