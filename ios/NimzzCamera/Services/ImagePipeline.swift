import CoreImage
import CoreGraphics
import Metal
import UIKit

struct RenderInput {
    var source: CIImage
    var halfSecond: CIImage? = nil
    var secondary: CIImage? = nil
    var masks: [String: CIImage] = [:]
    var date: Date = Date()
    var frameNumber: Int = 1
}

final class ImagePipeline {
    static let shared = ImagePipeline()

    let context: CIContext

    private init() {
        let options: [CIContextOption: Any] = [CIContextOption.useSoftwareRenderer: false]
        if let device = MTLCreateSystemDefaultDevice() {
            context = CIContext(mtlDevice: device, options: options)
        } else {
            context = CIContext(options: options)
        }
    }

    static func userGrade(_ recipe: EditRecipe) -> ColorGradeParams {
        var d = ColorGradeParams()
        d.exposure = recipe.light.exposure
        d.contrast = recipe.light.contrast
        d.highlights = recipe.light.highlights
        d.shadows = recipe.light.shadows
        d.sharpness = recipe.light.sharpness
        d.temperature = recipe.color.temperature
        d.tint = recipe.color.tint
        d.saturation = recipe.color.saturation
        d.grain = recipe.effects.grainAmount
        d.vignette = recipe.effects.vignette
        let sh = hueTint(hue: recipe.color.splitShadowHue, strength: recipe.color.splitShadowStrength, scale: 0.25)
        let hi = hueTint(hue: recipe.color.splitHighHue, strength: recipe.color.splitHighStrength, scale: 0.25)
        d.shadowTintR = sh.0
        d.shadowTintG = sh.1
        d.shadowTintB = sh.2
        d.highlightTintR = hi.0
        d.highlightTintG = hi.1
        d.highlightTintB = hi.2
        return d
    }

    static func effectiveGrade(_ recipe: EditRecipe) -> ColorGradeParams {
        let preset = Presets.find(recipe.filterID)
        return preset.params.scaledBy(recipe.filterIntensity).combineWith(userGrade(recipe))
    }

    func renderCI(_ input: RenderInput, recipe: EditRecipe, longSideCap: CGFloat?) -> CIImage {
        var image = input.source.normalizedOrigin()
        if let cap = longSideCap { image = image.scaledToLongSide(cap) }

        if recipe.halfFrame.enabled, let second = input.halfSecond {
            image = CompositeStage.halfFrame(first: image, second: second, settings: recipe.halfFrame)
        }

        image = GeometryStage.apply(image, recipe.geometry)

        if recipe.doubleExposure.enabled, let second = input.secondary {
            image = CompositeStage.doubleExposure(base: image, second: second, settings: recipe.doubleExposure)
        }

        let extent = image.extent
        let unit = max(extent.width, extent.height) / 1000.0
        let grade = ImagePipeline.effectiveGrade(recipe)

        if grade.sharpness > 0.005 {
            image = image.applyingFilter("CISharpenLuminance", parameters: [
                "inputSharpness": CGFloat(grade.sharpness * 1.1),
                "inputRadius": max(0.8, unit * 1.2)
            ]).cropped(to: extent)
        }

        var tone = ToneSettings()
        tone.grade = grade
        tone.whites = recipe.light.whites
        tone.blacks = recipe.light.blacks
        tone.vibrance = recipe.color.vibrance
        tone.mixer = recipe.color.mixer
        tone.wheelShadows = recipe.color.shadowsWheel
        tone.wheelMids = recipe.color.midsWheel
        tone.wheelHighs = recipe.color.highsWheel
        tone.curves = recipe.curves
        tone.hsl = recipe.hsl
        if !ToneCube.isIdentity(tone) {
            image = ToneCube.apply(tone, to: image, dimension: 33)
        }

        if !recipe.locals.isEmpty {
            image = LocalMasks.apply(layers: recipe.locals, to: image, masks: input.masks)
        }

        image = EffectsStage.apply(image, effects: recipe.effects, grain: grade.grain, vignette: grade.vignette)
        return image
    }

    func colorSpace(displayP3: Bool) -> CGColorSpace {
        if displayP3, let p3 = CGColorSpace(name: CGColorSpace.displayP3) { return p3 }
        return CGColorSpace(name: CGColorSpace.sRGB)!
    }

    func renderCGImage(_ input: RenderInput, recipe: EditRecipe, longSideCap: CGFloat?, displayP3: Bool) -> CGImage? {
        let ci = renderCI(input, recipe: recipe, longSideCap: longSideCap)
        let cs = colorSpace(displayP3: displayP3)
        let extent = ci.extent
        guard extent.width >= 1, extent.height >= 1, extent.width.isFinite, extent.height.isFinite else { return nil }
        guard let cg = context.createCGImage(ci, from: extent, format: CIFormat.RGBA8, colorSpace: cs) else { return nil }
        let preset = Presets.find(recipe.filterID)
        return FinalCompositor.compose(cg, recipe: recipe, date: input.date, frameLabel: preset.shortCode,
                                       frameNumber: input.frameNumber, colorSpace: cs)
    }

    func thumbnail(source: CIImage, recipe: EditRecipe, side: CGFloat) -> UIImage? {
        let small = source.normalizedOrigin().scaledToLongSide(side * 1.4)
        let e = small.extent
        let sq = min(e.width, e.height)
        let crop = CGRect(x: e.minX + (e.width - sq) / 2, y: e.minY + (e.height - sq) / 2, width: sq, height: sq)
        let cropped = small.cropped(to: crop).normalizedOrigin()
        var input = RenderInput(source: cropped)
        input.frameNumber = 1
        var r = EditRecipe()
        r.filterID = recipe.filterID
        let ci = renderCI(input, recipe: r, longSideCap: nil)
        let cs = colorSpace(displayP3: false)
        guard let cg = context.createCGImage(ci, from: ci.extent, format: CIFormat.RGBA8, colorSpace: cs) else { return nil }
        return UIImage(cgImage: cg)
    }
}
