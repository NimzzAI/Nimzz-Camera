import SwiftUI

struct FilmPerforations: View {
    var holeWidth: CGFloat = 7
    var holeHeight: CGFloat = 5
    var pitch: CGFloat = 18

    var body: some View {
        GeometryReader { geo in
            let count: Int = max(1, Int(geo.size.width / pitch))
            HStack(spacing: pitch - holeWidth) {
                ForEach(0..<count, id: \.self) { _ in
                    RoundedRectangle(cornerRadius: holeHeight * 0.3)
                        .fill(Theme.filmPerforation)
                        .frame(width: holeWidth, height: holeHeight)
                }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .center)
        }
        .frame(height: holeHeight)
    }
}

struct FilmRail<Content: View>: View {
    let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        VStack(spacing: 0) {
            FilmPerforations()
                .padding(.top, 5)
                .padding(.bottom, 4)
            content
            FilmPerforations()
                .padding(.top, 4)
                .padding(.bottom, 5)
        }
        .background(Theme.filmBase)
    }
}
