import CoreImage
import CoreGraphics
import UIKit

extension CIColor {
    static func raw(_ r: Double, _ g: Double, _ b: Double, _ a: Double = 1) -> CIColor {
        if let cs = CGColorSpace(name: CGColorSpace.linearSRGB),
           let c = CIColor(red: CGFloat(r), green: CGFloat(g), blue: CGFloat(b), alpha: CGFloat(a), colorSpace: cs) {
            return c
        }
        return CIColor(red: CGFloat(r), green: CGFloat(g), blue: CGFloat(b), alpha: CGFloat(a))
    }
}

extension CIImage {
    func normalizedOrigin() -> CIImage {
        let e = extent
        if e.origin.x == 0 && e.origin.y == 0 { return self }
        return transformed(by: CGAffineTransform(translationX: -e.origin.x, y: -e.origin.y))
    }

    func colorMatrix(r: [CGFloat], g: [CGFloat], b: [CGFloat], a: [CGFloat], bias: [CGFloat] = [0, 0, 0, 0]) -> CIImage {
        return applyingFilter("CIColorMatrix", parameters: [
            "inputRVector": CIVector(values: r, count: 4),
            "inputGVector": CIVector(values: g, count: 4),
            "inputBVector": CIVector(values: b, count: 4),
            "inputAVector": CIVector(values: a, count: 4),
            "inputBiasVector": CIVector(values: bias, count: 4)
        ])
    }

    func clamped01() -> CIImage {
        return applyingFilter("CIColorClamp", parameters: [
            "inputMinComponents": CIVector(x: 0, y: 0, z: 0, w: 0),
            "inputMaxComponents": CIVector(x: 1, y: 1, z: 1, w: 1)
        ])
    }

    func blurred(radius: CGFloat) -> CIImage {
        let e = extent
        if radius < 0.3 { return self }
        return clampedToExtent()
            .applyingFilter("CIGaussianBlur", parameters: ["inputRadius": radius])
            .cropped(to: e)
    }

    func toGamma() -> CIImage {
        return applyingFilter("CILinearToSRGBToneCurve")
    }

    func toLinear() -> CIImage {
        return applyingFilter("CISRGBToneCurveToLinear")
    }

    func scaledToLongSide(_ target: CGFloat) -> CIImage {
        let e = extent
        let long = max(e.width, e.height)
        if long <= target || long <= 0 { return self }
        let s = target / long
        return applyingFilter("CILanczosScaleTransform", parameters: [
            "inputScale": s,
            "inputAspectRatio": 1.0
        ]).normalizedOrigin()
    }

    func blackBackdrop(extent rect: CGRect) -> CIImage {
        return CIImage(color: CIColor.raw(0, 0, 0, 1)).cropped(to: rect)
    }

    func opaque() -> CIImage {
        return composited(over: blackBackdrop(extent: extent))
    }
}

func smoothstepF(_ e0: Float, _ e1: Float, _ x: Float) -> Float {
    let t = min(max((x - e0) / (e1 - e0), 0), 1)
    return t * t * (3 - 2 * t)
}

func hueToRGB(_ hueDegrees: Double) -> (Double, Double, Double) {
    let h = (hueDegrees.truncatingRemainder(dividingBy: 360) + 360).truncatingRemainder(dividingBy: 360) / 60.0
    let x = 1 - abs(h.truncatingRemainder(dividingBy: 2) - 1)
    switch Int(h) {
    case 0: return (1, x, 0)
    case 1: return (x, 1, 0)
    case 2: return (0, 1, x)
    case 3: return (0, x, 1)
    case 4: return (x, 0, 1)
    default: return (1, 0, x)
    }
}

func hueTint(hue: Double, strength: Double, scale: Double) -> (Double, Double, Double) {
    let c = hueToRGB(hue)
    let mean = (c.0 + c.1 + c.2) / 3.0
    return ((c.0 - mean) * strength * scale, (c.1 - mean) * strength * scale, (c.2 - mean) * strength * scale)
}

struct SeededGenerator {
    private var state: UInt64

    init(seed: Int) {
        state = UInt64(bitPattern: Int64(seed)) &+ 0x9E3779B97F4A7C15
    }

    mutating func next() -> Double {
        state = state &* 6364136223846793005 &+ 1442695040888963407
        let v: UInt64 = state >> 33
        return Double(v) / 2147483648.0
    }
}

extension CGImage {
    var longSide: CGFloat {
        return CGFloat(max(width, height))
    }
}

extension UIImage {
    func uprightCGImage() -> CGImage? {
        guard let cg = cgImage else { return nil }
        if imageOrientation == .up { return cg }
        let w = Int(size.width * scale)
        let h = Int(size.height * scale)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: w, height: h), format: format)
        let img = renderer.image { _ in
            self.draw(in: CGRect(x: 0, y: 0, width: w, height: h))
        }
        return img.cgImage
    }
}
