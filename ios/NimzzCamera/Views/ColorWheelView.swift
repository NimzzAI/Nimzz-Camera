import SwiftUI

struct ColorWheelView: View {
    let title: String
    @Binding var hue: Double
    @Binding var strength: Double
    let onEditingChanged: (Bool) -> Void

    @State private var dragging = false

    private let diameter: CGFloat = 104

    private var hueColors: [Color] {
        var out: [Color] = []
        for i in 0...12 {
            out.append(Color(hue: Double(i) / 12.0, saturation: 0.85, brightness: 0.95))
        }
        return out
    }

    var body: some View {
        VStack(spacing: 6) {
            ZStack {
                Circle()
                    .fill(AngularGradient(gradient: Gradient(colors: hueColors), center: .center))
                Circle()
                    .fill(RadialGradient(gradient: Gradient(colors: [Color(white: 0.5), Color(white: 0.5, opacity: 0)]),
                                         center: .center, startRadius: 0, endRadius: diameter / 2))
                Circle()
                    .stroke(Theme.hairline, lineWidth: 1)
                Circle()
                    .fill(strength > 0.001 ? Theme.amber : Theme.paper)
                    .frame(width: 12, height: 12)
                    .overlay(Circle().stroke(Color.black, lineWidth: 1.5))
                    .offset(puckOffset)
            }
            .frame(width: diameter, height: diameter)
            .contentShape(Circle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { v in
                        if !dragging {
                            dragging = true
                            onEditingChanged(true)
                        }
                        update(v.location)
                    }
                    .onEnded { _ in
                        dragging = false
                        onEditingChanged(false)
                    }
            )
            .onTapGesture(count: 2) {
                onEditingChanged(true)
                strength = 0
                onEditingChanged(false)
            }
            Text(title)
                .font(NZFont.medium(11))
                .foregroundColor(strength > 0.001 ? Theme.amber : Theme.silver)
        }
    }

    private var puckOffset: CGSize {
        let r = diameter / 2 * CGFloat(strength)
        let a = CGFloat(hue) * CGFloat.pi / 180
        return CGSize(width: cos(a) * r, height: sin(a) * r)
    }

    private func update(_ p: CGPoint) {
        let c = diameter / 2
        let dx = p.x - c
        let dy = p.y - c
        let dist = (dx * dx + dy * dy).squareRoot()
        var deg = Double(atan2(dy, dx)) * 180 / Double.pi
        if deg < 0 { deg += 360 }
        hue = deg
        strength = Double(min(dist / c, 1))
    }
}
