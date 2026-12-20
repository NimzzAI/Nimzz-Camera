import CoreImage
import CoreGraphics

enum EffectsStage {
    static func apply(_ image: CIImage, effects e: EffectsAdjust, grain: Double, vignette: Double) -> CIImage {
        let extent = image.extent
        let unit = max(extent.width, extent.height) / 1000.0
        let needs: Bool = e.bloom > 0.01 || e.halation > 0.01 || e.leakStrength > 0.01 || grain > 0.005 || vignette > 0.005
        if !needs { return image }
        var img = image.toGamma()
        if e.bloom > 0.01 { img = bloom(img, amount: e.bloom, unit: unit) }
        if e.halation > 0.01 { img = halation(img, amount: e.halation, radius: e.halationRadius, unit: unit) }
        if e.leakStrength > 0.01 { img = lightLeak(img, effects: e) }
        if grain > 0.005 { img = addGrain(img, amount: grain, size: e.grainSize, unit: unit) }
        if vignette > 0.005 { img = addVignette(img, amount: vignette) }
        return img.toLinear().cropped(to: extent)
    }

    static func bloom(_ img: CIImage, amount: Double, unit: CGFloat) -> CIImage {
        let soft = img.blurred(radius: unit * CGFloat(6 + 14 * amount))
        let faded = soft.colorMatrix(r: [1, 0, 0, 0], g: [0, 1, 0, 0], b: [0, 0, 1, 0],
                                     a: [0, 0, 0, CGFloat(amount * 0.65)])
        return faded.composited(over: img)
    }

    static func halation(_ img: CIImage, amount: Double, radius: Double, unit: CGFloat) -> CIImage {
        let k: CGFloat = 4
        let threshold: CGFloat = 0.62
        let mask = img.colorMatrix(r: [0.2126 * k, 0.7152 * k, 0.0722 * k, 0],
                                   g: [0.2126 * k, 0.7152 * k, 0.0722 * k, 0],
                                   b: [0.2126 * k, 0.7152 * k, 0.0722 * k, 0],
                                   a: [0, 0, 0, 0],
                                   bias: [-threshold * k, -threshold * k, -threshold * k, 1]).clamped01()
        let blurred = mask.blurred(radius: unit * CGFloat(8 + 36 * radius))
        let s = CGFloat(amount * 1.2)
        let glow = blurred.colorMatrix(r: [s, 0, 0, 0],
                                       g: [0.30 * s, 0, 0, 0],
                                       b: [0.07 * s, 0, 0, 0],
                                       a: [0, 0, 0, 0],
                                       bias: [0, 0, 0, 1])
        return glow.applyingFilter("CIScreenBlendMode", parameters: ["inputBackgroundImage": img])
    }

    static func lightLeak(_ img: CIImage, effects e: EffectsAdjust) -> CIImage {
        let extent = img.extent
        let w = extent.width
        let h = extent.height
        let longSide = max(w, h)
        var rng = SeededGenerator(seed: e.leakSeed)
        var accum = CIImage(color: CIColor.raw(0, 0, 0, 0)).cropped(to: extent)
        for i in 0..<3 {
            let jitterX: Double = (rng.next() - 0.5) * 0.5
            let offsetX: Double = i == 0 ? 0 : jitterX
            let posX: Double = min(max(e.leakPosition + offsetX, -0.1), 1.1)
            let cx: CGFloat = CGFloat(posX) * w
            let cy: CGFloat = CGFloat(rng.next()) * h
            let radiusFactor: Double = 0.28 + rng.next() * 0.35
            let radius: CGFloat = longSide * CGFloat(radiusFactor)
            let warmPick = rng.next() < e.leakWarmth
            var col: (Double, Double, Double) = (1.0, 0.35, 0.05)
            if warmPick {
                let g: Double = 0.35 + rng.next() * 0.25
                let b: Double = 0.05 + rng.next() * 0.1
                col = (1.0, g, b)
            } else {
                let r: Double = 0.15 + rng.next() * 0.2
                let g: Double = 0.45 + rng.next() * 0.2
                col = (r, g, 1.0)
            }
            let c0 = CIColor.raw(col.0, col.1, col.2, 1)
            let c1 = CIColor.raw(col.0, col.1, col.2, 0)
            let grad = CIFilter(name: "CIRadialGradient", parameters: [
                "inputCenter": CIVector(x: cx, y: cy),
                "inputRadius0": 0.0,
                "inputRadius1": radius,
                "inputColor0": c0,
                "inputColor1": c1
            ])?.outputImage
            if let g = grad {
                accum = g.cropped(to: extent).composited(over: accum)
            }
        }
        let soft = accum.blurred(radius: longSide * 0.03)
        let s = CGFloat(e.leakStrength)
        let scaled = soft.colorMatrix(r: [1, 0, 0, 0], g: [0, 1, 0, 0], b: [0, 0, 1, 0], a: [0, 0, 0, s])
        let flat = scaled.composited(over: CIImage(color: CIColor.raw(0, 0, 0, 1)).cropped(to: extent))
        return flat.applyingFilter("CIScreenBlendMode", parameters: ["inputBackgroundImage": img])
            .cropped(to: extent)
    }

    static func addGrain(_ img: CIImage, amount: Double, size: Double, unit: CGFloat) -> CIImage {
        guard let noise = CIFilter(name: "CIRandomGenerator")?.outputImage else { return img }
        let extent = img.extent
        let s = max(1, CGFloat(size) * unit * 0.9)
        let scaled = noise.samplingNearest()
            .transformed(by: CGAffineTransform(scaleX: s, y: s))
            .cropped(to: extent)
        let a = CGFloat(amount * 0.44)
        let bias = 0.5 - 0.5 * a
        let gray = scaled.colorMatrix(r: [a, 0, 0, 0], g: [a, 0, 0, 0], b: [a, 0, 0, 0],
                                      a: [0, 0, 0, 0], bias: [bias, bias, bias, 1])
        return gray.applyingFilter("CISoftLightBlendMode", parameters: ["inputBackgroundImage": img])
            .cropped(to: extent)
    }

    static func addVignette(_ img: CIImage, amount: Double) -> CIImage {
        let extent = img.extent
        let size: CGFloat = 1000
        let k = 1 + 0.65 * amount
        let rIn = CGFloat((0.12 / k).squareRoot()) * size
        let rOut = CGFloat((0.68 / k).squareRoot()) * size
        let edge = 1 - 0.85 * amount
        guard let grad = CIFilter(name: "CIRadialGradient", parameters: [
            "inputCenter": CIVector(x: size / 2, y: size / 2),
            "inputRadius0": rIn,
            "inputRadius1": rOut,
            "inputColor0": CIColor.raw(1, 1, 1, 1),
            "inputColor1": CIColor.raw(edge, edge, edge, 1)
        ])?.outputImage else { return img }
        let square = grad.cropped(to: CGRect(x: 0, y: 0, width: size, height: size))
        let stretched = square.transformed(by: CGAffineTransform(scaleX: extent.width / size, y: extent.height / size))
        return stretched.applyingFilter("CIMultiplyCompositing", parameters: ["inputBackgroundImage": img])
            .cropped(to: extent)
    }
}
