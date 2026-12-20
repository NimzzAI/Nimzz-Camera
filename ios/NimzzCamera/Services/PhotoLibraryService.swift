import Foundation
import Combine
import Photos
import UIKit
import AVFoundation
import CoreImage

final class ValueBox<T> {
    var value: T?
    init() {}
}

enum LibrarySource: Int {
    case album = 0
    case all = 1
}

final class PhotoLibraryService: NSObject, ObservableObject, PHPhotoLibraryChangeObserver {
    static let shared = PhotoLibraryService()
    static let albumTitle = "Nimzz Camera"

    @Published var status: PHAuthorizationStatus = .notDetermined
    @Published var source: LibrarySource = .album {
        didSet { reload() }
    }
    @Published private(set) var fetchResult: PHFetchResult<PHAsset> = PHFetchResult<PHAsset>()
    @Published private(set) var revision: Int = 0

    let imageManager = PHCachingImageManager()
    private var observing = false

    private override init() {
        super.init()
        status = PHPhotoLibrary.authorizationStatus(for: .readWrite)
    }

    var hasAccess: Bool {
        return status == .authorized || status == .limited
    }

    var count: Int {
        return fetchResult.count
    }

    func asset(at index: Int) -> PHAsset? {
        if index < 0 || index >= fetchResult.count { return nil }
        return fetchResult.object(at: index)
    }

    func requestAccess() {
        let current = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        status = current
        if current == .notDetermined {
            PHPhotoLibrary.requestAuthorization(for: .readWrite) { newStatus in
                DispatchQueue.main.async {
                    self.status = newStatus
                    self.reload()
                }
            }
        } else {
            reload()
        }
    }

    func reload() {
        if !hasAccess { return }
        if !observing {
            PHPhotoLibrary.shared().register(self)
            observing = true
        }
        let options = PHFetchOptions()
        options.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
        options.predicate = NSPredicate(format: "mediaType == %d OR mediaType == %d",
                                        PHAssetMediaType.image.rawValue, PHAssetMediaType.video.rawValue)
        var result = PHFetchResult<PHAsset>()
        switch source {
        case .all:
            result = PHAsset.fetchAssets(with: options)
        case .album:
            if let album = findAlbum() {
                result = PHAsset.fetchAssets(in: album, options: options)
            }
        }
        fetchResult = result
        revision += 1
    }

    func photoLibraryDidChange(_ changeInstance: PHChange) {
        DispatchQueue.main.async {
            self.reload()
        }
    }

    func findAlbum() -> PHAssetCollection? {
        let opts = PHFetchOptions()
        opts.predicate = NSPredicate(format: "title = %@", PhotoLibraryService.albumTitle)
        let r = PHAssetCollection.fetchAssetCollections(with: .album, subtype: .albumRegular, options: opts)
        return r.firstObject
    }

    func fetchAsset(identifier: String) -> PHAsset? {
        return PHAsset.fetchAssets(withLocalIdentifiers: [identifier], options: nil).firstObject
    }

    private func performAlbumSave(makeRequest: @escaping () -> PHObjectPlaceholder?,
                                  completion: @escaping (String?) -> Void) {
        let existing = findAlbum()
        let idBox = ValueBox<String>()
        PHPhotoLibrary.shared().performChanges({
            guard let placeholder = makeRequest() else { return }
            idBox.value = placeholder.localIdentifier
            var albumRequest: PHAssetCollectionChangeRequest?
            if let album = existing {
                albumRequest = PHAssetCollectionChangeRequest(for: album)
            } else {
                albumRequest = PHAssetCollectionChangeRequest.creationRequestForAssetCollection(withTitle: PhotoLibraryService.albumTitle)
            }
            albumRequest?.addAssets([placeholder] as NSArray)
        }, completionHandler: { success, _ in
            DispatchQueue.main.async {
                completion(success ? idBox.value : nil)
                self.reload()
            }
        })
    }

    func saveImageData(_ data: Data, typeIdentifier: String?, completion: @escaping (String?) -> Void) {
        performAlbumSave(makeRequest: {
            let request = PHAssetCreationRequest.forAsset()
            let options = PHAssetResourceCreationOptions()
            if let t = typeIdentifier { options.uniformTypeIdentifier = t }
            request.addResource(with: .photo, data: data, options: options)
            return request.placeholderForCreatedAsset
        }, completion: completion)
    }

    func saveImage(_ image: UIImage, completion: @escaping (String?) -> Void) {
        performAlbumSave(makeRequest: {
            return PHAssetChangeRequest.creationRequestForAsset(from: image).placeholderForCreatedAsset
        }, completion: completion)
    }

    func saveVideo(at url: URL, completion: @escaping (String?) -> Void) {
        performAlbumSave(makeRequest: {
            return PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: url)?.placeholderForCreatedAsset
        }, completion: completion)
    }

    func delete(_ assets: [PHAsset], completion: @escaping (Bool) -> Void) {
        PHPhotoLibrary.shared().performChanges({
            PHAssetChangeRequest.deleteAssets(assets as NSArray)
        }, completionHandler: { success, _ in
            DispatchQueue.main.async { completion(success) }
        })
    }

    @discardableResult
    func requestThumbnail(for asset: PHAsset, side: CGFloat, completion: @escaping (UIImage?) -> Void) -> PHImageRequestID {
        let options = PHImageRequestOptions()
        options.deliveryMode = .opportunistic
        options.resizeMode = .fast
        options.isNetworkAccessAllowed = true
        return imageManager.requestImage(for: asset, targetSize: CGSize(width: side, height: side),
                                         contentMode: .aspectFill, options: options) { image, _ in
            DispatchQueue.main.async { completion(image) }
        }
    }

    func cancelThumbnail(_ id: PHImageRequestID) {
        imageManager.cancelImageRequest(id)
    }

    func loadPreviewCGImage(asset: PHAsset, maxSide: CGFloat, completion: @escaping (CGImage?) -> Void) {
        let options = PHImageRequestOptions()
        options.deliveryMode = .highQualityFormat
        options.resizeMode = .exact
        options.isNetworkAccessAllowed = true
        options.isSynchronous = false
        PHImageManager.default().requestImage(for: asset, targetSize: CGSize(width: maxSide, height: maxSide),
                                              contentMode: .aspectFit, options: options) { image, info in
            let degraded: Bool = (info?[PHImageResultIsDegradedKey] as? Bool) ?? false
            if degraded { return }
            guard let image = image else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            let cg = image.uprightCGImage()
            DispatchQueue.main.async { completion(cg) }
        }
    }

    func loadFullCIImage(asset: PHAsset, completion: @escaping (CIImage?) -> Void) {
        let options = PHImageRequestOptions()
        options.deliveryMode = .highQualityFormat
        options.isNetworkAccessAllowed = true
        options.version = .current
        PHImageManager.default().requestImageDataAndOrientation(for: asset, options: options) { data, _, _, _ in
            guard let data = data else {
                completion(nil)
                return
            }
            DispatchQueue.global(qos: .userInitiated).async {
                let opts: [CIImageOption: Any] = [CIImageOption.applyOrientationProperty: true]
                completion(CIImage(data: data, options: opts))
            }
        }
    }

    func requestPlayerItem(for asset: PHAsset, completion: @escaping (AVPlayerItem?) -> Void) {
        let options = PHVideoRequestOptions()
        options.isNetworkAccessAllowed = true
        options.deliveryMode = .automatic
        PHImageManager.default().requestPlayerItem(forVideo: asset, options: options) { item, _ in
            DispatchQueue.main.async { completion(item) }
        }
    }

    func shareFile(for asset: PHAsset, completion: @escaping (URL?) -> Void) {
        if asset.mediaType == .video {
            let options = PHVideoRequestOptions()
            options.isNetworkAccessAllowed = true
            PHImageManager.default().requestAVAsset(forVideo: asset, options: options) { avAsset, _, _ in
                let url = (avAsset as? AVURLAsset)?.url
                DispatchQueue.main.async { completion(url) }
            }
            return
        }
        let options = PHImageRequestOptions()
        options.isNetworkAccessAllowed = true
        options.version = .current
        PHImageManager.default().requestImageDataAndOrientation(for: asset, options: options) { data, uti, _, _ in
            guard let data = data else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            let type = (uti ?? "").lowercased()
            var ext = "jpg"
            if type.contains("heic") || type.contains("heif") { ext = "heic" }
            if type.contains("png") { ext = "png" }
            let url = FileManager.default.temporaryDirectory
                .appendingPathComponent("NimzzCamera-" + String(UUID().uuidString.prefix(8)) + "." + ext)
            do {
                try data.write(to: url, options: .atomic)
                DispatchQueue.main.async { completion(url) }
            } catch {
                DispatchQueue.main.async { completion(nil) }
            }
        }
    }
}
