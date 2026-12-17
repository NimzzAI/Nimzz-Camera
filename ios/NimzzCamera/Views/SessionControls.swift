import SwiftUI

extension EditSession {
    func slider(_ title: String, _ keyPath: WritableKeyPath<EditRecipe, Double>, _ range: ClosedRange<Double>,
                neutral: Double = 0, format: @escaping (Double) -> String = { String(Int(($0 * 100).rounded())) }) -> NZSlider {
        return NZSlider(title: title, value: binding(keyPath), range: range, neutral: neutral, format: format,
                        onEditingChanged: { began in self.editing(began) })
    }
}

func formatEV(_ v: Double) -> String {
    return String(format: "%+.1f", v)
}

func formatDegrees(_ v: Double) -> String {
    return String(format: "%.1f", v)
}

func formatSigned(_ v: Double) -> String {
    return String(format: "%+d", Int((v * 100).rounded()))
}
