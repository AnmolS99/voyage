import Foundation

/// Today's puzzles. Reading them needs no account, and the last fetch is kept on
/// disk so a game started online can finish offline.
@MainActor
final class DailyPuzzles {
    private struct Cache: Codable {
        let date: String
        let puzzles: [DailyPuzzle]
    }

    private let backend: any DailyBackend
    private let cacheURL: URL
    private let now: () -> Date

    init(
        backend: any DailyBackend,
        cacheURL: URL = URL.cachesDirectory.appending(path: "daily_puzzles.json"),
        now: @escaping () -> Date = Date.init
    ) {
        self.backend = backend
        self.cacheURL = cacheURL
        self.now = now
    }

    /// Today's puzzles (the device's local date), or the cached ones when offline.
    func today() async -> [DailyPuzzle] {
        let day = DailyDate.string(from: now())
        do {
            let puzzles = try await backend.fetchPuzzles(day: day)
            try? JSONEncoder().encode(Cache(date: day, puzzles: puzzles)).write(to: cacheURL, options: .atomic)
            return puzzles
        } catch {
            guard let data = try? Data(contentsOf: cacheURL),
                  let cache = try? JSONDecoder().decode(Cache.self, from: data),
                  cache.date == day
            else { return [] }
            return cache.puzzles
        }
    }
}
