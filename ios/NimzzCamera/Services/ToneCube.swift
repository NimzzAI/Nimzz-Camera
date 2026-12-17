import Foundation
import CoreImage
import CoreGraphics

struct ToneSettings {
    var grade = ColorGradeParams()
    var whites: Double = 0
    var blacks: Double = 0
    var vibrance: Double = 0
    var mixer: [Double] = [1, 0, 0, 0, 1, 0, 0, 0, 1]
    var wheelShadows = WheelAdjust()
    var wheelMids = WheelAdjust()
    var wheelHighs = WheelAdjust()
    var curves = CurvesAdjust()
    var hsl = HSLAdjust()
}

struct ToneMath {
    let exposure: Float
    let contrast: Float
    let highlights: Float
    let shadows: Float
    let temperature: Float
    let tint: Float
    let saturation: Float
    let fade: Float
    let shadowTint: [Float]
    let highlightTint: [Float]
    let monochrome: Float
    let bw: [Float]
    let blackPoint: Float
    let whitePoint: Float
    let vibrance: Float
    let mixer: [Float]
    let mixerActive: Bool
    let wheelS: [Float]
    let wheelM: [Float]
    let wheelH: [Float]
    let wheelsActive: Bool
    let curveMaster: [Float]
    let curveR: [Float]
    let curveG: [Float]
    let curveB: [Float]
    let curvesActive: Bool
    let hsl: HSLMixer

    init(_ s: ToneSettings) {
        let g = s.grade
        exposure = Float(g.exposure)
        contrast = Float(g.contrast)
        highlights = Float(g.highlights)
        shadows = Float(g.shadows)
        temperature = Float(g.temperature)
        tint = Float(g.tint)
        saturation = Float(g.saturation)
        fade = Float(g.fade)
        shadowTint = [Float(g.shadowTintR), Float(g.shadowTintG), Float(g.shadowTintB)]
        highlightTint = [Float(g.highlightTintR), Float(g.highlightTintG), Float(g.highlightTintB)]
        monochrome = Float(g.monochrome)
        bw = [Float(g.bwWeightR), Float(g.bwWeightG), Float(g.bwWeightB)]
        blackPoint = Float(-s.blacks * 0.12)
        whitePoint = Float(1 - s.whites * 0.12)
        vibrance = Float(s.vibrance)
        var mix = [Float](repeating: 0, count: 9)
        for i in 0..<9 where i < s.mixer.count { mix[i] = Float(s.mixer[i]) }
        mixer = mix
        mixerActive = s.mixer != [1, 0, 0, 0, 1, 0, 0, 0, 1]
        let ws = hueTint(hue: s.wheelShadows.hue, strength: s.wheelShadows.strength, scale: 0.22)
        let wm = hueTint(hue: s.wheelMids.hue, strength: s.wheelMids.strength, scale: 0.22)
        let wh = hueTint(hue: s.wheelHighs.hue, strength: s.wheelHighs.strength, scale: 0.22)
        wheelS = [Float(ws.0), Float(ws.1), Float(ws.2)]
        wheelM = [Float(wm.0), Float(wm.1), Float(wm.2)]
        wheelH = [Float(wh.0), Float(wh.1), Float(wh.2)]
        wheelsActive = s.wheelShadows.strength > 0 || s.wheelMids.strength > 0 || s.wheelHighs.strength > 0
        curveMaster = CurvesLUT.table(s.curves.master)
        curveR = CurvesLUT.table(s.curves.red)
        curveG = CurvesLUT.table(s.curves.green)
        curveB = CurvesLUT.table(s.curves.blue)
        curvesActive = !s.curves.isIdentity
        hsl = HSLMixer(s.hsl)
    }

    func apply(_ rIn: Float, _ gIn: Float, _ bIn: Float) -> (Float, Float, Float) {
        var r = rIn
        var g = gIn
        var b = bIn

        if abs(exposure) > 0.001 {
            let k = exp2f(exposure)
            r *= k
            g *= k
            b *= k
        }

        if abs(temperature) > 0.001 || abs(tint) > 0.001 {
            r *= (1 + temperature * 0.18 + tint * 0.07)
            g *= (1 - tint * 0.12)
            b *= (1 - temperature * 0.18 + tint * 0.07)
        }
        r = min(max(r, 0), 1.5)
        g = min(max(g, 0), 1.5)
        b = min(max(b, 0), 1.5)

        let luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        if abs(highlights) > 0.001 {
            let m = smoothstepF(0.45, 1.0, luma)
            let k = highlights * 0.42 * m
            r += r * k
            g += g * k
            b += b * k
        }
        if abs(shadows) > 0.001 {
            let m = 1 - smoothstepF(0.0, 0.55, luma)
            let k = shadows * 0.34 * m
            r += k * (1 - r * 0.5)
            g += k * (1 - g * 0.5)
            b += k * (1 - b * 0.5)
        }
        r = min(max(r, 0), 1)
        g = min(max(g, 0), 1)
        b = min(max(b, 0), 1)

        if abs(contrast) > 0.001 {
            let c = 1 + contrast * 0.65
            r = (r - 0.5) * c + 0.5
            g = (g - 0.5) * c + 0.5
            b = (b - 0.5) * c + 0.5
            let mixAmt = min(max(contrast * 0.35, 0), 0.35)
            let sr = r * r * (3 - 2 * r)
            let sg = g * g * (3 - 2 * g)
            let sb = b * b * (3 - 2 * b)
            r = r + (sr - r) * mixAmt
            g = g + (sg - g) * mixAmt
            b = b + (sb - b) * mixAmt
        }
        r = min(max(r, 0), 1)
        g = min(max(g, 0), 1)
        b = min(max(b, 0), 1)

        if blackPoint != 0 || whitePoint != 1 {
            let span = max(whitePoint - blackPoint, 0.05)
            r = min(max((r - blackPoint) / span, 0), 1)
            g = min(max((g - blackPoint) / span, 0), 1)
            b = min(max((b - blackPoint) / span, 0), 1)
        }

        if fade > 0.001 {
            r = r * (1 - fade) + fade * 0.85
            g = g * (1 - fade) + fade * 0.85
            b = b * (1 - fade) + fade * 0.85
        }

        let toneLuma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        let sw = (1 - toneLuma) * (1 - toneLuma)
        let hw = toneLuma * toneLuma
        r += shadowTint[0] * sw + highlightTint[0] * hw
        g += shadowTint[1] * sw + highlightTint[1] * hw
        b += shadowTint[2] * sw + highlightTint[2] * hw
        if wheelsActive {
            let mw = 4 * toneLuma * (1 - toneLuma)
            r += wheelS[0] * sw + wheelM[0] * mw + wheelH[0] * hw
            g += wheelS[1] * sw + wheelM[1] * mw + wheelH[1] * hw
            b += wheelS[2] * sw + wheelM[2] * mw + wheelH[2] * hw
        }
        r = min(max(r, 0), 1)
        g = min(max(g, 0), 1)
        b = min(max(b, 0), 1)

        if mixerActive {
            let nr = mixer[0] * r + mixer[1] * g + mixer[2] * b
            let ng = mixer[3] * r + mixer[4] * g + mixer[5] * b
            let nb = mixer[6] * r + mixer[7] * g + mixer[8] * b
            r = min(max(nr, 0), 1)
            g = min(max(ng, 0), 1)
            b = min(max(nb, 0), 1)
        }

        let gray = 0.2126 * r + 0.7152 * g + 0.0722 * b
        if abs(saturation) > 0.001 {
            let k = 1 + saturation
            r = gray + (r - gray) * k
            g = gray + (g - gray) * k
            b = gray + (b - gray) * k
        }
        if abs(vibrance) > 0.001 {
            let mx = max(r, max(g, b))
            let mn = min(r, min(g, b))
            let k = 1 + vibrance * (1 - (mx - mn))
            r = gray + (r - gray) * k
            g = gray + (g - gray) * k
            b = gray + (b - gray) * k
        }
        if monochrome > 0.001 {
            let cr = min(max(r, 0), 1)
            let cg = min(max(g, 0), 1)
            let cb = min(max(b, 0), 1)
            let v = cr * bw[0] + cg * bw[1] + cb * bw[2]
            r = cr + (v - cr) * monochrome
            g = cg + (v - cg) * monochrome
            b = cb + (v - cb) * monochrome
        }
        r = min(max(r, 0), 1)
        g = min(max(g, 0), 1)
        b = min(max(b, 0), 1)

        if hsl.active {
            let o = hsl.apply(r, g, b)
            r = o.0
            g = o.1
            b = o.2
        }

        if curvesActive {
            r = CurvesLUT.lookup(curveMaster, CurvesLUT.lookup(curveR, r))
            g = CurvesLUT.lookup(curveMaster, CurvesLUT.lookup(curveG, g))
            b = CurvesLUT.lookup(curveMaster, CurvesLUT.lookup(curveB, b))
        }
        return (min(max(r, 0), 1), min(max(g, 0), 1), min(max(b, 0), 1))
    }
}

enum ToneCube {
    static func data(_ math: ToneMath, dimension n: Int) -> Data {
        var floats = [Float](repeating: 0, count: n * n * n * 4)
        let scale = 1 / Float(n - 1)
        var idx = 0
        for bi in 0..<n {
            let b = Float(bi) * scale
            for gi in 0..<n {
                let g = Float(gi) * scale
                for ri in 0..<n {
                    let r = Float(ri) * scale
                    let o = math.apply(r, g, b)
                    floats[idx] = o.0
                    floats[idx + 1] = o.1
                    floats[idx + 2] = o.2
                    floats[idx + 3] = 1
                    idx += 4
                }
            }
        }
        return floats.withUnsafeBufferPointer { Data(buffer: $0) }
    }

    static func apply(_ settings: ToneSettings, to image: CIImage, dimension: Int) -> CIImage {
        let math = ToneMath(settings)
        let cube = data(math, dimension: dimension)
        let cs: CGColorSpace = CGColorSpace(name: CGColorSpace.displayP3) ?? CGColorSpace(name: CGColorSpace.sRGB)!
        return image.applyingFilter("CIColorCubeWithColorSpace", parameters: [
            "inputCubeDimension": dimension,
            "inputCubeData": cube,
            "inputColorSpace": cs
        ])
    }

    static func isIdentity(_ s: ToneSettings) -> Bool {
        let g = s.grade
        let values: [Double] = [
            g.exposure, g.contrast, g.highlights, g.shadows, g.temperature, g.tint,
            g.saturation, g.fade, g.shadowTintR, g.shadowTintG, g.shadowTintB,
            g.highlightTintR, g.highlightTintG, g.highlightTintB, g.monochrome,
            s.whites, s.blacks, s.vibrance,
            s.wheelShadows.strength, s.wheelMids.strength, s.wheelHighs.strength
        ]
        for v in values where v != 0 { return false }
        if s.mixer != [1, 0, 0, 0, 1, 0, 0, 0, 1] { return false }
        return s.curves.isIdentity && s.hsl.isIdentity
    }
}
