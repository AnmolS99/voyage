import XCTest
@testable import voyage

/// `shared/fixtures/daily/percentile.json`, which Android's `DailyStatsTest` reads too.
final class DailyStatsTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Bucket: Decodable { let floors: [Int], score: Int, solved: Bool, bucket: Int }
        struct Labels: Decodable { let floors: [Int], labels: [String] }
        struct BetterThan: Decodable { let name: String, histogram: [Int], bucket: Int, betterThan: Int? }
        struct SolveRate: Decodable { let players: Int, solved: Int, percent: Int? }
        let buckets: [Bucket]
        let labels: [Labels]
        struct Motion: Decodable {
            struct Delay: Decodable { let bars: Int, millis: Int }
            let growMillis, staggerMillis, highlightMillis: Int
            let highlightDelay: [Delay]
        }
        let betterThan: [BetterThan]
        let solveRate: [SolveRate]
        let histogramMotion: Motion
    }

    private func fixture() throws -> Fixture {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "percentile", withExtension: "json"))
        return try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))
    }

    func testBuckets() throws {
        for vector in try fixture().buckets {
            let outcome = DailyOutcome(score: vector.score, solved: vector.solved)
            XCTAssertEqual(DailyStats.bucket(for: outcome, floors: vector.floors), vector.bucket, "\(vector)")
        }
    }

    func testBucketLabels() throws {
        for vector in try fixture().labels {
            XCTAssertEqual(DailyStats.bucketLabels(floors: vector.floors), vector.labels)
        }
    }

    func testBetterThan() throws {
        for vector in try fixture().betterThan {
            XCTAssertEqual(DailyStats.betterThan(histogram: vector.histogram, bucket: vector.bucket), vector.betterThan, vector.name)
        }
    }

    func testHistogramMotion() throws {
        let motion = try fixture().histogramMotion
        typealias Motion = DailyStats.HistogramMotion
        XCTAssertEqual(Int((Motion.grow * 1000).rounded()), motion.growMillis)
        XCTAssertEqual(Int((Motion.stagger * 1000).rounded()), motion.staggerMillis)
        XCTAssertEqual(Int((Motion.highlight * 1000).rounded()), motion.highlightMillis)
        for vector in motion.highlightDelay {
            XCTAssertEqual(Int((Motion.highlightDelay(bars: vector.bars) * 1000).rounded()), vector.millis, "\(vector.bars) bars")
        }
    }

    func testSolveRates() throws {
        for vector in try fixture().solveRate {
            XCTAssertEqual(DailyStats.solveRate(players: vector.players, solved: vector.solved), vector.percent, "\(vector)")
        }
    }
}
