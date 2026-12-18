import SwiftUI
import XCTest
@testable import voyage

/// `shared/fixtures/daily/hot_or_cold.json`, which Android's `HotOrColdGameTest`
/// and the server's pgTAP read too.
final class HotOrColdGameTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Step: Decodable { let km, step: Int }
        struct Heat: Decodable { let name, guess, answer: String; let km, step: Int }
        struct Share: Decodable { let name, answer: String; let guesses: [String]; let solved: Bool; let summary: String }
        struct Listed: Decodable { let name, answer: String; let guesses, listed: [String] }
        struct Case: Decodable {
            struct App: Decodable { let guesses: [String]; let outcome: DailyOutcome? }
            let name: String
            let puzzle: [String: String]
            let taps: [String]?
            let giveUp: Bool?
            let app: App?
        }
        let heatCeilingsKm: [Int]
        let steps: [Step]
        let heat: [Heat]
        let share: [Share]
        let listLimit: Int
        let listed: [Listed]
        let cases: [Case]
    }

    private static let fixture: Fixture = {
        let url = Bundle(for: HotOrColdGameTests.self).url(forResource: "hot_or_cold", withExtension: "json")!
        return try! JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))
    }()

    private let distanceKm = CountryDataCache.shared.borderDistanceKm

    func testHeatSteps() {
        XCTAssertEqual(HotOrColdGame.heatCeilingsKm, Self.fixture.heatCeilingsKm)
        for vector in Self.fixture.steps {
            XCTAssertEqual(HotOrColdGame.step(km: vector.km), vector.step, "\(vector.km) km")
        }
    }

    func testHeatThroughTheCountryGraph() {
        for vector in Self.fixture.heat {
            var game = HotOrColdGame(answer: vector.answer, distanceKm: distanceKm)
            _ = game.tap(vector.guess)
            XCTAssertEqual(game.tap(vector.guess), .guessed(.init(code: vector.guess, km: vector.km, step: vector.step)), vector.name)
        }
    }

    func testCases() throws {
        for vector in Self.fixture.cases {
            guard let taps = vector.taps, let expected = vector.app else { continue }
            var game = HotOrColdGame(answer: try XCTUnwrap(vector.puzzle["answer"]), distanceKm: distanceKm)
            taps.forEach { _ = game.tap($0) }
            if vector.giveUp == true { _ = game.giveUp() }
            XCTAssertEqual(game.codes, expected.guesses, vector.name)
            XCTAssertEqual(game.outcome, expected.outcome, vector.name)
        }
    }

    func testShareSummaries() {
        for vector in Self.fixture.share {
            let outcome = DailyOutcome(score: vector.guesses.count, solved: vector.solved)
            XCTAssertEqual(
                HotOrColdGame.shareSummary(for: outcome, answer: vector.answer, guesses: vector.guesses, distanceKm: distanceKm),
                vector.summary,
                vector.name
            )
        }
    }

    func testListsTheClosestAndTheNewest() {
        XCTAssertEqual(HotOrColdGame.listLimit, Self.fixture.listLimit)
        for vector in Self.fixture.listed {
            let game = HotOrColdGame(answer: vector.answer, guesses: vector.guesses, distanceKm: distanceKm)
            XCTAssertEqual(game.listed.map(\.code), vector.listed, vector.name)
        }
    }

    @MainActor
    func testTheResultScreenNamesTheAnswer() {
        let puzzle = DailyPuzzle(date: "2026-12-05", game: .hotOrCold, payload: ["answer": .string("PE")])
        XCTAssertEqual(HotOrColdDailyGame().answer(in: puzzle, progress: .init(day: puzzle.date)), "Peru 🇵🇪")
    }

    func testResumesFromSavedGuesses() {
        var game = HotOrColdGame(answer: "PE", guesses: ["FR", "BR"], distanceKm: distanceKm)
        XCTAssertEqual(game.guesses.map(\.step), [6, 0])
        XCTAssertNil(game.outcome)
        XCTAssertEqual(game.tap("BR"), .ignored, "already guessed")
        XCTAssertEqual(game.tap("PE"), .marked)
        XCTAssertEqual(game.tap("PE"), .solved(.init(code: "PE", km: 0, step: 0)))
        XCTAssertEqual(game.outcome, DailyOutcome(score: 3, solved: true))
    }

    func testEveryAnswerIsOnTheGlobe() {
        for country in CountryDataCache.shared.countries where country.flagCode != "AQ" {
            let code = country.flagCode ?? ""
            XCTAssertNotNil(CountryDataCache.shared.countryWithIsoCode(code), country.name)
            XCTAssertNotNil(CountryHitTester.shared.center(of: country.name), country.name)
        }
    }

    /// The same values Android's `ColorPaletteTest` pins.
    func testColorsMatchAndroid() {
        let expected: [(UIColor, Int)] = [
            (AppColors.heatUI[0], 0xA11D1D),
            (AppColors.heatUI[1], 0xD63A2A),
            (AppColors.heatUI[2], 0xEE6A2C),
            (AppColors.heatUI[3], 0xF59A3A),
            (AppColors.heatUI[4], 0xE9D27A),
            (AppColors.heatUI[5], 0x9CC3DE),
            (AppColors.heatUI[6], 0x5E86B8),
            (AppColors.gameLand, 0xB9A88A),
            (AppColors.hotOrColdAnswerUI, 0x1A8C40),
        ]
        XCTAssertEqual(AppColors.heatUI.count, HotOrColdGame.heatCeilingsKm.count + 2)
        XCTAssertEqual(HotOrColdGame.shareMarks.count, AppColors.heatUI.count)
        for (color, hex) in expected {
            var red: CGFloat = 0, green: CGFloat = 0, blue: CGFloat = 0, alpha: CGFloat = 0
            color.getRed(&red, green: &green, blue: &blue, alpha: &alpha)
            XCTAssertEqual(Int((red * 255).rounded()), hex >> 16 & 0xFF)
            XCTAssertEqual(Int((green * 255).rounded()), hex >> 8 & 0xFF)
            XCTAssertEqual(Int((blue * 255).rounded()), hex & 0xFF)
        }
    }
}
