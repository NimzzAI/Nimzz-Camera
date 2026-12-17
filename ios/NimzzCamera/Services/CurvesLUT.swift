import Foundation

enum CurvesLUT {
    static func table(_ points: [CurvePoint], size: Int = 256) -> [Float] {
        var pts = points.sorted { $0.x < $1.x }
        if pts.count < 2 { pts = CurvesAdjust.identity }
        let n = pts.count
        var xs = [Double](repeating: 0, count: n)
        var ys = [Double](repeating: 0, count: n)
        for i in 0..<n {
            xs[i] = pts[i].x
            ys[i] = pts[i].y
        }
        var slopes = [Double](repeating: 0, count: max(n - 1, 1))
        for i in 0..<(n - 1) {
            let dx = max(xs[i + 1] - xs[i], 1e-6)
            slopes[i] = (ys[i + 1] - ys[i]) / dx
        }
        var m = [Double](repeating: 0, count: n)
        m[0] = slopes[0]
        m[n - 1] = slopes[n - 2]
        if n > 2 {
            for i in 1..<(n - 1) {
                if slopes[i - 1] * slopes[i] <= 0 {
                    m[i] = 0
                } else {
                    m[i] = (slopes[i - 1] + slopes[i]) / 2
                }
            }
            for i in 0..<(n - 1) {
                if abs(slopes[i]) < 1e-9 {
                    m[i] = 0
                    m[i + 1] = 0
                } else {
                    let a = m[i] / slopes[i]
                    let b = m[i + 1] / slopes[i]
                    let s = a * a + b * b
                    if s > 9 {
                        let t = 3 / s.squareRoot()
                        m[i] = t * a * slopes[i]
                        m[i + 1] = t * b * slopes[i]
                    }
                }
            }
        }
        var out = [Float](repeating: 0, count: size)
        var seg = 0
        for i in 0..<size {
            let x = Double(i) / Double(size - 1)
            while seg < n - 2 && x > xs[seg + 1] { seg += 1 }
            var y: Double
            if x <= xs[0] {
                y = ys[0]
            } else if x >= xs[n - 1] {
                y = ys[n - 1]
            } else {
                let h = max(xs[seg + 1] - xs[seg], 1e-6)
                let t = (x - xs[seg]) / h
                let t2 = t * t
                let t3 = t2 * t
                let h00 = 2 * t3 - 3 * t2 + 1
                let h10 = t3 - 2 * t2 + t
                let h01 = -2 * t3 + 3 * t2
                let h11 = t3 - t2
                y = h00 * ys[seg] + h10 * h * m[seg] + h01 * ys[seg + 1] + h11 * h * m[seg + 1]
            }
            out[i] = Float(min(max(y, 0), 1))
        }
        return out
    }

    static func lookup(_ table: [Float], _ v: Float) -> Float {
        let last = table.count - 1
        let p = min(max(v, 0), 1) * Float(last)
        let i = Int(p)
        if i >= last { return table[last] }
        let f = p - Float(i)
        return table[i] * (1 - f) + table[i + 1] * f
    }
}
