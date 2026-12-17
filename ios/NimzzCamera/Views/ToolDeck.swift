import SwiftUI

enum EditTool: String, CaseIterable, Identifiable {
    case filters
    case light
    case color
    case curves
    case hsl
    case effects
    case local
    case geometry
    case watermark
    case recipe

    var id: String { return rawValue }

    var title: String {
        switch self {
        case .filters: return L("tool.filters")
        case .light: return L("tool.light")
        case .color: return L("tool.color")
        case .curves: return L("tool.curves")
        case .hsl: return L("tool.hsl")
        case .effects: return L("tool.effects")
        case .local: return L("tool.local")
        case .geometry: return L("tool.geometry")
        case .watermark: return L("tool.watermark")
        case .recipe: return L("tool.recipe")
        }
    }

    var icon: String {
        switch self {
        case .filters: return "wand-magic-sparkles"
        case .light: return "sun"
        case .color: return "palette"
        case .curves: return "bezier-curve"
        case .hsl: return "droplet"
        case .effects: return "fire"
        case .local: return "paintbrush"
        case .geometry: return "crop-simple"
        case .watermark: return "stamp"
        case .recipe: return "bookmark"
        }
    }
}

struct ToolDeck: View {
    @Binding var selection: EditTool

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                ForEach(EditTool.allCases) { t in
                    Button(action: { selection = t }) {
                        VStack(spacing: 5) {
                            FAIcon(t.icon, size: 18, color: selection == t ? Theme.paper : Theme.muted)
                            Text(t.title)
                                .font(NZFont.medium(10.5))
                                .foregroundColor(selection == t ? Theme.paper : Theme.muted)
                                .lineLimit(1)
                        }
                        .frame(width: 66, height: 54)
                        .background(RoundedRectangle(cornerRadius: 10).fill(selection == t ? Theme.elevated : Color.clear))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
        }
        .background(Theme.chassis)
    }
}
