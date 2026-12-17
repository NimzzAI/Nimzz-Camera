import Foundation

enum PresetCategory: String, CaseIterable {
    case sensor = "Sensor"
    case leica = "Leica Inspired"
    case sony = "Sony Inspired"
    case filmStock = "Film Stock"
    case filmSim = "Film Sim"
    case vintage = "Vintage"
    case cinematic = "Cinematic"
    case blackWhite = "Black & White"
    case tonal = "Tonal"

    var title: String {
        switch self {
        case .sensor: return L("cat.sensor")
        case .leica: return L("cat.leica")
        case .sony: return L("cat.sony")
        case .filmStock: return L("cat.film_stock")
        case .filmSim: return L("cat.film_sim")
        case .vintage: return L("cat.vintage")
        case .cinematic: return L("cat.cinematic")
        case .blackWhite: return L("cat.bw")
        case .tonal: return L("cat.tonal")
        }
    }
}

struct FilterPreset: Identifiable, Equatable {
    let id: String
    let name: String
    let shortCode: String
    let category: PresetCategory
    let params: ColorGradeParams
}

enum Presets {
    static let originalID = "builtin_original"

    static let list: [FilterPreset] = [
        FilterPreset(id: originalID, name: "Original", shortCode: "STD", category: .sensor, params: ColorGradeParams()),
        FilterPreset(id: "builtin_leica_cinema", name: "Leica Chrome", shortCode: "L-CH", category: .leica,
                     params: ColorGradeParams(exposure: 0.04, contrast: 0.26, highlights: -0.18, shadows: -0.14,
                                              temperature: 0.06, tint: -0.02, saturation: -0.06, sharpness: 0.28,
                                              grain: 0.08, vignette: 0.34,
                                              shadowTintR: -0.02, shadowTintG: 0.01, shadowTintB: 0.04,
                                              highlightTintR: 0.04, highlightTintG: 0.02, highlightTintB: -0.02)),
        FilterPreset(id: "builtin_sony_natural", name: "Sony Natural", shortCode: "S-NT", category: .sony,
                     params: ColorGradeParams(exposure: 0.03, contrast: 0.08, highlights: -0.12, shadows: 0.14,
                                              temperature: -0.02, tint: 0.01, saturation: 0.08, sharpness: 0.22,
                                              vignette: 0.08)),
        FilterPreset(id: "builtin_portra_400", name: "Portra 400", shortCode: "P400", category: .filmStock,
                     params: ColorGradeParams(exposure: 0.12, contrast: -0.04, highlights: -0.24, shadows: 0.22,
                                              temperature: 0.22, tint: 0.06, saturation: -0.08, sharpness: 0.08,
                                              grain: 0.22, vignette: 0.16, fade: 0.06,
                                              shadowTintR: 0.03, shadowTintG: 0.01, shadowTintB: -0.02,
                                              highlightTintR: 0.06, highlightTintG: 0.04, highlightTintB: -0.03)),
        FilterPreset(id: "builtin_fuji_classic", name: "Fuji Classic", shortCode: "F-CC", category: .filmSim,
                     params: ColorGradeParams(exposure: 0.0, contrast: 0.20, highlights: -0.14, shadows: 0.08,
                                              temperature: -0.06, tint: -0.05, saturation: -0.18, sharpness: 0.18,
                                              grain: 0.16, vignette: 0.20, fade: 0.04,
                                              shadowTintR: -0.04, shadowTintG: 0.03, shadowTintB: 0.05,
                                              highlightTintR: 0.04, highlightTintG: 0.03, highlightTintB: -0.01)),
        FilterPreset(id: "builtin_fuji_velvia", name: "Vivid Slide", shortCode: "V-SL", category: .filmSim,
                     params: ColorGradeParams(exposure: 0.02, contrast: 0.28, highlights: -0.10, shadows: -0.10,
                                              temperature: 0.05, tint: 0.05, saturation: 0.36, sharpness: 0.26,
                                              grain: 0.06, vignette: 0.18)),
        FilterPreset(id: "builtin_vintage_analog", name: "Analog 78", shortCode: "AN78", category: .vintage,
                     params: ColorGradeParams(exposure: 0.06, contrast: -0.08, highlights: -0.22, shadows: 0.18,
                                              temperature: 0.28, tint: -0.08, saturation: -0.22, sharpness: 0.0,
                                              grain: 0.36, vignette: 0.42, fade: 0.14,
                                              shadowTintR: -0.02, shadowTintG: 0.04, shadowTintB: 0.03,
                                              highlightTintR: 0.09, highlightTintG: 0.05, highlightTintB: -0.05)),
        FilterPreset(id: "builtin_moody_cinema", name: "Noir Cinema", shortCode: "NOIR", category: .cinematic,
                     params: ColorGradeParams(exposure: -0.14, contrast: 0.34, highlights: -0.26, shadows: -0.20,
                                              temperature: -0.14, tint: -0.04, saturation: -0.24, sharpness: 0.22,
                                              grain: 0.18, vignette: 0.48, fade: 0.05,
                                              shadowTintR: -0.07, shadowTintG: 0.02, shadowTintB: 0.09,
                                              highlightTintR: 0.08, highlightTintG: 0.04, highlightTintB: -0.05)),
        FilterPreset(id: "builtin_monochrom", name: "M-Mono B&W", shortCode: "MONO", category: .blackWhite,
                     params: ColorGradeParams(exposure: 0.04, contrast: 0.38, highlights: -0.12, shadows: -0.16,
                                              sharpness: 0.32, grain: 0.24, vignette: 0.32, fade: 0.03,
                                              monochrome: 1.0, bwWeightR: 0.42, bwWeightG: 0.44, bwWeightB: 0.14)),
        FilterPreset(id: "builtin_warm_golden", name: "Golden Hour", shortCode: "WARM", category: .tonal,
                     params: ColorGradeParams(exposure: 0.08, contrast: 0.10, highlights: -0.16, shadows: 0.12,
                                              temperature: 0.40, tint: 0.04, saturation: 0.10, sharpness: 0.10,
                                              grain: 0.10, vignette: 0.20,
                                              highlightTintR: 0.08, highlightTintG: 0.04, highlightTintB: -0.06)),
        FilterPreset(id: "builtin_cool_arctic", name: "Arctic Slate", shortCode: "COOL", category: .tonal,
                     params: ColorGradeParams(exposure: 0.02, contrast: 0.14, highlights: -0.10, shadows: 0.06,
                                              temperature: -0.36, tint: 0.02, saturation: -0.12, sharpness: 0.20,
                                              grain: 0.08, vignette: 0.22,
                                              shadowTintR: -0.05, shadowTintG: 0.01, shadowTintB: 0.08))
    ]

    static func find(_ id: String) -> FilterPreset {
        for p in list where p.id == id { return p }
        return list[0]
    }

    static var categories: [PresetCategory] {
        return PresetCategory.allCases.filter { $0 != .sensor }
    }

    static func presets(in category: PresetCategory?) -> [FilterPreset] {
        guard let category = category else { return list }
        var out: [FilterPreset] = [list[0]]
        for p in list where p.category == category && p.id != originalID { out.append(p) }
        return out
    }
}
