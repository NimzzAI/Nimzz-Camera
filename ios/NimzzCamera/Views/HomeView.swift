import SwiftUI
import Photos
import PhotosUI

enum HomeRoute: Identifiable {
    case viewer(PHAsset)
    case editor(PHAsset)
    case camera

    var id: String {
        switch self {
        case .viewer(let a): return "viewer-" + a.localIdentifier
        case .editor(let a): return "editor-" + a.localIdentifier
        case .camera: return "camera"
        }
    }
}

struct HomeView: View {
    @ObservedObject private var library = PhotoLibraryService.shared
    @ObservedObject private var edits = EditStore.shared

    @State private var route: HomeRoute? = nil
    @State private var selecting = false
    @State private var selectedIDs: Set<String> = []
    @State private var showSettings = false
    @State private var showBatch = false
    @State private var pickerItem: PhotosPickerItem? = nil
    @State private var toast: String? = nil

    var body: some View {
        ZStack {
            Theme.shutterBlack.ignoresSafeArea()
            VStack(spacing: 0) {
                header
                sourceToggle
                content
                bottomBar
            }
            if let toast = toast {
                VStack {
                    Spacer()
                    NZToast(message: toast)
                        .padding(.bottom, 110)
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .onAppear { library.requestAccess() }
        .onChange(of: pickerItem) { item in handlePicked(item) }
        .fullScreenCover(item: $route) { r in
            routeContent(r)
        }
        .sheet(isPresented: $showSettings) {
            SettingsView()
        }
        .sheet(isPresented: $showBatch) {
            BatchExportView(assets: selectedAssets())
        }
    }

    @ViewBuilder
    private func routeContent(_ r: HomeRoute) -> some View {
        switch r {
        case .viewer(let asset):
            ViewerView(asset: asset, onEdit: { a in
                route = nil
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { route = .editor(a) }
            }, onClose: { route = nil })
        case .editor(let asset):
            EditorView(asset: asset, onClose: { route = nil })
        case .camera:
            CameraPicker(
                onImage: { image in
                    route = nil
                    library.saveImage(image) { id in
                        show(id != nil ? L("home.saved_album") : L("home.save_failed"))
                    }
                },
                onVideo: { url in
                    route = nil
                    library.saveVideo(at: url) { id in
                        show(id != nil ? L("home.saved_album") : L("home.save_failed"))
                    }
                },
                onCancel: { route = nil }
            )
            .ignoresSafeArea()
        }
    }

    private var header: some View {
        HStack(spacing: 8) {
            FAIcon("camera-retro", size: 20, color: Theme.paper)
            Text("Nimzz Camera")
                .font(NZFont.semibold(22))
                .foregroundColor(Theme.paper)
            Spacer()
            if library.hasAccess && library.count > 0 {
                Button(action: toggleSelecting) {
                    Text(selecting ? L("home.cancel") : L("home.select"))
                        .font(NZFont.medium(14))
                        .foregroundColor(selecting ? Theme.amber : Theme.silver)
                        .padding(.horizontal, 10)
                        .frame(minHeight: 44)
                }
                .buttonStyle(.plain)
            }
            NZIconButton(icon: "gear", size: 18, color: Theme.silver) { showSettings = true }
        }
        .padding(.horizontal, 16)
        .padding(.top, 4)
    }

    private var sourceToggle: some View {
        NZSegmented(items: [L("home.album"), L("home.all")],
                    selection: Binding<Int>(
                        get: { library.source.rawValue },
                        set: { library.source = LibrarySource(rawValue: $0) ?? .album }
                    ))
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
    }

    @ViewBuilder
    private var content: some View {
        if library.status == .notDetermined {
            messageView(text: L("home.permission_wait"), button: nil, action: {})
        } else if !library.hasAccess {
            messageView(text: L("home.permission_denied"), button: L("home.open_settings"), action: openSystemSettings)
        } else if library.count == 0 {
            messageView(text: library.source == .album ? L("home.empty_album") : L("home.empty_all"), button: nil, action: {})
        } else {
            grid
        }
    }

    private func messageView(text: String, button: String?, action: @escaping () -> Void) -> some View {
        VStack(spacing: 16) {
            Spacer()
            FAIcon("images", size: 34, color: Theme.muted)
            Text(text)
                .font(NZFont.regular(14))
                .foregroundColor(Theme.silver)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
            if let button = button {
                NZPrimaryButton(title: button, action: action)
                    .frame(maxWidth: 260)
            }
            Spacer()
        }
        .frame(maxWidth: .infinity)
    }

    private var grid: some View {
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 2)], spacing: 2) {
                ForEach(0..<library.count, id: \.self) { index in
                    if let asset = library.asset(at: index) {
                        GridCell(asset: asset,
                                 selecting: selecting,
                                 selected: selectedIDs.contains(asset.localIdentifier),
                                 edited: edits.hasEdit(asset.localIdentifier))
                            .onTapGesture { tapped(asset) }
                            .contextMenu {
                                Button(L("home.view")) { route = .viewer(asset) }
                                if asset.mediaType == .image {
                                    Button(L("home.edit")) { route = .editor(asset) }
                                }
                            }
                    }
                }
            }
            .padding(.bottom, 8)
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 0) {
            Rectangle().fill(Theme.hairline).frame(height: 1)
            Group {
                if selecting {
                    HStack(spacing: 10) {
                        NZPrimaryButton(title: L("home.select_all"), filled: false, action: selectAll)
                        NZPrimaryButton(title: LF("home.export_n", selectedIDs.count), icon: "arrow-up-from-bracket") {
                            if !selectedIDs.isEmpty { showBatch = true }
                        }
                        .opacity(selectedIDs.isEmpty ? 0.4 : 1)
                    }
                } else {
                    HStack(alignment: .center) {
                        PhotosPicker(selection: $pickerItem, matching: .any(of: [.images, .videos]), photoLibrary: .shared()) {
                            barLabel(icon: "image", title: L("home.import"))
                        }
                        .buttonStyle(.plain)
                        Spacer()
                        Button(action: openCamera) {
                            ZStack {
                                Circle().stroke(Theme.paper, lineWidth: 3).frame(width: 66, height: 66)
                                Circle().fill(Theme.paper).frame(width: 54, height: 54)
                                FAIcon("camera", size: 22, color: Theme.shutterBlack)
                            }
                        }
                        .buttonStyle(.plain)
                        Spacer()
                        Button(action: openLatest) {
                            barLabel(icon: "folder-open", title: L("home.latest"))
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.horizontal, 24)
                }
            }
            .padding(.horizontal, selecting ? 16 : 0)
            .padding(.vertical, 10)
        }
        .background(Theme.chassis)
    }

    private func barLabel(icon: String, title: String) -> some View {
        VStack(spacing: 5) {
            FAIcon(icon, size: 20, color: Theme.silver)
            Text(title)
                .font(NZFont.medium(11))
                .foregroundColor(Theme.silver)
        }
        .frame(width: 64, height: 48)
    }

    private func toggleSelecting() {
        selecting.toggle()
        selectedIDs.removeAll()
    }

    private func selectAll() {
        var ids = Set<String>()
        for i in 0..<library.count {
            if let a = library.asset(at: i), a.mediaType == .image { ids.insert(a.localIdentifier) }
        }
        selectedIDs = ids
    }

    private func selectedAssets() -> [PHAsset] {
        var out: [PHAsset] = []
        for i in 0..<library.count {
            if let a = library.asset(at: i), selectedIDs.contains(a.localIdentifier) { out.append(a) }
        }
        return out
    }

    private func tapped(_ asset: PHAsset) {
        if selecting {
            let id = asset.localIdentifier
            if selectedIDs.contains(id) { selectedIDs.remove(id) } else { selectedIDs.insert(id) }
        } else {
            open(asset)
        }
    }

    private func open(_ asset: PHAsset) {
        route = asset.mediaType == .video ? .viewer(asset) : .editor(asset)
    }

    private func openCamera() {
        if CameraPicker.isAvailable {
            route = .camera
        } else {
            show(L("home.camera_unavailable"))
        }
    }

    private func openLatest() {
        if let a = library.asset(at: 0) { open(a) } else { show(L("home.nothing_yet")) }
    }

    private func openSystemSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }

    private func show(_ message: String) {
        withAnimation { toast = message }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) {
            withAnimation { toast = nil }
        }
    }

    private func handlePicked(_ item: PhotosPickerItem?) {
        guard let item = item else { return }
        pickerItem = nil
        if let id = item.itemIdentifier, let asset = library.fetchAsset(identifier: id) {
            open(asset)
            return
        }
        item.loadTransferable(type: Data.self) { result in
            DispatchQueue.main.async {
                switch result {
                case .success(let data):
                    guard let data = data else {
                        show(L("home.import_failed"))
                        return
                    }
                    library.saveImageData(data, typeIdentifier: nil) { id in
                        if let id = id, let asset = library.fetchAsset(identifier: id) {
                            open(asset)
                        } else {
                            show(L("home.import_failed"))
                        }
                    }
                case .failure:
                    show(L("home.import_failed"))
                }
            }
        }
    }
}
