import UIKit
import CoreGraphics

enum BitmapCanvas {
    static func render(width: Int, height: Int, colorSpace: CGColorSpace, body: (CGContext) -> Void) -> CGImage? {
        guard let ctx = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
                                  space: colorSpace, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else {
            return nil
        }
        ctx.interpolationQuality = .high
        ctx.translateBy(x: 0, y: CGFloat(height))
        ctx.scaleBy(x: 1, y: -1)
        UIGraphicsPushContext(ctx)
        body(ctx)
        UIGraphicsPopContext()
        return ctx.makeImage()
    }
}

struct FrameLayout {
    var canvas: CGSize
    var imageRect: CGRect
}

enum FinalCompositor {
    static func layout(style: FrameStyle, width w: CGFloat, height h: CGFloat) -> FrameLayout {
        let l = max(w, h)
        switch style {
        case .none:
            return FrameLayout(canvas: CGSize(width: w, height: h), imageRect: CGRect(x: 0, y: 0, width: w, height: h))
        case .blackBorder:
            let m = (0.03 * l).rounded()
            return FrameLayout(canvas: CGSize(width: w + 2 * m, height: h + 2 * m),
                               imageRect: CGRect(x: m, y: m, width: w, height: h))
        case .instant:
            let m = (0.05 * l).rounded()
            let bottom = (0.17 * l).rounded()
            return FrameLayout(canvas: CGSize(width: w + 2 * m, height: h + m + bottom),
                               imageRect: CGRect(x: m, y: m, width: w, height: h))
        case .strip35:
            let band = (0.075 * l).rounded()
            let side = (0.012 * l).rounded()
            return FrameLayout(canvas: CGSize(width: w + 2 * side, height: h + 2 * band),
                               imageRect: CGRect(x: side, y: band, width: w, height: h))
        }
    }

    static func needsCanvas(_ r: EditRecipe) -> Bool {
        let e = r.effects
        if e.frame != .none || e.gauge != .none || e.dateStamp { return true }
        let wm = r.watermark
        return wm.enabled && (!wm.text.isEmpty || wm.showLogo)
    }

    static func compose(_ image: CGImage, recipe: EditRecipe, date: Date, frameLabel: String,
                        frameNumber: Int, colorSpace: CGColorSpace) -> CGImage? {
        if !needsCanvas(recipe) { return image }
        let e = recipe.effects
        let w = CGFloat(image.width)
        let h = CGFloat(image.height)
        let l = max(w, h)
        let lay = layout(style: e.frame, width: w, height: h)
        let ir = lay.imageRect
        var visible = ir
        if e.gauge != .none {
            let g = CGFloat(e.gauge.aspect)
            if w / h > g {
                let vw = (h * g).rounded()
                visible = CGRect(x: ir.minX + (w - vw) / 2, y: ir.minY, width: vw, height: h)
            } else {
                let vh = (w / g).rounded()
                visible = CGRect(x: ir.minX, y: ir.minY + (h - vh) / 2, width: w, height: vh)
            }
        }
        let cw = Int(lay.canvas.width)
        let ch = Int(lay.canvas.height)
        return BitmapCanvas.render(width: cw, height: ch, colorSpace: colorSpace) { ctx in
            backgroundColor(e.frame).setFill()
            UIRectFill(CGRect(x: 0, y: 0, width: lay.canvas.width, height: lay.canvas.height))
            UIImage(cgImage: image).draw(in: ir)
            if e.gauge != .none {
                UIColor.black.setFill()
                if visible.minX > ir.minX {
                    UIRectFill(CGRect(x: ir.minX, y: ir.minY, width: visible.minX - ir.minX, height: ir.height))
                    UIRectFill(CGRect(x: visible.maxX, y: ir.minY, width: ir.maxX - visible.maxX, height: ir.height))
                }
                if visible.minY > ir.minY {
                    UIRectFill(CGRect(x: ir.minX, y: ir.minY, width: ir.width, height: visible.minY - ir.minY))
                    UIRectFill(CGRect(x: ir.minX, y: visible.maxY, width: ir.width, height: ir.maxY - visible.maxY))
                }
            }
            if e.dateStamp {
                drawDate(date, in: visible, unit: l)
            }
            switch e.frame {
            case .strip35:
                drawStrip(canvas: lay.canvas, imageRect: ir, unit: l, label: frameLabel, number: frameNumber)
            case .instant:
                UIColor(white: 0, alpha: 0.10).setStroke()
                let path = UIBezierPath(rect: ir)
                path.lineWidth = max(1, l * 0.0015)
                path.stroke()
            default:
                break
            }
            WatermarkRenderer.draw(settings: recipe.watermark, canvas: lay.canvas)
        }
    }

    private static func backgroundColor(_ style: FrameStyle) -> UIColor {
        switch style {
        case .none: return UIColor.black
        case .blackBorder: return UIColor.black
        case .instant: return UIColor(red: 0.96, green: 0.95, blue: 0.92, alpha: 1)
        case .strip35: return UIColor(red: 0.05, green: 0.05, blue: 0.05, alpha: 1)
        }
    }

    private static func monoFont(_ size: CGFloat) -> UIFont {
        if let f = UIFont(name: "JetBrainsMono-Regular", size: size) { return f }
        return UIFont.monospacedSystemFont(ofSize: size, weight: .regular)
    }

    private static func drawDate(_ date: Date, in rect: CGRect, unit l: CGFloat) {
        let df = DateFormatter()
        df.dateFormat = "yy  M  d"
        df.locale = Locale(identifier: "en_US_POSIX")
        let text = "'" + df.string(from: date)
        let orange = UIColor(red: 1.0, green: 0.52, blue: 0.12, alpha: 1)
        let shadow = NSShadow()
        shadow.shadowColor = UIColor(red: 1.0, green: 0.4, blue: 0.0, alpha: 0.8)
        shadow.shadowBlurRadius = l * 0.006
        shadow.shadowOffset = CGSize.zero
        let attrs: [NSAttributedString.Key: Any] = [
            .font: monoFont(l * 0.028),
            .foregroundColor: orange,
            .shadow: shadow
        ]
        let size = (text as NSString).size(withAttributes: attrs)
        let m = l * 0.03
        let p = CGPoint(x: rect.maxX - m - size.width, y: rect.maxY - m - size.height)
        (text as NSString).draw(at: p, withAttributes: attrs)
    }

    private static func drawStrip(canvas: CGSize, imageRect ir: CGRect, unit l: CGFloat, label: String, number: Int) {
        let band = ir.minY
        let holeH = band * 0.36
        let holeW = holeH * 1.5
        let pitch = holeW * 2.2
        let count = max(1, Int(canvas.width / pitch))
        let rowWidth: CGFloat = CGFloat(count) * pitch
        let startX: CGFloat = (canvas.width - rowWidth) / 2 + (pitch - holeW) / 2
        UIColor(white: 0.93, alpha: 0.92).setFill()
        for i in 0..<count {
            let x = startX + CGFloat(i) * pitch
            let top = CGRect(x: x, y: band * 0.2, width: holeW, height: holeH)
            let bottom = CGRect(x: x, y: canvas.height - band * 0.2 - holeH, width: holeW, height: holeH)
            UIBezierPath(roundedRect: top, cornerRadius: holeH * 0.28).fill()
            UIBezierPath(roundedRect: bottom, cornerRadius: holeH * 0.28).fill()
        }
        let amber = UIColor(red: 1.0, green: 0.69, blue: 0.13, alpha: 0.9)
        let attrs: [NSAttributedString.Key: Any] = [.font: monoFont(band * 0.2), .foregroundColor: amber]
        let left = "NIMZZ  " + label
        let right = String(number) + "  " + String(number) + "A"
        let rs = (right as NSString).size(withAttributes: attrs)
        let ts = (left as NSString).size(withAttributes: attrs)
        let m = ir.minX + band * 0.2
        let textSpace: CGFloat = band * 0.8 - holeH - ts.height
        let topY: CGFloat = band * 0.2 + holeH + textSpace / 2 - band * 0.1
        (left as NSString).draw(at: CGPoint(x: m, y: topY), withAttributes: attrs)
        (right as NSString).draw(at: CGPoint(x: canvas.width - m - rs.width, y: topY), withAttributes: attrs)
        let bottomY = ir.maxY + band * 0.1
        (left as NSString).draw(at: CGPoint(x: m, y: bottomY), withAttributes: attrs)
        (right as NSString).draw(at: CGPoint(x: canvas.width - m - rs.width, y: bottomY), withAttributes: attrs)
    }
}
