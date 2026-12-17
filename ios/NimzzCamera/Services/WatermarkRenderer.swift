import UIKit
import CoreGraphics

enum WatermarkRenderer {
    static func font(_ choice: WatermarkFont, size: CGFloat) -> UIFont {
        if let name = choice.fontName, let f = UIFont(name: name, size: size) { return f }
        return UIFont.systemFont(ofSize: size, weight: .semibold)
    }

    static func frame(settings: WatermarkAdjust, canvas: CGSize) -> CGRect? {
        let hasText = !settings.text.isEmpty
        if !settings.enabled || (!hasText && !settings.showLogo) { return nil }
        let l = max(canvas.width, canvas.height)
        let fontSize = max(8, CGFloat(settings.size) * l)
        let f = font(settings.font, size: fontSize)
        let attrs: [NSAttributedString.Key: Any] = [.font: f]
        let textSize: CGSize = hasText ? (settings.text as NSString).size(withAttributes: attrs) : CGSize.zero
        var logoWidth: CGFloat = 0
        let logoHeight: CGFloat = fontSize * 1.05
        if settings.showLogo, let base = UIImage(named: "fa-camera") {
            logoWidth = logoHeight * base.size.width / max(base.size.height, 1)
        }
        let gap: CGFloat = (hasText && logoWidth > 0) ? fontSize * 0.4 : 0
        let totalW = logoWidth + gap + textSize.width
        let totalH = max(logoWidth > 0 ? logoHeight : 0, textSize.height)
        let m = 0.03 * l
        var x: CGFloat = m
        var y: CGFloat = m
        switch settings.position {
        case .topLeft:
            x = m
            y = m
        case .topCenter:
            x = (canvas.width - totalW) / 2
            y = m
        case .topRight:
            x = canvas.width - m - totalW
            y = m
        case .center:
            x = (canvas.width - totalW) / 2
            y = (canvas.height - totalH) / 2
        case .bottomLeft:
            x = m
            y = canvas.height - m - totalH
        case .bottomCenter:
            x = (canvas.width - totalW) / 2
            y = canvas.height - m - totalH
        case .bottomRight:
            x = canvas.width - m - totalW
            y = canvas.height - m - totalH
        case .custom:
            x = CGFloat(settings.x) * canvas.width - totalW / 2
            y = CGFloat(settings.y) * canvas.height - totalH / 2
        }
        x = min(max(x, 0), max(canvas.width - totalW, 0))
        y = min(max(y, 0), max(canvas.height - totalH, 0))
        return CGRect(x: x, y: y, width: totalW, height: totalH)
    }

    static func draw(settings: WatermarkAdjust, canvas: CGSize) {
        guard let rect = frame(settings: settings, canvas: canvas) else { return }
        let l = max(canvas.width, canvas.height)
        let fontSize = max(8, CGFloat(settings.size) * l)
        let f = font(settings.font, size: fontSize)
        let alpha = CGFloat(min(max(settings.color.a * settings.opacity, 0), 1))
        let color = UIColor(red: CGFloat(settings.color.r), green: CGFloat(settings.color.g),
                            blue: CGFloat(settings.color.b), alpha: alpha)
        var cursor = rect.minX
        if settings.showLogo, let base = UIImage(named: "fa-camera") {
            let lh = fontSize * 1.05
            let lw = lh * base.size.width / max(base.size.height, 1)
            let tinted = base.withTintColor(color, renderingMode: .alwaysOriginal)
            tinted.draw(in: CGRect(x: cursor, y: rect.minY + (rect.height - lh) / 2, width: lw, height: lh))
            cursor += lw + fontSize * 0.4
        }
        if !settings.text.isEmpty {
            let attrs: [NSAttributedString.Key: Any] = [.font: f, .foregroundColor: color]
            let textSize = (settings.text as NSString).size(withAttributes: attrs)
            (settings.text as NSString).draw(at: CGPoint(x: cursor, y: rect.minY + (rect.height - textSize.height) / 2),
                                             withAttributes: attrs)
        }
    }
}
