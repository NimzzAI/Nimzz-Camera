import Foundation

struct HSLMixer {
    static let centers: [Float] = [0, 30, 60, 120, 180, 240, 270, 300]
    static let halfWidths: [Float] = [35, 30, 40, 55, 55, 45, 35, 50]

    let hue: [Float]
    let sat: [Float]
    let lum: [Float]
    let active: Bool

    init(_ adjust: HSLAdjust) {
        var h = [Float](repeating: 0, count: 8)
        var s = [Float](repeating: 0, count: 8)
        var l = [Float](repeating: 0, count: 8)
        for i in 0..<8 where i < adjust.bands.count {
            h[i] = Float(adjust.bands[i].hue)
            s[i] = Float(adjust.bands[i].sat)
            l[i] = Float(adjust.bands[i].lum)
        }
        hue = h
        sat = s
        lum = l
        active = !adjust.isIdentity
    }

    func apply(_ r: Float, _ g: Float, _ b: Float) -> (Float, Float, Float) {
        if !active { return (r, g, b) }
        let hsl = HSLMixer.rgbToHSL(r, g, b)
        var h = hsl.0
        let s = hsl.1
        var l = hsl.2
        if s < 0.01 { return (r, g, b) }
        var dh: Float = 0
        var ds: Float = 0
        var dl: Float = 0
        for i in 0..<8 {
            var d = abs(h - HSLMixer.centers[i])
            if d > 180 { d = 360 - d }
            let hw = HSLMixer.halfWidths[i]
            if d < hw {
                let w = 0.5 * (1 + cosf(Float.pi * d / hw))
                dh += w * hue[i]
                ds += w * sat[i]
                dl += w * lum[i]
            }
        }
        let chroma = min(1, s * 1.5)
        h = h + dh * 30 * chroma
        if h < 0 { h += 360 }
        if h >= 360 { h -= 360 }
        let ns = min(max(s * (1 + ds * chroma), 0), 1)
        l = min(max(l + dl * 0.25 * chroma, 0), 1)
        return HSLMixer.hslToRGB(h, ns, l)
    }

    static func rgbToHSL(_ r: Float, _ g: Float, _ b: Float) -> (Float, Float, Float) {
        let mx = max(r, max(g, b))
        let mn = min(r, min(g, b))
        let l = (mx + mn) / 2
        let d = mx - mn
        if d < 1e-6 { return (0, 0, l) }
        let s = l > 0.5 ? d / (2 - mx - mn) : d / (mx + mn)
        var h: Float
        if mx == r {
            h = (g - b) / d + (g < b ? 6 : 0)
        } else if mx == g {
            h = (b - r) / d + 2
        } else {
            h = (r - g) / d + 4
        }
        return (h * 60, s, l)
    }

    static func hslToRGB(_ h: Float, _ s: Float, _ l: Float) -> (Float, Float, Float) {
        if s < 1e-6 { return (l, l, l) }
        let q = l < 0.5 ? l * (1 + s) : l + s - l * s
        let p = 2 * l - q
        let hk = h / 360
        return (channel(p, q, hk + 1.0 / 3.0), channel(p, q, hk), channel(p, q, hk - 1.0 / 3.0))
    }

    private static func channel(_ p: Float, _ q: Float, _ tIn: Float) -> Float {
        var t = tIn
        if t < 0 { t += 1 }
        if t > 1 { t -= 1 }
        if t < 1.0 / 6.0 { return p + (q - p) * 6 * t }
        if t < 0.5 { return q }
        if t < 2.0 / 3.0 { return p + (q - p) * (2.0 / 3.0 - t) * 6 }
        return p
    }
}
