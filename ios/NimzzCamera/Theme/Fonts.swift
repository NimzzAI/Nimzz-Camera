import SwiftUI

enum NZFont {
    static func regular(_ size: CGFloat) -> Font {
        return Font.custom("FiraSans-Regular", fixedSize: size)
    }

    static func medium(_ size: CGFloat) -> Font {
        return Font.custom("FiraSans-Medium", fixedSize: size)
    }

    static func semibold(_ size: CGFloat) -> Font {
        return Font.custom("FiraSans-SemiBold", fixedSize: size)
    }

    static func mono(_ size: CGFloat) -> Font {
        return Font.custom("JetBrainsMono-Regular", fixedSize: size)
    }
}
