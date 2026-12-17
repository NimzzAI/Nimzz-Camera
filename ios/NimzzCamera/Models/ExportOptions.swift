import Foundation

enum ExportFormat: String, CaseIterable {
    case jpeg
    case heic

    var title: String {
        switch self {
        case .jpeg: return "JPEG"
        case .heic: return "HEIC"
        }
    }

    var fileExtension: String {
        switch self {
        case .jpeg: return "jpg"
        case .heic: return "heic"
        }
    }

    var typeIdentifier: String {
        switch self {
        case .jpeg: return "public.jpeg"
        case .heic: return "public.heic"
        }
    }
}

enum ExportMaxSide: Int, CaseIterable {
    case original = 0
    case side4096 = 4096
    case side2048 = 2048

    var title: String {
        switch self {
        case .original: return L("export.original")
        case .side4096: return "4096"
        case .side2048: return "2048"
        }
    }
}

struct ExportOptions: Equatable {
    var format: ExportFormat = .jpeg
    var quality: Double = 0.9
    var maxSide: ExportMaxSide = .original
    var displayP3: Bool = true

    static let formatKey = "export.format"
    static let qualityKey = "export.quality"
    static let maxSideKey = "export.maxSide"
    static let p3Key = "export.p3"

    func saveAsDefaults() {
        let d = UserDefaults.standard
        d.set(format.rawValue, forKey: ExportOptions.formatKey)
        d.set(quality, forKey: ExportOptions.qualityKey)
        d.set(maxSide.rawValue, forKey: ExportOptions.maxSideKey)
        d.set(displayP3, forKey: ExportOptions.p3Key)
    }

    static func fromDefaults() -> ExportOptions {
        let d = UserDefaults.standard
        var o = ExportOptions()
        if let s = d.string(forKey: formatKey), let f = ExportFormat(rawValue: s) { o.format = f }
        if d.object(forKey: qualityKey) != nil { o.quality = d.double(forKey: qualityKey) }
        if d.object(forKey: maxSideKey) != nil, let m = ExportMaxSide(rawValue: d.integer(forKey: maxSideKey)) { o.maxSide = m }
        if d.object(forKey: p3Key) != nil { o.displayP3 = d.bool(forKey: p3Key) }
        return o
    }
}
