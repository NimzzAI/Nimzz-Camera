import SwiftUI

struct ColorPanel: View {
    @ObservedObject var session: EditSession
    @State private var mixerRow = 0

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Group {
            session.slider(L("color.temperature"), \.color.temperature, -1...1, format: formatSigned)
            session.slider(L("color.tint"), \.color.tint, -1...1, format: formatSigned)
            session.slider(L("color.saturation"), \.color.saturation, -1...1, format: formatSigned)
            session.slider(L("color.vibrance"), \.color.vibrance, -1...1, format: formatSigned)

            }
            Group {
            NZSectionTitle(title: L("color.mixer"))
            NZSegmented(items: [L("color.out_red"), L("color.out_green"), L("color.out_blue")], selection: $mixerRow)
            session.slider(L("color.in_red"), \EditRecipe.color.mixer[mixerRow * 3], -1...2, neutral: mixerRow == 0 ? 1 : 0)
            session.slider(L("color.in_green"), \EditRecipe.color.mixer[mixerRow * 3 + 1], -1...2, neutral: mixerRow == 1 ? 1 : 0)
            session.slider(L("color.in_blue"), \EditRecipe.color.mixer[mixerRow * 3 + 2], -1...2, neutral: mixerRow == 2 ? 1 : 0)

            }
            Group {
            NZSectionTitle(title: L("color.balance"))
            HStack(alignment: .top) {
                Spacer()
                ColorWheelView(title: L("color.wheel_shadows"),
                               hue: session.binding(\.color.shadowsWheel.hue),
                               strength: session.binding(\.color.shadowsWheel.strength),
                               onEditingChanged: { session.editing($0) })
                Spacer()
                ColorWheelView(title: L("color.wheel_mids"),
                               hue: session.binding(\.color.midsWheel.hue),
                               strength: session.binding(\.color.midsWheel.strength),
                               onEditingChanged: { session.editing($0) })
                Spacer()
                ColorWheelView(title: L("color.wheel_highs"),
                               hue: session.binding(\.color.highsWheel.hue),
                               strength: session.binding(\.color.highsWheel.strength),
                               onEditingChanged: { session.editing($0) })
                Spacer()
            }

            }
            Group {
            NZSectionTitle(title: L("color.split"))
            session.slider(L("color.split_shadow_hue"), \.color.splitShadowHue, 0...360, neutral: 220, format: { String(Int($0.rounded())) })
            session.slider(L("color.split_shadow_amount"), \.color.splitShadowStrength, 0...1)
            session.slider(L("color.split_high_hue"), \.color.splitHighHue, 0...360, neutral: 40, format: { String(Int($0.rounded())) })
            session.slider(L("color.split_high_amount"), \.color.splitHighStrength, 0...1)
            }
        }
    }
}
