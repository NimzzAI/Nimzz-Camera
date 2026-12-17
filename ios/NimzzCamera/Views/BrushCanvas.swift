import SwiftUI

final class BrushSettings: ObservableObject {
    @Published var size: Double = 0.06
    @Published var hardness: Double = 0.5
    @Published var flow: Double = 0.6
    @Published var erase: Bool = false
}

struct BrushCanvas: View {
    @ObservedObject var session: EditSession
    @ObservedObject var brush: BrushSettings
    let layerID: String
    let size: CGSize

    @State private var last: CGPoint? = nil
    @State private var cursor: CGPoint? = nil

    var body: some View {
        ZStack {
            Color.clear
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            let p = CGPoint(x: min(max(value.location.x / size.width, 0), 1),
                                            y: min(max(value.location.y / size.height, 0), 1))
                            let from = last ?? p
                            session.paint(layerID: layerID, from: from, to: p,
                                          radius: CGFloat(brush.size), hardness: CGFloat(brush.hardness),
                                          flow: CGFloat(brush.flow), erase: brush.erase)
                            last = p
                            cursor = value.location
                        }
                        .onEnded { _ in
                            last = nil
                            cursor = nil
                            session.finishPaint(layerID: layerID)
                        }
                )
            if let c = cursor {
                let d = CGFloat(brush.size) * max(size.width, size.height) * 2
                Circle()
                    .stroke(brush.erase ? Theme.record : Theme.amber, lineWidth: 1.5)
                    .frame(width: d, height: d)
                    .position(c)
                    .allowsHitTesting(false)
            }
        }
        .frame(width: size.width, height: size.height)
    }
}
