import Foundation
import Photos
import ImageIO
import CoreImage
import UIKit

private final class BatchState {
    var index: Int = 0
    var saved: Int = 0
}

final class ExportService {
    static let shared = ExportService()

    private let queue = DispatchQueue(label: "nimzz.export", qos: .userInitiated)

    private init() {}

    static func frameNumber(_ identifier: String) -> Int {
        var h: UInt32 = 7
        for u in identifier.unicodeScalars {
            h = (h &* 31) &+ u.value
        }
        return Int(h % 36) + 1
    }

    func encode(_ image: CGImage, options: ExportOptions) -> Data? {
        let data = NSMutableData()
        guard let dest = CGImageDestinationCreateWithData(data as CFMutableData, options.format.typeIdentifier as CFString, 1, nil) else {
            return nil
        }
        let props: [CFString: Any] = [kCGImageDestinationLossyCompressionQuality: options.quality]
        CGImageDestinationAddImage(dest, image, props as CFDictionary)
        if !CGImageDestinationFinalize(dest) { return nil }
        return data as Data
    }

    private func loadCI(identifier: String?, completion: @escaping (CIImage?) -> Void) {
        guard let id = identifier, let asset = PhotoLibraryService.shared.fetchAsset(identifier: id) else {
            completion(nil)
            return
        }
        PhotoLibraryService.shared.loadFullCIImage(asset: asset, completion: completion)
    }

    func renderData(asset: PHAsset, recipe: EditRecipe, options: ExportOptions, completion: @escaping (Data?) -> Void) {
        PhotoLibraryService.shared.loadFullCIImage(asset: asset) { source in
            guard let source = source else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            let secondID: String? = recipe.doubleExposure.enabled ? recipe.doubleExposure.secondAssetID : nil
            let halfID: String? = recipe.halfFrame.enabled ? recipe.halfFrame.secondAssetID : nil
            self.loadCI(identifier: secondID) { secondary in
                self.loadCI(identifier: halfID) { half in
                    self.queue.async {
                        var input = RenderInput(source: source)
                        input.secondary = secondary
                        input.halfSecond = half
                        input.date = asset.creationDate ?? Date()
                        input.frameNumber = ExportService.frameNumber(asset.localIdentifier)
                        for layer in recipe.locals where layer.kind == .brush {
                            if let cg = EditStore.shared.loadMask(layerID: layer.id) {
                                input.masks[layer.id] = MaskImage.ciImage(cg)
                            }
                        }
                        let cap: CGFloat? = options.maxSide == .original ? nil : CGFloat(options.maxSide.rawValue)
                        let cg = ImagePipeline.shared.renderCGImage(input, recipe: recipe, longSideCap: cap, displayP3: options.displayP3)
                        var out: Data? = nil
                        if let cg = cg { out = self.encode(cg, options: options) }
                        DispatchQueue.main.async { completion(out) }
                    }
                }
            }
        }
    }

    func saveToPhotos(asset: PHAsset, recipe: EditRecipe, options: ExportOptions, completion: @escaping (Bool) -> Void) {
        renderData(asset: asset, recipe: recipe, options: options) { data in
            guard let data = data else {
                completion(false)
                return
            }
            PhotoLibraryService.shared.saveImageData(data, typeIdentifier: options.format.typeIdentifier) { id in
                completion(id != nil)
            }
        }
    }

    func writeTemporary(asset: PHAsset, recipe: EditRecipe, options: ExportOptions, completion: @escaping (URL?) -> Void) {
        renderData(asset: asset, recipe: recipe, options: options) { data in
            guard let data = data else {
                completion(nil)
                return
            }
            let url = FileManager.default.temporaryDirectory
                .appendingPathComponent("NimzzCamera-" + String(UUID().uuidString.prefix(8)) + "." + options.format.fileExtension)
            do {
                try data.write(to: url, options: .atomic)
                completion(url)
            } catch {
                completion(nil)
            }
        }
    }

    func runBatch(assets: [PHAsset], recipeFor: @escaping (PHAsset) -> EditRecipe, options: ExportOptions,
                  progress: @escaping (Int) -> Void, completion: @escaping (Int) -> Void) {
        let state = BatchState()
        step(assets: assets, state: state, recipeFor: recipeFor, options: options, progress: progress, completion: completion)
    }

    private func step(assets: [PHAsset], state: BatchState, recipeFor: @escaping (PHAsset) -> EditRecipe,
                      options: ExportOptions, progress: @escaping (Int) -> Void, completion: @escaping (Int) -> Void) {
        if state.index >= assets.count {
            completion(state.saved)
            return
        }
        let asset = assets[state.index]
        if asset.mediaType != .image {
            state.index += 1
            progress(state.index)
            step(assets: assets, state: state, recipeFor: recipeFor, options: options, progress: progress, completion: completion)
            return
        }
        saveToPhotos(asset: asset, recipe: recipeFor(asset), options: options) { ok in
            if ok { state.saved += 1 }
            state.index += 1
            progress(state.index)
            self.step(assets: assets, state: state, recipeFor: recipeFor, options: options, progress: progress, completion: completion)
        }
    }
}
