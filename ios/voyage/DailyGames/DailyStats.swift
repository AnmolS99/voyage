import Foundation

/// How the world did on one day's game (`get_daily_stats`), with the game's
/// histogram buckets (`daily_games.bucket_floors`).
struct DailyWorldStats: Equatable, Sendable {
    let players: Int
    let solved: Int
    let histogram: [Int]
    let bucketFloors: [Int]
}

/// The result screen's maths, pinned by `shared/fixtures/daily/percentile.json`.
/// Buckets run best to worst, and the last one holds the failures.
enum DailyStats {
    /// The bucket a result falls in: the last whose floor a solved score reaches,
    /// or the failures' bucket after them.
    static func bucket(for outcome: DailyOutcome, floors: [Int]) -> Int {
        guard outcome.solved else { return floors.count }
        return max(floors.filter { $0 <= outcome.score }.count - 1, 0)
    }

    static let failureLabel = "✗"

    /// "1", "2", "3–4", …, "13+", then `failureLabel`.
    static func bucketLabels(floors: [Int]) -> [String] {
        floors.indices.map { index in
            let floor = floors[index]
            guard index + 1 < floors.count else { return "\(floor)+" }
            let top = floors[index + 1] - 1
            return top > floor ? "\(floor)–\(top)" : "\(floor)"
        } + [failureLabel]
    }

    /// Where this result ranks today, as "the top N%": the players who did better,
    /// plus the player, over everyone who played. Ties count in the player's favour,
    /// and it rounds up, so the best of 1,000 is in the top 1%, never 0%. Nil for a
    /// failure or when nobody else has played. The histogram may already count the
    /// player, so one of their bucket's entries is taken to be them.
    static func topPercent(histogram: [Int], bucket: Int) -> Int? {
        guard histogram.indices.contains(bucket), bucket < histogram.count - 1 else { return nil }
        let others = histogram.reduce(0, +) - min(histogram[bucket], 1)
        guard others > 0 else { return nil }
        let everyone = others + 1
        let ahead = histogram[..<bucket].reduce(0, +) + 1
        return (ahead * 100 + everyone - 1) / everyone
    }

    /// How the result screen's histogram comes in, pinned by `histogramMotion` in
    /// the fixture: the bars grow from nothing, `stagger` apart, then the player's
    /// bar turns the accent colour once the last one is full.
    enum HistogramMotion {
        static let grow: TimeInterval = 0.7
        static let stagger: TimeInterval = 0.06
        static let highlight: TimeInterval = 0.3

        /// When the player's bar starts turning the accent colour.
        static func highlightDelay(bars: Int) -> TimeInterval {
            stagger * Double(max(bars - 1, 0)) + grow
        }
    }

    /// Solved players as a whole percentage, rounded half up.
    static func solveRate(players: Int, solved: Int) -> Int? {
        guard players > 0 else { return nil }
        return (solved * 200 + players) / (2 * players)
    }
}
