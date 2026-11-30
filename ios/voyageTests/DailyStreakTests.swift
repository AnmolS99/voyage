import XCTest
@testable import voyage

/// `shared/fixtures/daily/streaks.json`, which Android's `DailyStreakTest` reads too.
final class DailyStreakTests: XCTestCase {
    private struct Vector: Decodable {
        let name: String
        let today: String
        let days: [String: Bool]
        let current: Int
        let best: Int
    }

    func testStreaksMatchTheSharedVectors() throws {
        struct Fixture: Decodable { let vectors: [Vector] }
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "streaks", withExtension: "json"))
        let vectors = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url)).vectors
        XCTAssertFalse(vectors.isEmpty)

        for vector in vectors {
            XCTAssertEqual(
                DailyStreak.of(days: vector.days, today: vector.today),
                DailyStreak(current: vector.current, best: vector.best),
                vector.name
            )
        }
    }
}
