import Foundation
import SwiftUI
import Photos
import CoreImage
import UIKit

final class EditSession: ObservableObject {
    let asset: PHAsset

    @Published var recipe: EditRecipe {
        didSet { recipeDidChange() }
    }
    @Published private(set) var previewImage: UIImage?
    @Published private(set) var beforeImage: UIImage?
    @Published private(set) var filterThumbs: [String: UIImage] = [:]
    @Published private(set) var canUndo: Bool = false
    @Published private(set) var canRedo: Bool = false
    @Published private(set) var isLoading: Bool = true
    @Published private(set) var loadFailed: Bool = false
    @Published var selectedLayerID: String? = nil
    @Published private(set) var secondaryThumb: UIImage?
    @Published private(set) var halfThumb: UIImage?

    private var sourceCI: CIImage?
    private var secondaryCI: CIImage?
    private var halfCI: CIImage?
    private var masks: [String: CIImage] = [:]
    private var brushes: [String: BrushMask] = [:]
    private var undoStack: [EditRecipe] = []
    private var redoStack: [EditRecipe] = []
    private var pending: EditRecipe? = nil
    private var rendering = false
    private var dirty = false
    private var beforeGeometry: GeometryAdjust? = nil
    private var saveItem: DispatchWorkItem? = nil
    private var started = false
    private let renderQueue = DispatchQueue(label: "nimzz.preview", qos: .userInitiated)
    private let thumbQueue = DispatchQueue(label: "nimzz.thumbs", qos: .utility)

    init(asset: PHAsset) {
        self.asset = asset
        self.recipe = EditStore.shared.load(asset.localIdentifier) ?? EditRecipe()
    }

    var outputAspect: CGFloat {
        if let p = previewImage, p.size.height > 0 { return p.size.width / p.size.height }
        return 1
    }

    func start() {
        if started { return }
        started = true
        PhotoLibraryService.shared.loadPreviewCGImage(asset: asset, maxSide: 1600) { [weak self] cg in
            guard let self = self else { return }
            guard let cg = cg else {
                self.isLoading = false
                self.loadFailed = true
                return
            }
            self.sourceCI = CIImage(cgImage: cg)
            self.isLoading = false
            self.restoreMasks()
            self.restoreSecondaries()
            self.scheduleRender()
            self.buildThumbnails()
        }
    }

    func sourceForThumbnails() -> CIImage? {
        return sourceCI
    }

    private func restoreMasks() {
        for layer in recipe.locals where layer.kind == .brush && layer.hasMask {
            if let cg = EditStore.shared.loadMask(layerID: layer.id) {
                masks[layer.id] = MaskImage.ciImage(cg)
                brushes[layer.id] = BrushMask(aspectWidth: 1, aspectHeight: 1, existing: cg)
            }
        }
    }

    private func restoreSecondaries() {
        if let id = recipe.doubleExposure.secondAssetID { loadSecondary(identifier: id, half: false) }
        if let id = recipe.halfFrame.secondAssetID { loadSecondary(identifier: id, half: true) }
    }

    func loadSecondary(identifier: String, half: Bool) {
        guard let a = PhotoLibraryService.shared.fetchAsset(identifier: identifier) else { return }
        PhotoLibraryService.shared.loadPreviewCGImage(asset: a, maxSide: 1600) { [weak self] cg in
            guard let self = self, let cg = cg else { return }
            if half {
                self.halfCI = CIImage(cgImage: cg)
                self.halfThumb = UIImage(cgImage: cg)
            } else {
                self.secondaryCI = CIImage(cgImage: cg)
                self.secondaryThumb = UIImage(cgImage: cg)
            }
            self.scheduleRender()
        }
    }

    func setSecondary(identifier: String, half: Bool) {
        apply { r in
            if half {
                r.halfFrame.secondAssetID = identifier
                r.halfFrame.enabled = true
            } else {
                r.doubleExposure.secondAssetID = identifier
                r.doubleExposure.enabled = true
            }
        }
        loadSecondary(identifier: identifier, half: half)
    }

    func binding<T>(_ keyPath: WritableKeyPath<EditRecipe, T>) -> Binding<T> {
        return Binding<T>(
            get: { self.recipe[keyPath: keyPath] },
            set: { self.recipe[keyPath: keyPath] = $0 }
        )
    }

    func discrete<T: Equatable>(_ keyPath: WritableKeyPath<EditRecipe, T>) -> Binding<T> {
        return Binding<T>(
            get: { self.recipe[keyPath: keyPath] },
            set: { newValue in
                if self.recipe[keyPath: keyPath] != newValue {
                    self.pushUndo(self.recipe)
                    self.recipe[keyPath: keyPath] = newValue
                }
            }
        )
    }

    func editing(_ began: Bool) {
        if began {
            if pending == nil { pending = recipe }
        } else {
            if let p = pending, p != recipe { pushUndo(p) }
            pending = nil
        }
    }

    func apply(_ change: (inout EditRecipe) -> Void) {
        var r = recipe
        change(&r)
        if r != recipe {
            pushUndo(recipe)
            recipe = r
        }
    }

    private func pushUndo(_ r: EditRecipe) {
        undoStack.append(r)
        if undoStack.count > 80 { undoStack.removeFirst() }
        redoStack.removeAll()
        canUndo = !undoStack.isEmpty
        canRedo = false
    }

    func undo() {
        guard let last = undoStack.popLast() else { return }
        redoStack.append(recipe)
        recipe = last
        canUndo = !undoStack.isEmpty
        canRedo = !redoStack.isEmpty
    }

    func redo() {
        guard let next = redoStack.popLast() else { return }
        undoStack.append(recipe)
        recipe = next
        canUndo = !undoStack.isEmpty
        canRedo = !redoStack.isEmpty
    }

    func resetTool(_ tool: EditTool) {
        apply { r in
            switch tool {
            case .filters:
                r.filterID = Presets.originalID
                r.filterIntensity = 1
            case .light: r.light = LightAdjust()
            case .color: r.color = ColorAdjust()
            case .curves: r.curves = CurvesAdjust()
            case .hsl: r.hsl = HSLAdjust()
            case .effects: r.effects = EffectsAdjust()
            case .local: r.locals = []
            case .geometry: r.geometry = GeometryAdjust()
            case .watermark:
                r.watermark = WatermarkAdjust()
                r.doubleExposure = DoubleExposureAdjust()
                r.halfFrame = HalfFrameAdjust()
            case .recipe: r = EditRecipe()
            }
        }
        if tool == .local || tool == .recipe {
            for (id, _) in brushes { EditStore.shared.removeMask(layerID: id) }
            brushes.removeAll()
            masks.removeAll()
            selectedLayerID = nil
        }
    }

    func replaceRecipe(_ newRecipe: EditRecipe) {
        var r = newRecipe
        r.doubleExposure = recipe.doubleExposure
        r.halfFrame = recipe.halfFrame
        apply { $0 = r }
    }

    private func recipeDidChange() {
        scheduleRender()
        saveItem?.cancel()
        let item = DispatchWorkItem { [weak self] in
            guard let self = self else { return }
            EditStore.shared.save(self.asset.localIdentifier, recipe: self.recipe)
        }
        saveItem = item
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.6, execute: item)
    }

    func flush() {
        saveItem?.cancel()
        saveItem = nil
        EditStore.shared.save(asset.localIdentifier, recipe: recipe)
    }

    func addLayer(_ kind: LocalKind) {
        if recipe.locals.count >= 3 { return }
        var layer = LocalLayer()
        layer.kind = kind
        let newID = layer.id
        apply { $0.locals.append(layer) }
        selectedLayerID = newID
    }

    func removeLayer(_ id: String) {
        apply { r in r.locals.removeAll { $0.id == id } }
        EditStore.shared.removeMask(layerID: id)
        brushes[id] = nil
        masks[id] = nil
        if selectedLayerID == id { selectedLayerID = recipe.locals.first?.id }
    }

    func updateLayer(_ id: String, _ change: (inout LocalLayer) -> Void) {
        guard let idx = recipe.locals.firstIndex(where: { $0.id == id }) else { return }
        var layer = recipe.locals[idx]
        change(&layer)
        recipe.locals[idx] = layer
    }

    func clearBrush(_ id: String) {
        brushes[id]?.clear()
        if let snap = brushes[id]?.snapshot() {
            masks[id] = MaskImage.ciImage(snap)
            EditStore.shared.saveMask(snap, layerID: id)
        }
        scheduleRender()
    }

    func paint(layerID: String, from a: CGPoint, to b: CGPoint, radius: CGFloat, hardness: CGFloat, flow: CGFloat, erase: Bool) {
        if brushes[layerID] == nil {
            let aspect = outputAspect
            brushes[layerID] = BrushMask(aspectWidth: aspect, aspectHeight: 1, existing: nil)
        }
        guard let brush = brushes[layerID] else { return }
        brush.stroke(from: a, to: b, radius: radius, hardness: hardness, flow: flow, erase: erase)
        if let snap = brush.snapshot() {
            masks[layerID] = MaskImage.ciImage(snap)
        }
        scheduleRender()
    }

    func finishPaint(layerID: String) {
        if let snap = brushes[layerID]?.snapshot() {
            EditStore.shared.saveMask(snap, layerID: layerID)
        }
        updateLayer(layerID) { $0.hasMask = true }
    }

    func scheduleRender() {
        guard let source = sourceCI else { return }
        if rendering {
            dirty = true
            return
        }
        rendering = true
        var base = RenderInput(source: source)
        base.secondary = secondaryCI
        base.halfSecond = halfCI
        base.masks = masks
        base.date = asset.creationDate ?? Date()
        base.frameNumber = ExportService.frameNumber(asset.localIdentifier)
        let input = base
        let r = recipe
        let needBefore: Bool = beforeImage == nil || beforeGeometry != r.geometry
        renderQueue.async { [weak self] in
            let cg = ImagePipeline.shared.renderCGImage(input, recipe: r, longSideCap: nil, displayP3: false)
            var beforeCG: CGImage? = nil
            if needBefore {
                var br = EditRecipe()
                br.geometry = r.geometry
                br.halfFrame = r.halfFrame
                beforeCG = ImagePipeline.shared.renderCGImage(input, recipe: br, longSideCap: nil, displayP3: false)
            }
            DispatchQueue.main.async {
                guard let self = self else { return }
                if let cg = cg { self.previewImage = UIImage(cgImage: cg) }
                if needBefore, let b = beforeCG {
                    self.beforeImage = UIImage(cgImage: b)
                    self.beforeGeometry = r.geometry
                }
                self.rendering = false
                if self.dirty {
                    self.dirty = false
                    self.scheduleRender()
                }
            }
        }
    }

    private func buildThumbnails() {
        guard let source = sourceCI else { return }
        let presets = Presets.list
        thumbQueue.async { [weak self] in
            for p in presets {
                var r = EditRecipe()
                r.filterID = p.id
                let img = ImagePipeline.shared.thumbnail(source: source, recipe: r, side: 160)
                DispatchQueue.main.async {
                    guard let self = self, let img = img else { return }
                    self.filterThumbs[p.id] = img
                }
            }
        }
    }
}
