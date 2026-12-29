import ImageIO
import UIKit

/// The photos added to visits: small JPEGs in Application Support, on this
/// device only. They are re-encoded on the way in, which also drops the
/// original's location. Android `VisitPhotos`.
final class VisitPhotos {
    static let shared = VisitPhotos(
        directory: URL.applicationSupportDirectory.appending(path: "visit-photos", directoryHint: .isDirectory)
    )
    static let maxPixelSize = 1600

    private let directory: URL
    private let cache = NSCache<NSString, UIImage>()

    init(directory: URL) {
        self.directory = directory
    }

    /// Stores a copy of the picked image and returns its name, or nil if it can't be read.
    func add(_ data: Data) -> String? {
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: Self.maxPixelSize,
        ]
        let name = "\(UUID().uuidString).jpg"
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary),
              let jpeg = UIImage(cgImage: image).jpegData(compressionQuality: 0.8),
              (try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)) != nil,
              (try? jpeg.write(to: url(name), options: .atomic)) != nil else { return nil }
        return name
    }

    func exists(_ name: String) -> Bool {
        FileManager.default.fileExists(atPath: url(name).path)
    }

    func cached(_ name: String) -> UIImage? {
        cache.object(forKey: name as NSString)
    }

    func image(_ name: String) async -> UIImage? {
        if let cached = cached(name) { return cached }
        let path = url(name).path
        guard let image = await UIImage(contentsOfFile: path)?.byPreparingForDisplay() else { return nil }
        cache.setObject(image, forKey: name as NSString)
        return image
    }

    /// Deletes the photos no visit uses any more.
    func deleteAll(except used: Set<String>) {
        let names = (try? FileManager.default.contentsOfDirectory(atPath: directory.path)) ?? []
        for name in names where !used.contains(name) {
            try? FileManager.default.removeItem(at: url(name))
        }
    }

    private func url(_ name: String) -> URL {
        directory.appending(path: name)
    }
}
