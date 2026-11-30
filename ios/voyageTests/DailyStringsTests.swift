import XCTest
@testable import voyage

/// What the Daily tab says matches `shared/fixtures/daily/strings.json`, as
/// Android's `DailyStringsTest` checks too.
final class DailyStringsTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Countdown: Decodable { let seconds: Double, text: String }
        let games: [String: String]
        let title, countdown, countdownMinutes, notStarted, inProgress, unavailable: String
        let streak, locked, toast, percentile, players, share, done, shareText: String
        let countdownVectors: [Countdown]
    }

    private func fill(_ template: String, _ values: [String: Any]) -> String {
        values.reduce(template) { $0.replacingOccurrences(of: "{\($1.key)}", with: "\($1.value)") }
    }

    func testStringsMatchTheSharedFixture() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "strings", withExtension: "json"))
        let fixture = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))

        XCTAssertEqual(Dictionary(uniqueKeysWithValues: DailyGame.allCases.map { ($0.rawValue, DailyStrings.name(of: $0)) }), fixture.games)
        XCTAssertEqual(DailyStrings.title, fixture.title)
        XCTAssertEqual(DailyStrings.notStarted, fixture.notStarted)
        XCTAssertEqual(DailyStrings.inProgress, fixture.inProgress)
        XCTAssertEqual(DailyStrings.unavailable, fixture.unavailable)
        XCTAssertEqual(DailyStrings.locked, fixture.locked)
        XCTAssertEqual(DailyStrings.toast, fixture.toast)
        XCTAssertEqual(DailyStrings.share, fixture.share)
        XCTAssertEqual(DailyStrings.done, fixture.done)
        XCTAssertEqual(DailyStrings.streak(DailyStreak(current: 3, best: 12)), fill(fixture.streak, ["current": 3, "best": 12]))
        XCTAssertEqual(DailyStrings.percentile(78), fill(fixture.percentile, ["percent": 78]))
        XCTAssertEqual(DailyStrings.players("12,340", solvedPercent: 64), fill(fixture.players, ["players": "12,340", "percent": 64]))
        XCTAssertEqual(
            DailyStrings.shareText(game: .hotOrCold, day: "2026-11-30", summary: "Solved in 2"),
            fill(fixture.shareText, ["game": "Hot or Cold", "day": "2026-11-30", "summary": "Solved in 2"])
        )
        XCTAssertEqual(DailyStrings.countdown(secondsLeft: 18_720), fill(fixture.countdown, ["hours": 5, "minutes": 12]))
        XCTAssertEqual(DailyStrings.countdown(secondsLeft: 59), fill(fixture.countdownMinutes, ["minutes": 1]))
        for vector in fixture.countdownVectors {
            XCTAssertEqual(DailyStrings.countdown(secondsLeft: vector.seconds), vector.text)
        }
    }
}
