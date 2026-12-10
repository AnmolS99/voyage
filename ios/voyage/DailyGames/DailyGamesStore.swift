import Foundation
import Observation

/// What the daily games remember on this device: each finished result (for the
/// cards and the streaks), the game in progress, and whether the new daily has
/// started. Results sync through iCloud like `GlobeState`'s sets
/// (`GlobeState.resolveSynced`); a game in progress stays on its device.
@MainActor
@Observable
final class DailyGamesStore {
    /// A game started today and not finished: the guesses so far, so it can resume.
    struct Progress: Codable, Equatable, Sendable {
        let day: String
        var guesses: [String] = []
        var hintsUsed = 0
        /// A country a hint showed, so a resumed game shows the same one.
        var revealed: String?
    }

    /// Keyed `game|day`.
    private(set) var results: [String: DailyOutcome] = [:]
    private(set) var progress: [DailyGame: Progress] = [:]
    /// Set once today's puzzles have come from the new daily: the cutover from the
    /// old one, which never goes back.
    private(set) var isLive = false
    /// The last day the Daily tab was opened, which clears that day's badge.
    private(set) var visitedDay: String?

    private static let resultsKey = "dailyGameResults"
    private static let progressKey = "dailyGameProgress"
    private static let liveKey = "dailyGamesLive"
    private static let toastDayKey = "dailyToastDay"
    private static let visitedDayKey = "dailyVisitedDay"
    private static let hasSyncedKey = "hasSyncedDailyGameResults"

    private let defaults: UserDefaults
    private let cloud: NSUbiquitousKeyValueStore?

    init(defaults: UserDefaults = .standard, cloud: NSUbiquitousKeyValueStore? = .default) {
        self.defaults = defaults
        self.cloud = cloud
        isLive = defaults.bool(forKey: Self.liveKey)
        visitedDay = defaults.string(forKey: Self.visitedDayKey)
        progress = defaults.data(forKey: Self.progressKey)
            .flatMap { try? JSONDecoder().decode([DailyGame: Progress].self, from: $0) } ?? [:]
        loadResults()

        if let cloud {
            NotificationCenter.default.addObserver(
                forName: NSUbiquitousKeyValueStore.didChangeExternallyNotification,
                object: cloud,
                queue: .main
            ) { [weak self] _ in
                MainActor.assumeIsolated { self?.loadResults() }
            }
        }
    }

    func outcome(of game: DailyGame, on day: String) -> DailyOutcome? {
        results[Self.key(game, day)]
    }

    func streak(of game: DailyGame, today: String) -> DailyStreak {
        let prefix = "\(game.rawValue)|"
        let days = results.filter { $0.key.hasPrefix(prefix) }.map { (String($0.key.dropFirst(prefix.count)), $0.value.solved) }
        return .of(days: Dictionary(uniqueKeysWithValues: days), today: today)
    }

    /// A finished game. The first result for a day stands; the day's moves stay
    /// until midnight, so the result can still be shared.
    func record(_ outcome: DailyOutcome, of game: DailyGame, on day: String) {
        guard results[Self.key(game, day)] == nil else { return }
        results[Self.key(game, day)] = outcome
        saveResults()
    }

    func setProgress(_ value: Progress, of game: DailyGame) {
        guard progress[game] != value else { return }
        progress[game] = value
        saveProgress()
    }

    /// Closes, without a result, any game left in progress from an earlier day.
    func dropProgress(before today: String) {
        let stale = progress.filter { $0.value.day != today }.keys
        guard !stale.isEmpty else { return }
        stale.forEach { progress.removeValue(forKey: $0) }
        saveProgress()
    }

    /// Adds the server's results this device doesn't have, as on a new device.
    func merge(_ recorded: [DailyRecordedResult]) {
        var merged = results
        for result in recorded where merged[Self.key(result.game, result.date)] == nil {
            merged[Self.key(result.game, result.date)] = result.outcome
        }
        guard merged != results else { return }
        results = merged
        saveResults()
    }

    func markLive() {
        guard !isLive else { return }
        isLive = true
        defaults.set(true, forKey: Self.liveKey)
    }

    /// True the first time it is asked on `today`: the "puzzles are ready" toast shows once a day.
    func claimToast(for today: String) -> Bool {
        guard defaults.string(forKey: Self.toastDayKey) != today else { return false }
        defaults.set(today, forKey: Self.toastDayKey)
        return true
    }

    func markVisited(_ today: String) {
        guard visitedDay != today else { return }
        visitedDay = today
        defaults.set(today, forKey: Self.visitedDayKey)
    }

    /// Forgets every result and game in progress, as when the online data is deleted.
    func clear() {
        results = [:]
        progress = [:]
        saveResults()
        saveProgress()
    }

    private static func key(_ game: DailyGame, _ day: String) -> String {
        "\(game.rawValue)|\(day)"
    }

    private func loadResults() {
        let isFirstSync = !defaults.bool(forKey: Self.hasSyncedKey)
        let local = Self.decode(defaults.dictionary(forKey: Self.resultsKey))
        let remote = cloud?.dictionary(forKey: Self.resultsKey).map(Self.decode)
        let resolved = GlobeState.resolveSynced(
            local: local,
            cloud: remote,
            isFirstSync: isFirstSync,
            union: { $0.merging($1) { mine, _ in mine } },
            migrate: { $0 }
        )
        results = resolved.value
        if resolved.writesLocal { defaults.set(Self.encode(results), forKey: Self.resultsKey) }
        if resolved.writesCloud { cloud?.set(Self.encode(results), forKey: Self.resultsKey) }
        if remote != nil && isFirstSync { defaults.set(true, forKey: Self.hasSyncedKey) }
    }

    private func saveResults() {
        let encoded = Self.encode(results)
        defaults.set(encoded, forKey: Self.resultsKey)
        cloud?.set(encoded, forKey: Self.resultsKey)
    }

    private func saveProgress() {
        defaults.set(try? JSONEncoder().encode(progress), forKey: Self.progressKey)
    }

    private static func encode(_ results: [String: DailyOutcome]) -> [String: [String: Any]] {
        results.mapValues { ["score": $0.score, "solved": $0.solved] }
    }

    private static func decode(_ raw: [String: Any]?) -> [String: DailyOutcome] {
        (raw ?? [:]).compactMapValues { value in
            guard let fields = value as? [String: Any],
                  let score = fields["score"] as? Int,
                  let solved = fields["solved"] as? Bool
            else { return nil }
            return DailyOutcome(score: score, solved: solved)
        }
    }
}
