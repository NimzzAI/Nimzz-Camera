import SwiftUI

struct LightPanel: View {
    @ObservedObject var session: EditSession

    var body: some View {
        VStack(spacing: 8) {
            session.slider(L("light.exposure"), \.light.exposure, -2...2, format: formatEV)
            session.slider(L("light.contrast"), \.light.contrast, -1...1, format: formatSigned)
            session.slider(L("light.highlights"), \.light.highlights, -1...1, format: formatSigned)
            session.slider(L("light.shadows"), \.light.shadows, -1...1, format: formatSigned)
            session.slider(L("light.whites"), \.light.whites, -1...1, format: formatSigned)
            session.slider(L("light.blacks"), \.light.blacks, -1...1, format: formatSigned)
            session.slider(L("light.sharpness"), \.light.sharpness, 0...1)
        }
    }
}
