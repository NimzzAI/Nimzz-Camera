import SwiftUI
import Photos

struct EditorView: View {
    let asset: PHAsset
    let onClose: () -> Void

    @StateObject private var session: EditSession
    @StateObject private var brush = BrushSettings()
    @State private var tool: EditTool = .filters
    @State private var compareSplit = false
    @State private var holdOriginal = false
    @State private var showExport = false

    init(asset: PHAsset, onClose: @escaping () -> Void) {
        self.asset = asset
        self.onClose = onClose
        _session = StateObject(wrappedValue: EditSession(asset: asset))
    }

    var body: some View {
        ZStack {
            Theme.shutterBlack.ignoresSafeArea()
            VStack(spacing: 0) {
                topBar
                EditorPreview(session: session, brush: brush, tool: tool,
                              compareSplit: compareSplit, holdOriginal: holdOriginal)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                panelArea
                ToolDeck(selection: $tool)
            }
        }
        .onAppear { session.start() }
        .sheet(isPresented: $showExport) {
            ExportSheet(asset: asset, recipe: session.recipe)
        }
    }

    private var topBar: some View {
        HStack(spacing: 0) {
            NZIconButton(icon: "xmark", size: 18) {
                session.flush()
                onClose()
            }
            NZIconButton(icon: "arrow-rotate-left", size: 17, enabled: session.canUndo) { session.undo() }
            NZIconButton(icon: "arrow-rotate-right", size: 17, enabled: session.canRedo) { session.redo() }
            Spacer()
            FAIcon("eye", size: 18, color: holdOriginal ? Theme.amber : Theme.paper)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
                .onLongPressGesture(minimumDuration: 0.0, maximumDistance: 80, pressing: { pressing in
                    holdOriginal = pressing
                }, perform: {})
            NZIconButton(icon: "code-compare", size: 18, color: compareSplit ? Theme.amber : Theme.paper) {
                compareSplit.toggle()
            }
            NZIconButton(icon: "arrow-up-from-bracket", size: 18) {
                session.flush()
                showExport = true
            }
        }
        .padding(.horizontal, 6)
    }

    private var panelArea: some View {
        VStack(spacing: 0) {
            HStack {
                Text(tool.title.uppercased())
                    .font(NZFont.semibold(12))
                    .foregroundColor(Theme.silver)
                Spacer()
                Button(action: { session.resetTool(tool) }) {
                    HStack(spacing: 6) {
                        FAIcon("arrows-rotate", size: 12, color: Theme.muted)
                        Text(L("editor.reset"))
                            .font(NZFont.medium(12))
                            .foregroundColor(Theme.muted)
                    }
                    .frame(minHeight: 32)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            ScrollView {
                panel
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
            }
            .frame(height: panelHeight)
        }
        .background(Theme.chassis)
    }

    private var panelHeight: CGFloat {
        if tool == .filters { return 200 }
        if tool == .curves { return 300 }
        return 230
    }

    @ViewBuilder
    private var panel: some View {
        switch tool {
        case .filters: FilterPanel(session: session)
        case .light: LightPanel(session: session)
        case .color: ColorPanel(session: session)
        case .curves: CurvesPanel(session: session)
        case .hsl: HSLPanel(session: session)
        case .effects: EffectsPanel(session: session)
        case .local: LocalPanel(session: session, brush: brush)
        case .geometry: GeometryPanel(session: session)
        case .watermark: WatermarkPanel(session: session)
        case .recipe: RecipePanel(session: session)
        }
    }
}
