import CoreImage
import CoreGraphics
import UIKit

enum LocalMasks {
    static func mask(for layer: LocalLayer, extent: CGRect, brush: CIImage?) -> CIImage {
        let w = extent.width
        let h = extent.height
        let white = CIImage(color: CIColor.raw(1, 1, 1, 1)).cropped(to: extent)
        let black = CIImage(color: CIColor.raw(0, 0, 0, 1)).cropped(to: extent)
        var gray: CIImage = black
        switch layer.kind {
        case .linear:
            let diag = (w * w + h * h).squareRoot()
            let a = CGFloat(layer.angle) * CGFloat.pi / 180
            let dir = CGPoint(x: cos(a), y: sin(a))
            let shift = CGFloat(layer.position - 0.5) * diag
            let q = CGPoint(x: w / 2 + dir.x * shift, y: h / 2 + dir.y * shift)
            let half = max(CGFloat(layer.feather) * diag / 2, 1)
            let p0 = CGPoint(x: q.x + dir.x * half, y: q.y + dir.y * half)
            let p1 = CGPoint(x: q.x - dir.x * half, y: q.y - dir.y * half)
            let g = CIFilter(name: "CILinearGradient", parameters: [
                "inputPoint0": CIVector(cgPoint: p0),
                "inputPoint1": CIVector(cgPoint: p1),
                "inputColor0": CIColor.raw(1, 1, 1, 1),
                "inputColor1": CIColor.raw(0, 0, 0, 1)
            ])?.outputImage
            gray = g ?? white
        case .radial:
            let base = min(w, h)
            let outer = max(CGFloat(layer.radius) * base, 2)
            let inner = max(outer * CGFloat(1 - layer.feather), 0)
            let center = CIVector(x: CGFloat(layer.centerX) * w, y: (1 - CGFloat(layer.centerY)) * h)
            let g = CIFilter(name: "CIRadialGradient", parameters: [
                "inputCenter": center,
                "inputRadius0": inner,
                "inputRadius1": outer + 1,
                "inputColor0": CIColor.raw(1, 1, 1, 1),
                "inputColor1": CIColor.raw(0, 0, 0, 1)
            ])?.outputImage
            gray = g ?? white
        case .brush:
            if let b = brush {
                let e = b.extent
                if e.width > 0 && e.height > 0 {
                    let t = CGAffineTransform(scaleX: w / e.width, y: h / e.height)
                    gray = b.normalizedOrigin().transformed(by: t)
                }
            }
        }
        gray = gray.cropped(to: extent)
        if layer.invert {
            gray = gray.colorMatrix(r: [-1, 0, 0, 0], g: [0, -1, 0, 0], b: [0, 0, -1, 0],
                                    a: [0, 0, 0, 0], bias: [1, 1, 1, 1])
        }
        return gray.colorMatrix(r: [0, 0, 0, 0], g: [0, 0, 0, 0], b: [0, 0, 0, 0],
                                a: [1, 0, 0, 0], bias: [1, 1, 1, 0])
    }

    static func settings(for layer: LocalLayer) -> ToneSettings {
        var s = ToneSettings()
        s.grade = ColorGradeParams(exposure: layer.exposure, contrast: layer.contrast,
                                   shadows: layer.shadows, temperature: layer.temperature,
                                   saturation: layer.saturation)
        return s
    }

    static func apply(layers: [LocalLayer], to image: CIImage, masks: [String: CIImage]) -> CIImage {
        var out = image
        let extent = image.extent
        for layer in layers where layer.enabled {
            let s = settings(for: layer)
            if ToneCube.isIdentity(s) { continue }
            let adjusted = ToneCube.apply(s, to: out, dimension: 17)
            let m = mask(for: layer, extent: extent, brush: masks[layer.id])
            out = adjusted.applyingFilter("CIBlendWithMask", parameters: [
                "inputBackgroundImage": out,
                "inputMaskImage": m
            ]).cropped(to: extent)
        }
        return out
    }
}

final class BrushMask {
    let width: Int
    let height: Int
    private let context: CGContext

    init?(aspectWidth: CGFloat, aspectHeight: CGFloat, existing: CGImage?) {
        var w: Int
        var h: Int
        if let e = existing {
            w = e.width
            h = e.height
        } else {
            let long: CGFloat = 512
            if aspectWidth >= aspectHeight {
                w = Int(long)
                h = max(1, Int((long * aspectHeight / aspectWidth).rounded()))
            } else {
                h = Int(long)
                w = max(1, Int((long * aspectWidth / aspectHeight).rounded()))
            }
        }
        guard let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0,
                                  space: CGColorSpaceCreateDeviceGray(),
                                  bitmapInfo: CGImageAlphaInfo.none.rawValue) else { return nil }
        ctx.setFillColor(gray: 0, alpha: 1)
        ctx.fill(CGRect(x: 0, y: 0, width: w, height: h))
        if let e = existing {
            ctx.draw(e, in: CGRect(x: 0, y: 0, width: w, height: h))
        }
        width = w
        height = h
        context = ctx
    }

    func stroke(from a: CGPoint, to b: CGPoint, radius: CGFloat, hardness: CGFloat, flow: CGFloat, erase: Bool) {
        let w = CGFloat(width)
        let h = CGFloat(height)
        let r = max(1, radius * max(w, h))
        let pa = CGPoint(x: a.x * w, y: (1 - a.y) * h)
        let pb = CGPoint(x: b.x * w, y: (1 - b.y) * h)
        let dx = pb.x - pa.x
        let dy = pb.y - pa.y
        let dist = (dx * dx + dy * dy).squareRoot()
        let step = max(1, r * 0.25)
        let count = max(1, Int(dist / step))
        for i in 0...count {
            let t = CGFloat(i) / CGFloat(count)
            stamp(at: CGPoint(x: pa.x + dx * t, y: pa.y + dy * t), radius: r, hardness: hardness, flow: flow, erase: erase)
        }
    }

    private func stamp(at p: CGPoint, radius: CGFloat, hardness: CGFloat, flow: CGFloat, erase: Bool) {
        let v: CGFloat = erase ? 0 : 1
        let f = min(max(flow, 0.02), 1)
        let comps: [CGFloat] = [v, f, v, f, v, 0]
        let hard = min(max(hardness, 0.01), 0.99)
        let locs: [CGFloat] = [0, hard, 1]
        guard let grad = CGGradient(colorSpace: CGColorSpaceCreateDeviceGray(), colorComponents: comps,
                                    locations: locs, count: 3) else { return }
        context.drawRadialGradient(grad, startCenter: p, startRadius: 0, endCenter: p, endRadius: radius, options: [])
    }

    func clear() {
        context.setFillColor(gray: 0, alpha: 1)
        context.fill(CGRect(x: 0, y: 0, width: width, height: height))
    }

    func snapshot() -> CGImage? {
        return context.makeImage()
    }
}

enum MaskImage {
    static func ciImage(_ cg: CGImage) -> CIImage {
        let options: [CIImageOption: Any] = [CIImageOption.colorSpace: NSNull()]
        return CIImage(cgImage: cg, options: options)
    }
}
