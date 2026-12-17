import SwiftUI

struct FAIcon: View {
    let name: String
    var size: CGFloat = 18
    var color: Color = Theme.paper

    init(_ name: String, size: CGFloat = 18, color: Color = Theme.paper) {
        self.name = name
        self.size = size
        self.color = color
    }

    var body: some View {
        Image("fa-" + name)
            .renderingMode(.template)
            .resizable()
            .scaledToFit()
            .frame(width: size, height: size)
            .foregroundColor(color)
    }
}
