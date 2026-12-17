import Foundation

struct ColorGradeParams: Codable, Equatable {
    var exposure: Double = 0
    var contrast: Double = 0
    var highlights: Double = 0
    var shadows: Double = 0
    var temperature: Double = 0
    var tint: Double = 0
    var saturation: Double = 0
    var sharpness: Double = 0
    var grain: Double = 0
    var vignette: Double = 0
    var fade: Double = 0
    var shadowTintR: Double = 0
    var shadowTintG: Double = 0
    var shadowTintB: Double = 0
    var highlightTintR: Double = 0
    var highlightTintG: Double = 0
    var highlightTintB: Double = 0
    var monochrome: Double = 0
    var bwWeightR: Double = 0.299
    var bwWeightG: Double = 0.587
    var bwWeightB: Double = 0.114

    func scaledBy(_ intensity: Double) -> ColorGradeParams {
        let t = min(max(intensity, 0), 1)
        if t <= 0.001 { return ColorGradeParams() }
        if t >= 0.999 { return self }
        var o = ColorGradeParams()
        o.exposure = exposure * t
        o.contrast = contrast * t
        o.highlights = highlights * t
        o.shadows = shadows * t
        o.temperature = temperature * t
        o.tint = tint * t
        o.saturation = saturation * t
        o.sharpness = sharpness * t
        o.grain = grain * t
        o.vignette = vignette * t
        o.fade = fade * t
        o.shadowTintR = shadowTintR * t
        o.shadowTintG = shadowTintG * t
        o.shadowTintB = shadowTintB * t
        o.highlightTintR = highlightTintR * t
        o.highlightTintG = highlightTintG * t
        o.highlightTintB = highlightTintB * t
        o.monochrome = monochrome * t
        o.bwWeightR = bwWeightR
        o.bwWeightG = bwWeightG
        o.bwWeightB = bwWeightB
        return o
    }

    func combineWith(_ d: ColorGradeParams) -> ColorGradeParams {
        var o = ColorGradeParams()
        o.exposure = clampValue(exposure + d.exposure, -2, 2)
        o.contrast = clampValue(contrast + d.contrast, -1, 1)
        o.highlights = clampValue(highlights + d.highlights, -1, 1)
        o.shadows = clampValue(shadows + d.shadows, -1, 1)
        o.temperature = clampValue(temperature + d.temperature, -1, 1)
        o.tint = clampValue(tint + d.tint, -1, 1)
        o.saturation = clampValue(saturation + d.saturation, -1, 1)
        o.sharpness = clampValue(sharpness + d.sharpness, 0, 1)
        o.grain = clampValue(grain + d.grain, 0, 1)
        o.vignette = clampValue(vignette + d.vignette, 0, 1)
        o.fade = clampValue(fade + d.fade, 0, 0.4)
        o.shadowTintR = clampValue(shadowTintR + d.shadowTintR, -0.25, 0.25)
        o.shadowTintG = clampValue(shadowTintG + d.shadowTintG, -0.25, 0.25)
        o.shadowTintB = clampValue(shadowTintB + d.shadowTintB, -0.25, 0.25)
        o.highlightTintR = clampValue(highlightTintR + d.highlightTintR, -0.25, 0.25)
        o.highlightTintG = clampValue(highlightTintG + d.highlightTintG, -0.25, 0.25)
        o.highlightTintB = clampValue(highlightTintB + d.highlightTintB, -0.25, 0.25)
        o.monochrome = clampValue(monochrome + d.monochrome, 0, 1)
        o.bwWeightR = bwWeightR
        o.bwWeightG = bwWeightG
        o.bwWeightB = bwWeightB
        return o
    }
}

func clampValue(_ v: Double, _ lo: Double, _ hi: Double) -> Double {
    return min(max(v, lo), hi)
}
