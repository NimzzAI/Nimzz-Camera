import SwiftUI
import PhotosUI

struct CombinePanel: View {
    @ObservedObject var session: EditSession
    let half: Bool

    @State private var item: PhotosPickerItem? = nil
    @State private var note: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if half {
                NZToggleRow(title: L("combine.enable_half"), isOn: session.discrete(\.halfFrame.enabled))
            } else {
                NZToggleRow(title: L("combine.enable_double"), isOn: session.discrete(\.doubleExposure.enabled))
            }
            HStack(spacing: 12) {
                thumb
                PhotosPicker(selection: $item, matching: .images, photoLibrary: .shared()) {
                    HStack(spacing: 8) {
                        FAIcon("image", size: 15)
                        Text(half ? L("combine.pick_second") : L("combine.pick_overlay"))
                            .font(NZFont.semibold(14))
                            .foregroundColor(Theme.paper)
                    }
                    .padding(.horizontal, 16)
                    .frame(minHeight: 44)
                    .frame(maxWidth: .infinity)
                    .background(RoundedRectangle(cornerRadius: 12).fill(Theme.surface))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Theme.hairline, lineWidth: 1))
                }
            }
            if let note = note {
                Text(note)
                    .font(NZFont.regular(11))
                    .foregroundColor(Theme.amber)
            }
            if half {
                halfControls
            } else {
                doubleControls
            }
        }
        .onChange(of: item) { newItem in handle(newItem) }
    }

    @ViewBuilder
    private var thumb: some View {
        let img: UIImage? = half ? session.halfThumb : session.secondaryThumb
        ZStack {
            Theme.surface
            if let img = img {
                Image(uiImage: img).resizable().scaledToFill()
            } else {
                FAIcon("images", size: 16, color: Theme.muted)
            }
        }
        .frame(width: 54, height: 54)
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }

    @ViewBuilder
    private var doubleControls: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(BlendChoice.allCases, id: \.self) { m in
                    NZChip(title: m.title, selected: session.recipe.doubleExposure.mode == m) {
                        session.apply { $0.doubleExposure.mode = m }
                    }
                }
            }
        }
        session.slider(L("combine.opacity"), \.doubleExposure.opacity, 0...1, neutral: 0.5)
        session.slider(L("combine.scale"), \.doubleExposure.scale, 0.5...2, neutral: 1, format: formatDegrees)
        session.slider(L("combine.offset_x"), \.doubleExposure.offsetX, -1...1, format: formatSigned)
        session.slider(L("combine.offset_y"), \.doubleExposure.offsetY, -1...1, format: formatSigned)
    }

    @ViewBuilder
    private var halfControls: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(HalfFrameCanvas.allCases, id: \.self) { c in
                    NZChip(title: c.title, selected: session.recipe.halfFrame.canvas == c) {
                        session.apply { $0.halfFrame.canvas = c }
                    }
                }
            }
        }
        session.slider(L("combine.gap"), \.halfFrame.gap, 0...1, neutral: 0.3)
    }

    private func handle(_ newItem: PhotosPickerItem?) {
        guard let newItem = newItem else { return }
        item = nil
        if let id = newItem.itemIdentifier, PhotoLibraryService.shared.fetchAsset(identifier: id) != nil {
            note = nil
            session.setSecondary(identifier: id, half: half)
        } else {
            note = L("combine.not_accessible")
        }
    }
}
