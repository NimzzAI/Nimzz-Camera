import Foundation
import CoreGraphics

struct RGBAColor: Codable, Equatable {
    var r: Double = 1
    var g: Double = 1
    var b: Double = 1
    var a: Double = 1
}

struct LightAdjust: Codable, Equatable {
    var exposure: Double = 0
    var contrast: Double = 0
    var highlights: Double = 0
    var shadows: Double = 0
    var whites: Double = 0
    var blacks: Double = 0
    var sharpness: Double = 0
}

struct WheelAdjust: Codable, Equatable {
    var hue: Double = 0
    var strength: Double = 0
}

struct ColorAdjust: Codable, Equatable {
    var temperature: Double = 0
    var tint: Double = 0
    var saturation: Double = 0
    var vibrance: Double = 0
    var mixer: [Double] = [1, 0, 0, 0, 1, 0, 0, 0, 1]
    var shadowsWheel = WheelAdjust()
    var midsWheel = WheelAdjust()
    var highsWheel = WheelAdjust()
    var splitShadowHue: Double = 220
    var splitShadowStrength: Double = 0
    var splitHighHue: Double = 40
    var splitHighStrength: Double = 0
}

struct CurvePoint: Codable, Equatable {
    var x: Double
    var y: Double
}

struct CurvesAdjust: Codable, Equatable {
    var master: [CurvePoint] = CurvesAdjust.identity
    var red: [CurvePoint] = CurvesAdjust.identity
    var green: [CurvePoint] = CurvesAdjust.identity
    var blue: [CurvePoint] = CurvesAdjust.identity

    static var identity: [CurvePoint] {
        return [CurvePoint(x: 0, y: 0), CurvePoint(x: 1, y: 1)]
    }

    var isIdentity: Bool {
        let id = CurvesAdjust.identity
        return master == id && red == id && green == id && blue == id
    }
}

struct HSLBand: Codable, Equatable {
    var hue: Double = 0
    var sat: Double = 0
    var lum: Double = 0
}

struct HSLAdjust: Codable, Equatable {
    var bands: [HSLBand] = Array(repeating: HSLBand(), count: 8)

    var isIdentity: Bool {
        for b in bands where b.hue != 0 || b.sat != 0 || b.lum != 0 { return false }
        return true
    }
}

enum FrameStyle: String, Codable, CaseIterable {
    case none
    case strip35
    case instant
    case blackBorder

    var title: String {
        switch self {
        case .none: return L("frame.none")
        case .strip35: return L("frame.strip35")
        case .instant: return L("frame.instant")
        case .blackBorder: return L("frame.black")
        }
    }
}

enum CineGauge: String, Codable, CaseIterable {
    case none
    case super8
    case mm16
    case mm35
    case scope
    case mm65
    case imax

    var aspect: Double {
        switch self {
        case .none: return 0
        case .super8: return 4.0 / 3.0
        case .mm16: return 1.37
        case .mm35: return 1.85
        case .scope: return 2.39
        case .mm65: return 2.2
        case .imax: return 1.43
        }
    }

    var title: String {
        switch self {
        case .none: return L("gauge.none")
        case .super8: return "Super 8  4:3"
        case .mm16: return "16 mm  1.37"
        case .mm35: return "35 mm  1.85"
        case .scope: return "35 mm  2.39"
        case .mm65: return "65 mm  2.2"
        case .imax: return "IMAX  1.43"
        }
    }
}

struct EffectsAdjust: Codable, Equatable {
    var grainAmount: Double = 0
    var grainSize: Double = 1
    var halation: Double = 0
    var halationRadius: Double = 0.5
    var bloom: Double = 0
    var leakStrength: Double = 0
    var leakSeed: Int = 7
    var leakPosition: Double = 0.5
    var leakWarmth: Double = 0.8
    var vignette: Double = 0
    var frame: FrameStyle = .none
    var dateStamp: Bool = false
    var gauge: CineGauge = .none
}

enum LocalKind: String, Codable, CaseIterable {
    case linear
    case radial
    case brush

    var title: String {
        switch self {
        case .linear: return L("local.linear")
        case .radial: return L("local.radial")
        case .brush: return L("local.brush")
        }
    }
}

struct LocalLayer: Codable, Equatable, Identifiable {
    var id: String = UUID().uuidString
    var kind: LocalKind = .linear
    var enabled: Bool = true
    var invert: Bool = false
    var exposure: Double = 0
    var contrast: Double = 0
    var saturation: Double = 0
    var temperature: Double = 0
    var shadows: Double = 0
    var angle: Double = 90
    var position: Double = 0.5
    var feather: Double = 0.4
    var centerX: Double = 0.5
    var centerY: Double = 0.5
    var radius: Double = 0.35
    var hasMask: Bool = false
}

enum CropAspect: String, Codable, CaseIterable {
    case original
    case square
    case r4x5
    case r3x4
    case r2x3
    case r9x16
    case r16x9
    case r3x2
    case r4x3

    var ratio: Double {
        switch self {
        case .original: return 0
        case .square: return 1
        case .r4x5: return 4.0 / 5.0
        case .r3x4: return 3.0 / 4.0
        case .r2x3: return 2.0 / 3.0
        case .r9x16: return 9.0 / 16.0
        case .r16x9: return 16.0 / 9.0
        case .r3x2: return 3.0 / 2.0
        case .r4x3: return 4.0 / 3.0
        }
    }

    var title: String {
        switch self {
        case .original: return L("crop.original")
        case .square: return "1:1"
        case .r4x5: return "4:5"
        case .r3x4: return "3:4"
        case .r2x3: return "2:3"
        case .r9x16: return "9:16"
        case .r16x9: return "16:9"
        case .r3x2: return "3:2"
        case .r4x3: return "4:3"
        }
    }
}

struct GeometryAdjust: Codable, Equatable {
    var aspect: CropAspect = .original
    var zoom: Double = 1
    var panX: Double = 0
    var panY: Double = 0
    var straighten: Double = 0
    var rotate90: Int = 0
    var flipH: Bool = false
    var flipV: Bool = false
    var keystoneV: Double = 0
    var keystoneH: Double = 0
}

enum WatermarkFont: String, Codable, CaseIterable {
    case firaSans
    case mono
    case system
    case georgia
    case courier
    case avenir

    var fontName: String? {
        switch self {
        case .firaSans: return "FiraSans-Medium"
        case .mono: return "JetBrainsMono-Regular"
        case .system: return nil
        case .georgia: return "Georgia"
        case .courier: return "Courier-Bold"
        case .avenir: return "AvenirNext-Medium"
        }
    }

    var title: String {
        switch self {
        case .firaSans: return "Fira Sans"
        case .mono: return "JetBrains Mono"
        case .system: return "System"
        case .georgia: return "Georgia"
        case .courier: return "Courier"
        case .avenir: return "Avenir Next"
        }
    }
}

enum WatermarkPosition: String, Codable, CaseIterable {
    case topLeft
    case topCenter
    case topRight
    case center
    case bottomLeft
    case bottomCenter
    case bottomRight
    case custom

    var title: String {
        switch self {
        case .topLeft: return L("wm.top_left")
        case .topCenter: return L("wm.top_center")
        case .topRight: return L("wm.top_right")
        case .center: return L("wm.center")
        case .bottomLeft: return L("wm.bottom_left")
        case .bottomCenter: return L("wm.bottom_center")
        case .bottomRight: return L("wm.bottom_right")
        case .custom: return L("wm.custom")
        }
    }
}

struct WatermarkAdjust: Codable, Equatable {
    var enabled: Bool = false
    var text: String = "Nimzz"
    var font: WatermarkFont = .firaSans
    var size: Double = 0.035
    var opacity: Double = 0.85
    var color = RGBAColor()
    var position: WatermarkPosition = .bottomRight
    var x: Double = 0.5
    var y: Double = 0.9
    var showLogo: Bool = false
}

enum BlendChoice: String, Codable, CaseIterable {
    case screen
    case add
    case multiply
    case overlay

    var title: String {
        switch self {
        case .screen: return L("blend.screen")
        case .add: return L("blend.add")
        case .multiply: return L("blend.multiply")
        case .overlay: return L("blend.overlay")
        }
    }

    var filterName: String {
        switch self {
        case .screen: return "CIScreenBlendMode"
        case .add: return "CIAdditionCompositing"
        case .multiply: return "CIMultiplyBlendMode"
        case .overlay: return "CIOverlayBlendMode"
        }
    }
}

struct DoubleExposureAdjust: Codable, Equatable {
    var enabled: Bool = false
    var secondAssetID: String? = nil
    var mode: BlendChoice = .screen
    var opacity: Double = 0.5
    var scale: Double = 1
    var offsetX: Double = 0
    var offsetY: Double = 0
}

enum HalfFrameCanvas: String, Codable, CaseIterable {
    case classic
    case portrait45
    case portrait34

    var aspect: Double {
        switch self {
        case .classic: return 1.5
        case .portrait45: return 0.8
        case .portrait34: return 0.75
        }
    }

    var title: String {
        switch self {
        case .classic: return "3:2"
        case .portrait45: return "4:5"
        case .portrait34: return "3:4"
        }
    }
}

struct HalfFrameAdjust: Codable, Equatable {
    var enabled: Bool = false
    var secondAssetID: String? = nil
    var canvas: HalfFrameCanvas = .classic
    var gap: Double = 0.3
}

struct EditRecipe: Codable, Equatable {
    var filterID: String = Presets.originalID
    var filterIntensity: Double = 1
    var light = LightAdjust()
    var color = ColorAdjust()
    var curves = CurvesAdjust()
    var hsl = HSLAdjust()
    var effects = EffectsAdjust()
    var locals: [LocalLayer] = []
    var geometry = GeometryAdjust()
    var watermark = WatermarkAdjust()
    var doubleExposure = DoubleExposureAdjust()
    var halfFrame = HalfFrameAdjust()

    var isNeutral: Bool {
        return self == EditRecipe()
    }

    func portableCopy() -> EditRecipe {
        var r = self
        r.doubleExposure.secondAssetID = nil
        r.doubleExposure.enabled = false
        r.halfFrame.secondAssetID = nil
        r.halfFrame.enabled = false
        r.locals = r.locals.filter { $0.kind != .brush }
        return r
    }
}

struct SavedRecipe: Codable, Equatable, Identifiable {
    var id: String
    var name: String
    var created: Date
    var recipe: EditRecipe
}
