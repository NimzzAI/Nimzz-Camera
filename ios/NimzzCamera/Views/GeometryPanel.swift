import SwiftUI

struct GeometryPanel: View {
    @ObservedObject var session: EditSession

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(CropAspect.allCases, id: \.self) { a in
                        NZChip(title: a.title, selected: session.recipe.geometry.aspect == a) {
                            session.apply { r in
                                r.geometry.aspect = a
                                r.geometry.panX = 0
                                r.geometry.panY = 0
                            }
                        }
                    }
                }
            }
            session.slider(L("geo.zoom"), \.geometry.zoom, 1...3, neutral: 1, format: formatDegrees)
            session.slider(L("geo.pan_x"), \.geometry.panX, -1...1, format: formatSigned)
            session.slider(L("geo.pan_y"), \.geometry.panY, -1...1, format: formatSigned)
            session.slider(L("geo.straighten"), \.geometry.straighten, -45...45, format: formatDegrees)
            HStack(spacing: 8) {
                NZPrimaryButton(title: L("geo.rotate_left"), icon: "rotate-left", filled: false) {
                    session.apply { $0.geometry.rotate90 = ($0.geometry.rotate90 + 3) % 4 }
                }
                NZPrimaryButton(title: L("geo.rotate_right"), icon: "rotate-right", filled: false) {
                    session.apply { $0.geometry.rotate90 = ($0.geometry.rotate90 + 1) % 4 }
                }
            }
            HStack(spacing: 8) {
                NZPrimaryButton(title: L("geo.flip_h"), icon: "left-right", filled: false) {
                    session.apply { $0.geometry.flipH.toggle() }
                }
                NZPrimaryButton(title: L("geo.flip_v"), icon: "up-down", filled: false) {
                    session.apply { $0.geometry.flipV.toggle() }
                }
            }
            NZSectionTitle(title: L("geo.perspective"))
            session.slider(L("geo.keystone_v"), \.geometry.keystoneV, -1...1, format: formatSigned)
            session.slider(L("geo.keystone_h"), \.geometry.keystoneH, -1...1, format: formatSigned)
        }
    }
}
