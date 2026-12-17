import CoreImage
import CoreGraphics

enum GeometryStage {
    static func apply(_ input: CIImage, _ g: GeometryAdjust) -> CIImage {
        var img = input.normalizedOrigin()
        if g == GeometryAdjust() { return img }

        var w = img.extent.width
        var h = img.extent.height

        if g.flipH {
            let t = CGAffineTransform(scaleX: -1, y: 1).translatedBy(x: -w, y: 0)
            img = img.transformed(by: t).normalizedOrigin()
        }
        if g.flipV {
            let t = CGAffineTransform(scaleX: 1, y: -1).translatedBy(x: 0, y: -h)
            img = img.transformed(by: t).normalizedOrigin()
        }

        let quarter: Int = ((g.rotate90 % 4) + 4) % 4
        if quarter == 1 {
            img = img.transformed(by: CGAffineTransform(a: 0, b: 1, c: -1, d: 0, tx: 0, ty: 0)).normalizedOrigin()
        } else if quarter == 2 {
            img = img.transformed(by: CGAffineTransform(a: -1, b: 0, c: 0, d: -1, tx: 0, ty: 0)).normalizedOrigin()
        } else if quarter == 3 {
            img = img.transformed(by: CGAffineTransform(a: 0, b: -1, c: 1, d: 0, tx: 0, ty: 0)).normalizedOrigin()
        }
        w = img.extent.width
        h = img.extent.height

        var fill: CGFloat = 1

        let kv = CGFloat(abs(g.keystoneV)) * 0.25
        if kv > 0.0005 {
            if g.keystoneV > 0 {
                img = perspective(img, tl: CGPoint(x: kv * w, y: h), tr: CGPoint(x: (1 - kv) * w, y: h),
                                  br: CGPoint(x: w, y: 0), bl: CGPoint(x: 0, y: 0))
            } else {
                img = perspective(img, tl: CGPoint(x: 0, y: h), tr: CGPoint(x: w, y: h),
                                  br: CGPoint(x: (1 - kv) * w, y: 0), bl: CGPoint(x: kv * w, y: 0))
            }
            fill *= (1 + kv) / (1 - kv)
        }
        let kh = CGFloat(abs(g.keystoneH)) * 0.25
        if kh > 0.0005 {
            if g.keystoneH > 0 {
                img = perspective(img, tl: CGPoint(x: 0, y: h), tr: CGPoint(x: w, y: (1 - kh) * h),
                                  br: CGPoint(x: w, y: kh * h), bl: CGPoint(x: 0, y: 0))
            } else {
                img = perspective(img, tl: CGPoint(x: 0, y: (1 - kh) * h), tr: CGPoint(x: w, y: h),
                                  br: CGPoint(x: w, y: 0), bl: CGPoint(x: 0, y: kh * h))
            }
            fill *= (1 + kh) / (1 - kh)
        }

        let theta = CGFloat(g.straighten) * CGFloat.pi / 180
        if abs(g.straighten) > 0.01 {
            let ratio = max(w / h, h / w)
            fill *= abs(cos(theta)) + abs(sin(theta)) * ratio
        }

        if fill > 1.0001 || abs(g.straighten) > 0.01 {
            var t = CGAffineTransform(translationX: -w / 2, y: -h / 2)
            t = t.concatenating(CGAffineTransform(scaleX: fill, y: fill))
            t = t.concatenating(CGAffineTransform(rotationAngle: -theta))
            t = t.concatenating(CGAffineTransform(translationX: w / 2, y: h / 2))
            img = img.transformed(by: t).cropped(to: CGRect(x: 0, y: 0, width: w, height: h))
        }

        var cw = w
        var ch = h
        let a = CGFloat(g.aspect.ratio)
        if a > 0 {
            if w / h > a {
                cw = h * a
                ch = h
            } else {
                cw = w
                ch = w / a
            }
        }
        let z = CGFloat(max(1, g.zoom))
        cw = cw / z
        ch = ch / z
        let slackX = (w - cw) / 2
        let slackY = (h - ch) / 2
        let rect = CGRect(x: slackX + CGFloat(g.panX) * slackX,
                          y: slackY + CGFloat(g.panY) * slackY,
                          width: cw, height: ch).integral
        if rect.width < 2 || rect.height < 2 { return img.normalizedOrigin() }
        return img.cropped(to: rect).normalizedOrigin()
    }

    private static func perspective(_ img: CIImage, tl: CGPoint, tr: CGPoint, br: CGPoint, bl: CGPoint) -> CIImage {
        return img.applyingFilter("CIPerspectiveTransform", parameters: [
            "inputTopLeft": CIVector(cgPoint: tl),
            "inputTopRight": CIVector(cgPoint: tr),
            "inputBottomRight": CIVector(cgPoint: br),
            "inputBottomLeft": CIVector(cgPoint: bl)
        ]).normalizedOrigin()
    }
}
