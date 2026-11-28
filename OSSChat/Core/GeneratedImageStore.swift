import Foundation

enum GeneratedImageStore {
    static func save(_ data: Data) throws -> String {
        let fm = FileManager.default
        let root = fm.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dir = root.appendingPathComponent("GeneratedImages", isDirectory: true)
        if !fm.fileExists(atPath: dir.path) {
            try fm.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        let file = dir.appendingPathComponent("img_\(Int(Date().timeIntervalSince1970 * 1000)).png")
        try data.write(to: file, options: .atomic)
        return file.path
    }
}
