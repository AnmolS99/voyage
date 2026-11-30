import XCTest
@testable import voyage

/// `shared/fixtures/daily/percentile.json`, which Android's `DailyStatsTest` reads too.
final class DailyStatsTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Bucket: Decodable { let floors: [Int], score: Int, solved: Bool, bucket: Int }
        struct Labels: Decodable { let floors: [Int], labels: [String] }
        struct Percentile: Decodable { let name: String, histogram: [Int], bucket: Int, percentile: Int? }
        struct SolveRate: Decodable { let players: Int, solved: Int, percent: Int? }
        let buckets: [Bucket]
        let labels: [Labels]
        let percentile: [Percentile]
        let solveRate: [SolveRate]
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

    func testPercentiles() throws {
        for vector in try fixture().percentile {
            XCTAssertEqual(DailyStats.percentile(histogram: vector.histogram, bucket: vector.bucket), vector.percentile, vector.name)
        }
    }

    func testSolveRates() throws {
        for vector in try fixture().solveRate {
            XCTAssertEqual(DailyStats.solveRate(players: vector.players, solved: vector.solved), vector.percent, "\(vector)")
        }
    }
}
