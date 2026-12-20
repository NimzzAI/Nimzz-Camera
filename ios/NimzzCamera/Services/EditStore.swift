import Foundation
import Combine
import CoreGraphics
import UIKit

enum AppPaths {
    static func directory(_ name: String) -> URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        let dir = base.appendingPathComponent("NimzzCamera", isDirectory: true).appendingPathComponent(name, isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func safeName(_ id: String) -> String {
        var out = ""
        for ch in id.unicodeScalars {
            let v: UInt32 = ch.value
            let isDigit: Bool = v >= 48 && v <= 57
            let isUpper: Bool = v >= 65 && v <= 90
            let isLower: Bool = v >= 97 && v <= 122
            let isDash: Bool = v == 45
            if isDigit || isUpper || isLower || isDash {
                out.unicodeScalars.append(ch)
            } else {
                out.append("_")
            }
        }
        return out
    }
}

final class EditStore: ObservableObject {
    static let shared = EditStore()

    @Published private(set) var editedIDs: Set<String> = []

    private let dir: URL
    private let maskDir: URL
    private let ioQueue = DispatchQueue(label: "nimzz.editstore")

    private init() {
        dir = AppPaths.directory("edits")
        maskDir = AppPaths.directory("masks")
        var ids = Set<String>()
        if let files = try? FileManager.default.contentsOfDirectory(atPath: dir.path) {
            for f in files where f.hasSuffix(".json") {
                ids.insert(String(f.dropLast(5)))
            }
        }
        editedIDs = ids
    }

    private func url(_ assetID: String) -> URL {
        return dir.appendingPathComponent(AppPaths.safeName(assetID) + ".json")
    }

    func hasEdit(_ assetID: String) -> Bool {
        return editedIDs.contains(AppPaths.safeName(assetID))
    }

    func load(_ assetID: String) -> EditRecipe? {
        guard let data = try? Data(contentsOf: url(assetID)) else { return nil }
        return try? JSONDecoder().decode(EditRecipe.self, from: data)
    }

    func save(_ assetID: String, recipe: EditRecipe) {
        let target = url(assetID)
        let key = AppPaths.safeName(assetID)
        if recipe.isNeutral {
            try? FileManager.default.removeItem(at: target)
            editedIDs.remove(key)
            return
        }
        guard let data = try? JSONEncoder().encode(recipe) else { return }
        ioQueue.async {
            try? data.write(to: target, options: .atomic)
        }
        editedIDs.insert(key)
    }

    func remove(_ assetID: String) {
        try? FileManager.default.removeItem(at: url(assetID))
        editedIDs.remove(AppPaths.safeName(assetID))
    }

    private func maskURL(_ layerID: String) -> URL {
        return maskDir.appendingPathComponent(AppPaths.safeName(layerID) + ".png")
    }

    func saveMask(_ image: CGImage, layerID: String) {
        guard let data = UIImage(cgImage: image).pngData() else { return }
        let target = maskURL(layerID)
        ioQueue.async {
            try? data.write(to: target, options: .atomic)
        }
    }

    func loadMask(layerID: String) -> CGImage? {
        guard let img = UIImage(contentsOfFile: maskURL(layerID).path) else { return nil }
        return img.cgImage
    }

    func removeMask(layerID: String) {
        try? FileManager.default.removeItem(at: maskURL(layerID))
    }
}
