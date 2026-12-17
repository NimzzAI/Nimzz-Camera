import SwiftUI

struct LocalPanel: View {
    @ObservedObject var session: EditSession
    @ObservedObject var brush: BrushSettings

    private var layers: [LocalLayer] {
        return session.recipe.locals
    }

    private var current: LocalLayer? {
        if let id = session.selectedLayerID, let l = layers.first(where: { $0.id == id }) { return l }
        return layers.first
    }

    private func layerBinding(_ id: String, _ keyPath: WritableKeyPath<LocalLayer, Double>) -> Binding<Double> {
        return Binding<Double>(
            get: { session.recipe.locals.first(where: { $0.id == id })?[keyPath: keyPath] ?? 0 },
            set: { v in session.updateLayer(id) { $0[keyPath: keyPath] = v } }
        )
    }

    private func boolBinding(_ id: String, _ keyPath: WritableKeyPath<LocalLayer, Bool>) -> Binding<Bool> {
        return Binding<Bool>(
            get: { session.recipe.locals.first(where: { $0.id == id })?[keyPath: keyPath] ?? false },
            set: { v in
                session.editing(true)
                session.updateLayer(id) { $0[keyPath: keyPath] = v }
                session.editing(false)
            }
        )
    }

    private func slider(_ title: String, _ id: String, _ keyPath: WritableKeyPath<LocalLayer, Double>,
                        _ range: ClosedRange<Double>, neutral: Double = 0) -> NZSlider {
        return NZSlider(title: title, value: layerBinding(id, keyPath), range: range, neutral: neutral,
                        onEditingChanged: { session.editing($0) })
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(Array(layers.enumerated()), id: \.element.id) { index, layer in
                        NZChip(title: LF("local.layer_n", index + 1), selected: current?.id == layer.id) {
                            session.selectedLayerID = layer.id
                        }
                    }
                }
            }
            if layers.count < 3 {
                HStack(spacing: 6) {
                    ForEach(LocalKind.allCases, id: \.self) { k in
                        NZPrimaryButton(title: "+ " + k.title, filled: false) { session.addLayer(k) }
                    }
                }
            }
            if let layer = current {
                layerControls(layer)
            } else {
                Text(L("local.hint"))
                    .font(NZFont.regular(12))
                    .foregroundColor(Theme.muted)
            }
        }
    }

    @ViewBuilder
    private func layerControls(_ layer: LocalLayer) -> some View {
        let id = layer.id
        HStack {
            Text(layer.kind.title)
                .font(NZFont.semibold(12))
                .foregroundColor(Theme.silver)
            Spacer()
            Button(action: { session.removeLayer(id) }) {
                FAIcon("trash", size: 14, color: Theme.record).frame(width: 36, height: 32)
            }
            .buttonStyle(.plain)
        }
        NZToggleRow(title: L("local.enabled"), isOn: boolBinding(id, \.enabled))
        NZToggleRow(title: L("local.invert"), isOn: boolBinding(id, \.invert))
        if layer.kind == .linear {
            slider(L("local.angle"), id, \.angle, 0...360, neutral: 90)
            slider(L("local.position"), id, \.position, 0...1, neutral: 0.5)
            slider(L("local.feather"), id, \.feather, 0.02...1, neutral: 0.4)
        } else if layer.kind == .radial {
            slider(L("local.center_x"), id, \.centerX, 0...1, neutral: 0.5)
            slider(L("local.center_y"), id, \.centerY, 0...1, neutral: 0.5)
            slider(L("local.radius"), id, \.radius, 0.05...1, neutral: 0.35)
            slider(L("local.feather"), id, \.feather, 0...1, neutral: 0.4)
        } else {
            brushControls(id)
        }
        NZSectionTitle(title: L("local.adjust"))
        slider(L("light.exposure"), id, \.exposure, -2...2)
        slider(L("light.contrast"), id, \.contrast, -1...1)
        slider(L("color.saturation"), id, \.saturation, -1...1)
        slider(L("color.temperature"), id, \.temperature, -1...1)
        slider(L("light.shadows"), id, \.shadows, -1...1)
    }

    @ViewBuilder
    private func brushControls(_ id: String) -> some View {
        Text(L("local.brush_hint"))
            .font(NZFont.regular(12))
            .foregroundColor(Theme.muted)
        NZToggleRow(title: L("local.erase"), isOn: Binding<Bool>(get: { brush.erase }, set: { brush.erase = $0 }))
        NZSlider(title: L("local.brush_size"), value: Binding<Double>(get: { brush.size }, set: { brush.size = $0 }),
                 range: 0.01...0.2, neutral: 0.06)
        NZSlider(title: L("local.brush_hardness"), value: Binding<Double>(get: { brush.hardness }, set: { brush.hardness = $0 }),
                 range: 0...1, neutral: 0.5)
        NZSlider(title: L("local.brush_flow"), value: Binding<Double>(get: { brush.flow }, set: { brush.flow = $0 }),
                 range: 0.05...1, neutral: 0.6)
        NZPrimaryButton(title: L("local.clear_mask"), filled: false) { session.clearBrush(id) }
    }
}
