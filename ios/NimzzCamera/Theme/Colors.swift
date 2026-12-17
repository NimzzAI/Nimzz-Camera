import SwiftUI

extension Color {
    init(hex: UInt32, opacity: Double = 1) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: opacity)
    }
}

enum Theme {
    static let shutterBlack = Color(hex: 0x000000)
    static let chassis = Color(hex: 0x121213)
    static let surface = Color(hex: 0x1B1B1C)
    static let elevated = Color(hex: 0x262627)
    static let hairline = Color(hex: 0x38383A)
    static let paper = Color(hex: 0xF2F1EE)
    static let silver = Color(hex: 0xB9B8B3)
    static let muted = Color(hex: 0x8A8985)
    static let amber = Color(hex: 0xFFB020)
    static let record = Color(hex: 0xE5392F)
    static let level = Color(hex: 0x5FD38D)
    static let cyan = Color(hex: 0x56A8D8)
    static let filmBase = Color(hex: 0x0B0B0B)
    static let filmPerforation = Color(hex: 0x2B2B2D)
}

func L(_ key: String) -> String {
    return NSLocalizedString(key, comment: "")
}

func LF(_ key: String, _ args: CVarArg...) -> String {
    return String(format: NSLocalizedString(key, comment: ""), arguments: args)
}
