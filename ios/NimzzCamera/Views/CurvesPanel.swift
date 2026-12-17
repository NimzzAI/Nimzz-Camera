import SwiftUI

struct CurvesPanel: View {
    @ObservedObject var session: EditSession
    @State private var channel = 0
    @State private var selected: Int? = nil

    private var keyPath: WritableKeyPath<EditRecipe, [CurvePoint]> {
        switch channel {
        case 1: return \EditRecipe.curves.red
        case 2: return \EditRecipe.curves.green
        case 3: return \EditRecipe.curves.blue
        default: return \EditRecipe.curves.master
        }
    }

    private var channelColor: Color {
        switch channel {
        case 1: return Color(hex: 0xFF6B5F)
        case 2: return Color(hex: 0x5FD38D)
        case 3: return Color(hex: 0x56A8D8)
        default: return Theme.paper
        }
    }

    var body: some View {
        VStack(spacing: 10) {
            NZSegmented(items: [L("curves.rgb"), L("curves.red"), L("curves.green"), L("curves.blue")], selection: Binding<Int>(
                get: { channel },
                set: { channel = $0; selected = nil }
            ))
            CurveEditor(points: session.binding(keyPath), selected: $selected, color: channelColor,
                        onEditingChanged: { session.editing($0) })
                .frame(height: 170)
            HStack(spacing: 10) {
                NZPrimaryButton(title: L("curves.delete_point"), filled: false) { deletePoint() }
                NZPrimaryButton(title: L("curves.reset"), filled: false) {
                    session.apply { $0[keyPath: keyPath] = CurvesAdjust.identity }
                    selected = nil
                }
            }
        }
    }

    private func deletePoint() {
        guard let i = selected else { return }
        let pts = session.recipe[keyPath: keyPath]
        if i <= 0 || i >= pts.count - 1 { return }
        session.apply { r in _ = r[keyPath: keyPath].remove(at: i) }
        selected = nil
    }
}
