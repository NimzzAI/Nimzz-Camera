import SwiftUI

struct CurveEditor: View {
    @Binding var points: [CurvePoint]
    @Binding var selected: Int?
    let color: Color
    let onEditingChanged: (Bool) -> Void

    @State private var dragIndex: Int? = nil

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            ZStack {
                RoundedRectangle(cornerRadius: 8).fill(Theme.surface)
                Canvas { ctx, size in
                    var grid = Path()
                    for i in 1..<4 {
                        let gx = size.width * CGFloat(i) / 4
                        let gy = size.height * CGFloat(i) / 4
                        grid.move(to: CGPoint(x: gx, y: 0))
                        grid.addLine(to: CGPoint(x: gx, y: size.height))
                        grid.move(to: CGPoint(x: 0, y: gy))
                        grid.addLine(to: CGPoint(x: size.width, y: gy))
                    }
                    ctx.stroke(grid, with: .color(Theme.hairline), lineWidth: 1)
                    var diag = Path()
                    diag.move(to: CGPoint(x: 0, y: size.height))
                    diag.addLine(to: CGPoint(x: size.width, y: 0))
                    ctx.stroke(diag, with: .color(Theme.hairline.opacity(0.7)), style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
                    let table = CurvesLUT.table(points, size: 128)
                    var curve = Path()
                    for i in 0..<table.count {
                        let x = size.width * CGFloat(i) / CGFloat(table.count - 1)
                        let y = size.height * (1 - CGFloat(table[i]))
                        if i == 0 { curve.move(to: CGPoint(x: x, y: y)) } else { curve.addLine(to: CGPoint(x: x, y: y)) }
                    }
                    ctx.stroke(curve, with: .color(color), lineWidth: 2)
                }
                ForEach(0..<points.count, id: \.self) { i in
                    Circle()
                        .fill(selected == i ? Theme.amber : Theme.paper)
                        .frame(width: 12, height: 12)
                        .overlay(Circle().stroke(Color.black, lineWidth: 1.5))
                        .position(x: CGFloat(points[i].x) * w, y: (1 - CGFloat(points[i].y)) * h)
                        .allowsHitTesting(false)
                }
            }
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { v in handleDrag(v.location, width: w, height: h) }
                    .onEnded { _ in
                        if dragIndex != nil { onEditingChanged(false) }
                        dragIndex = nil
                    }
            )
        }
    }

    private func handleDrag(_ location: CGPoint, width w: CGFloat, height h: CGFloat) {
        let nx = Double(min(max(location.x / w, 0), 1))
        let ny = Double(min(max(1 - location.y / h, 0), 1))
        if dragIndex == nil {
            onEditingChanged(true)
            var best: Int? = nil
            var bestDist: CGFloat = 26
            for i in 0..<points.count {
                let px = CGFloat(points[i].x) * w
                let py = (1 - CGFloat(points[i].y)) * h
                let d = ((px - location.x) * (px - location.x) + (py - location.y) * (py - location.y)).squareRoot()
                if d < bestDist {
                    bestDist = d
                    best = i
                }
            }
            if let b = best {
                dragIndex = b
            } else if points.count < 12 {
                var list = points
                var insertAt = list.count
                for i in 0..<list.count where list[i].x > nx {
                    insertAt = i
                    break
                }
                if insertAt == 0 { insertAt = 1 }
                list.insert(CurvePoint(x: nx, y: ny), at: insertAt)
                points = list
                dragIndex = insertAt
            } else {
                dragIndex = nil
                onEditingChanged(false)
                return
            }
            selected = dragIndex
        }
        guard let idx = dragIndex, idx < points.count else { return }
        var list = points
        if idx == 0 || idx == list.count - 1 {
            list[idx].y = ny
        } else {
            let lo = list[idx - 1].x + 0.01
            let hi = list[idx + 1].x - 0.01
            list[idx].x = min(max(nx, lo), max(lo, hi))
            list[idx].y = ny
        }
        points = list
    }
}
