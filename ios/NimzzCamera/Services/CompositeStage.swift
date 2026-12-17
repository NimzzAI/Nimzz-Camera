import CoreImage
import CoreGraphics

enum CompositeStage {
    static func fill(_ image: CIImage, into rect: CGRect, scale extra: CGFloat = 1, offset: CGPoint = .zero) -> CIImage {
        let n = image.normalizedOrigin()
        let e = n.extent
        if e.width < 1 || e.height < 1 { return n }
        let s = max(rect.width / e.width, rect.height / e.height) * extra
        let sw = e.width * s
        let sh = e.height * s
        let tx = rect.midX - sw / 2 + offset.x
        let ty = rect.midY - sh / 2 + offset.y
        let t = CGAffineTransform(scaleX: s, y: s).concatenating(CGAffineTransform(translationX: tx, y: ty))
        return n.transformed(by: t).cropped(to: rect)
    }

    static func halfFrame(first: CIImage, second: CIImage, settings: HalfFrameAdjust) -> CIImage {
        let longSide = max(first.extent.width, first.extent.height)
        let a = CGFloat(settings.canvas.aspect)
        var cw = longSide
        var ch = longSide
        if a >= 1 {
            ch = longSide / a
        } else {
            cw = longSide * a
        }
        cw = cw.rounded()
        ch = ch.rounded()
        let gap = (CGFloat(settings.gap) * 0.03 * longSide).rounded()
        let cellW = ((cw - gap) / 2).rounded()
        let canvasRect = CGRect(x: 0, y: 0, width: cw, height: ch)
        let left = CGRect(x: 0, y: 0, width: cellW, height: ch)
        let right = CGRect(x: cw - cellW, y: 0, width: cellW, height: ch)
        var canvas = CIImage(color: CIColor.raw(0.02, 0.02, 0.02, 1)).cropped(to: canvasRect)
        canvas = fill(first, into: left).composited(over: canvas)
        canvas = fill(second, into: right).composited(over: canvas)
        return canvas
    }

    static func doubleExposure(base: CIImage, second: CIImage, settings: DoubleExposureAdjust) -> CIImage {
        let rect = base.extent
        let offset = CGPoint(x: CGFloat(settings.offsetX) * rect.width * 0.5,
                             y: CGFloat(settings.offsetY) * rect.height * 0.5)
        let placed = fill(second, into: rect, scale: CGFloat(max(0.2, settings.scale)), offset: offset)
        let faded = placed.colorMatrix(r: [1, 0, 0, 0], g: [0, 1, 0, 0], b: [0, 0, 1, 0],
                                       a: [0, 0, 0, CGFloat(settings.opacity)])
        let top = faded.toGamma()
        let bottom = base.toGamma()
        let out = top.applyingFilter(settings.mode.filterName, parameters: ["inputBackgroundImage": bottom])
        return out.toLinear().cropped(to: rect).opaque()
    }
}
