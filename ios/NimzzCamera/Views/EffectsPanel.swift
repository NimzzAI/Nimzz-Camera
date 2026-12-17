import SwiftUI

struct EffectsPanel: View {
    @ObservedObject var session: EditSession

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Group {
            NZSectionTitle(title: L("fx.grain"))
            session.slider(L("fx.amount"), \.effects.grainAmount, 0...1)
            session.slider(L("fx.size"), \.effects.grainSize, 0.5...3, neutral: 1, format: formatDegrees)

            NZSectionTitle(title: L("fx.halation"))
            session.slider(L("fx.amount"), \.effects.halation, 0...1)
            session.slider(L("fx.radius"), \.effects.halationRadius, 0...1, neutral: 0.5)

            NZSectionTitle(title: L("fx.bloom"))
            session.slider(L("fx.amount"), \.effects.bloom, 0...1)

            }
            Group {
            NZSectionTitle(title: L("fx.leak"))
            session.slider(L("fx.amount"), \.effects.leakStrength, 0...1)
            session.slider(L("fx.position"), \.effects.leakPosition, 0...1, neutral: 0.5)
            session.slider(L("fx.warmth"), \.effects.leakWarmth, 0...1, neutral: 0.8)
            NZPrimaryButton(title: L("fx.new_leak"), icon: "arrows-rotate", filled: false) {
                session.apply { $0.effects.leakSeed = Int.random(in: 1...9999) }
            }

            NZSectionTitle(title: L("fx.vignette"))
            session.slider(L("fx.amount"), \.effects.vignette, 0...1)

            }
            Group {
            NZSectionTitle(title: L("fx.frame"))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(FrameStyle.allCases, id: \.self) { f in
                        NZChip(title: f.title, selected: session.recipe.effects.frame == f) {
                            session.apply { $0.effects.frame = f }
                        }
                    }
                }
            }
            NZToggleRow(title: L("fx.date"), isOn: session.discrete(\.effects.dateStamp))

            NZSectionTitle(title: L("fx.gauge"))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(CineGauge.allCases, id: \.self) { g in
                        NZChip(title: g.title, selected: session.recipe.effects.gauge == g) {
                            session.apply { $0.effects.gauge = g }
                        }
                    }
                }
            }
            }
        }
    }
}
