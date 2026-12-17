import SwiftUI

struct SplitClip: Shape {
    var fraction: CGFloat

    func path(in rect: CGRect) -> Path {
        return Path(CGRect(x: 0, y: 0, width: rect.width * fraction, height: rect.height))
    }
}

struct EditorPreview: View {
    @ObservedObject var session: EditSession
    @ObservedObject var brush: BrushSettings
    let tool: EditTool
    let compareSplit: Bool
    let holdOriginal: Bool

    @State private var split: CGFloat = 0.5
    @State private var draggingWatermark = false

    var body: some View {
        GeometryReader { geo in
            ZStack {
                if session.isLoading {
                    ProgressView().tint(Theme.paper)
                } else if session.loadFailed {
                    Text(L("editor.load_failed"))
                        .font(NZFont.regular(14))
                        .foregroundColor(Theme.silver)
                } else if let img = session.previewImage {
                    stack(img, avail: CGSize(width: geo.size.width, height: geo.size.height))
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .padding(12)
    }

    private func fitted(_ s: CGSize, in avail: CGSize) -> CGSize {
        if s.width <= 0 || s.height <= 0 { return avail }
        let k = min(avail.width / s.width, avail.height / s.height)
        return CGSize(width: floor(s.width * k), height: floor(s.height * k))
    }

    private func stack(_ img: UIImage, avail: CGSize) -> some View {
        let size = fitted(img.size, in: avail)
        return ZStack {
            Image(uiImage: img)
                .resizable()
                .frame(width: size.width, height: size.height)
            if let before = session.beforeImage {
                if holdOriginal {
                    Image(uiImage: before)
                        .resizable()
                        .frame(width: size.width, height: size.height)
                    tag(L("editor.before"))
                } else if compareSplit {
                    Image(uiImage: before)
                        .resizable()
                        .frame(width: size.width, height: size.height)
                        .clipShape(SplitClip(fraction: split))
                    splitHandle(size)
                }
            }
            overlays(size)
        }
        .frame(width: size.width, height: size.height)
        .clipShape(RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Theme.hairline, lineWidth: 1))
        .gesture(splitDrag(size), including: (compareSplit && !holdOriginal) ? GestureMask.all : GestureMask.none)
    }

    private func tag(_ text: String) -> some View {
        VStack {
            HStack {
                Text(text)
                    .font(NZFont.mono(11))
                    .foregroundColor(Theme.paper)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Capsule().fill(Color.black.opacity(0.6)))
                Spacer()
            }
            Spacer()
        }
        .padding(8)
        .allowsHitTesting(false)
    }

    private func splitHandle(_ size: CGSize) -> some View {
        ZStack {
            Rectangle()
                .fill(Theme.paper)
                .frame(width: 2, height: size.height)
            Circle()
                .fill(Theme.paper)
                .frame(width: 30, height: 30)
            FAIcon("left-right", size: 14, color: Theme.shutterBlack)
        }
        .position(x: size.width * split, y: size.height / 2)
        .allowsHitTesting(false)
    }

    private func splitDrag(_ size: CGSize) -> some Gesture {
        return DragGesture(minimumDistance: 0)
            .onChanged { v in
                split = min(max(v.location.x / size.width, 0.02), 0.98)
            }
    }

    @ViewBuilder
    private func overlays(_ size: CGSize) -> some View {
        if tool == .local, !holdOriginal, let id = session.selectedLayerID,
           let layer = session.recipe.locals.first(where: { $0.id == id }), layer.kind == .brush {
            BrushCanvas(session: session, brush: brush, layerID: id, size: size)
        } else if tool == .watermark, session.recipe.watermark.enabled, !holdOriginal, !compareSplit {
            Color.clear
                .contentShape(Rectangle())
                .gesture(watermarkDrag(size))
        }
    }

    private func watermarkDrag(_ size: CGSize) -> some Gesture {
        return DragGesture(minimumDistance: 0)
            .onChanged { v in
                if !draggingWatermark {
                    draggingWatermark = true
                    session.editing(true)
                }
                session.recipe.watermark.position = .custom
                session.recipe.watermark.x = min(max(Double(v.location.x / size.width), 0), 1)
                session.recipe.watermark.y = min(max(Double(v.location.y / size.height), 0), 1)
            }
            .onEnded { _ in
                draggingWatermark = false
                session.editing(false)
            }
    }
}
