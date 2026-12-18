import UIKit
import XCTest
@testable import voyage

/// `shared/fixtures/daily/shortest_route.json`, which Android's `ShortestRouteGameTest`
/// and the server's pgTAP read too.
final class ShortestRouteGameTests: XCTestCase {
    private struct Puzzle: Decodable {
        let start, end: String
        let shortest: Int
        var game: ShortestRouteGame.Puzzle { .init(start: start, end: end, shortest: shortest) }
    }

    private struct Fixture: Decodable {
        struct Detour: Decodable { let name, start, end, guess: String; let detour: Int }
        struct Route: Decodable { let name, start, end: String; let found, route: [String]; let next: String? }
        struct Initials: Decodable { let name, initials: String }
        struct FoundRoute: Decodable { let name, start, end: String; let guesses: [String]; let route: [String]? }
        struct ResultLine: Decodable {
            struct Line: Decodable { let kind: String; let extraGuesses: Int?; let hints: Int? }
            let name: String
            let outcome: DailyOutcome
            let hints: Int?
            let line: Line
        }
        struct Share: Decodable {
            let name: String
            let puzzle: Puzzle
            let guesses: [String]
            let hints_used: Int
            let outcome: DailyOutcome
            let summary: String
        }
        struct Case: Decodable {
            struct App: Decodable { let accepted: [String]; let outcome: DailyOutcome? }
            let name: String
            let puzzle: Puzzle
            let guesses: [String]
            let hints_used: Int?
            let app: App?
        }
        let spareGuesses: Int
        let detours: [Detour]
        let routes: [Route]
        let foundRoutes: [FoundRoute]
        let resultLines: [ResultLine]
        let initials: [Initials]
        let share: [Share]
        let cases: [Case]
    }

    private static let fixture: Fixture = {
        let url = Bundle(for: ShortestRouteGameTests.self).url(forResource: "shortest_route", withExtension: "json")!
        return try! JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))
    }()

    private let graph = CountryDataCache.shared.countryGraph

    private func game(_ start: String, _ end: String, guesses: [String] = []) -> ShortestRouteGame {
        let shortest = (graph.borderCrossings(start, end) ?? 1) - 1
        return ShortestRouteGame(puzzle: .init(start: start, end: end, shortest: shortest), guesses: guesses, graph: graph)
    }

    func testBudget() {
        XCTAssertEqual(ShortestRouteGame.spareGuesses, Self.fixture.spareGuesses)
        XCTAssertEqual(game("PT", "PL").budget, 3 + Self.fixture.spareGuesses)
    }

    func testDetours() {
        for vector in Self.fixture.detours {
            XCTAssertEqual(game(vector.start, vector.end).detour(of: vector.guess), vector.detour, vector.name)
        }
    }

    func testRoutesAndTheNextCountryHint() {
        for vector in Self.fixture.routes {
            let game = game(vector.start, vector.end, guesses: vector.found)
            XCTAssertEqual(game.route, vector.route, vector.name)
            XCTAssertEqual(game.nextCountry, vector.next, vector.name)
        }
    }

    func testFoundRoutes() {
        for vector in Self.fixture.foundRoutes {
            let game = game(vector.start, vector.end, guesses: vector.guesses)
            XCTAssertEqual(game.foundRoute, vector.route, vector.name)
            XCTAssertEqual(game.revealRoute, [vector.start] + (vector.route ?? game.route) + [vector.end], vector.name)
        }
    }

    func testResultLines() {
        for vector in Self.fixture.resultLines {
            let expected: ShortestRouteGame.ResultLine = switch vector.line.kind {
            case "perfect": .perfect
            case "outOfGuesses": .outOfGuesses
            case "gaveUp": .gaveUp
            default: .extra(guesses: vector.line.extraGuesses ?? -1, hints: vector.line.hints)
            }
            XCTAssertEqual(ShortestRouteGame.resultLine(for: vector.outcome, hints: vector.hints), expected, vector.name)
        }
    }

    func testInitials() {
        for vector in Self.fixture.initials {
            XCTAssertEqual(ShortestRouteGame.initials(of: vector.name), vector.initials, vector.name)
        }
    }

    func testCases() {
        for vector in Self.fixture.cases {
            guard let expected = vector.app else { continue }
            var game = ShortestRouteGame(puzzle: vector.puzzle.game, graph: graph)
            for hint in ShortestRouteGame.Hint.allCases where (vector.hints_used ?? 0) & hint.rawValue != 0 {
                XCTAssertTrue(game.use(hint), vector.name)
            }
            vector.guesses.forEach { _ = game.guess($0) }
            if (vector.hints_used ?? 0) & ShortestRouteGame.revealedAnswerBit != 0 {
                XCTAssertNotNil(game.giveUp(), vector.name)
                XCTAssertEqual(game.hintsUsed, vector.hints_used, vector.name)
            }
            XCTAssertEqual(game.guesses, expected.accepted, vector.name)
            XCTAssertEqual(game.outcome, expected.outcome, vector.name)
        }
    }

    func testShareSummaries() {
        for vector in Self.fixture.share {
            XCTAssertEqual(
                ShortestRouteGame.shareSummary(for: vector.outcome, puzzle: vector.puzzle.game, guesses: vector.guesses, hintsUsed: vector.hints_used, graph: graph),
                vector.summary,
                vector.name
            )
        }
    }

    func testRejectionsSayWhy() {
        var game = game("PT", "PL")
        XCTAssertEqual(game.guess("ZZ"), .rejected(.unknown))
        XCTAssertEqual(game.guess("PL"), .rejected(.startOrEnd))
        XCTAssertEqual(game.guess("IT"), .guessed(detour: 2))
        XCTAssertEqual(game.guess("IT"), .rejected(.alreadyGuessed))
        XCTAssertEqual(game.guessesLeft, 7)
    }

    func testEachHintOnceAndTheRevealedCountryStays() {
        var game = game("FR", "HU")
        XCTAssertTrue(game.use(.nextCountry))
        XCTAssertEqual(game.revealed, "CH")
        XCTAssertEqual(game.hinted, "CH")
        XCTAssertFalse(game.use(.nextCountry))
        _ = game.guess("IT")
        XCTAssertEqual(game.revealed, "CH")
        XCTAssertTrue(game.use(.initials))
        XCTAssertEqual(game.hintsUsed, 5)
        XCTAssertEqual(ShortestRouteGame.hintCount(game.hintsUsed), 2)

        var resumed = ShortestRouteGame(puzzle: game.puzzle, guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed, graph: graph)
        XCTAssertEqual(resumed.revealed, "CH")
        XCTAssertTrue(resumed.hasUsed(.initials))
        XCTAssertFalse(resumed.hasUsed(.allOutlines))

        _ = resumed.guess("CH")
        XCTAssertEqual(resumed.revealed, "CH")
        XCTAssertNil(resumed.hinted)
    }

    func testGivesUpOnlyWhileItIsPlayed() {
        var game = game("PT", "PL")
        XCTAssertEqual(game.giveUp()?.solved, false)
        XCTAssertNil(game.giveUp())
        XCTAssertEqual(game.guess("FR"), .rejected(.gameOver))

        var solved = self.game("PT", "PL", guesses: ["ES", "FR", "DE"])
        XCTAssertNil(solved.giveUp())
        XCTAssertEqual(solved.hintsUsed, 0)
    }

    func testPuzzleFromThePayload() {
        let puzzle = DailyPuzzle(date: "2027-01-01", game: .shortestRoute, payload: ["start": .string("PT"), "end": .string("PL"), "shortest": .integer(3)])
        XCTAssertEqual(ShortestRouteGame.Puzzle(puzzle), .init(start: "PT", end: "PL", shortest: 3))
    }

    func testFramingTwoCountriesHoldsBoth() throws {
        let portugal = try XCTUnwrap(CountryHitTester.shared.focus(of: "Portugal"))
        let poland = try XCTUnwrap(CountryHitTester.shared.focus(of: "Poland"))
        let both = CountryFocus.enclosing(portugal, poland)
        for focus in [portugal, poland] {
            let apart = Self.degreesApart(both, focus)
            XCTAssertLessThanOrEqual(apart + focus.radiusDegrees, both.radiusDegrees + 1e-6)
        }
        XCTAssertEqual(CountryFocus.enclosing(portugal, portugal).radiusDegrees, portugal.radiusDegrees, accuracy: 1e-9)
    }

    func testColorsMatchAndroid() {
        let expected: [(UIColor, Int)] = [
            (AppColors.routeUI[0], 0x39D6A0),
            (AppColors.routeUI[1], 0xFFD166),
            (AppColors.routeUI[2], 0xFF945C),
            (AppColors.routeUI[3], 0xFF647C),
            (AppColors.routeEndsUI, 0xFFE2B8),
            (AppColors.gameOcean, 0x2A6173),
            (AppColors.gameGrid, 0x447988),
        ]
        XCTAssertEqual(AppColors.routeUI.count, ShortestRouteGame.maxDetour + 1)
        XCTAssertEqual(ShortestRouteGame.shareMarks.count, AppColors.routeUI.count)
        for (color, hex) in expected {
            var red: CGFloat = 0, green: CGFloat = 0, blue: CGFloat = 0, alpha: CGFloat = 0
            color.getRed(&red, green: &green, blue: &blue, alpha: &alpha)
            XCTAssertEqual(Int((red * 255).rounded()), hex >> 16 & 0xFF)
            XCTAssertEqual(Int((green * 255).rounded()), hex >> 8 & 0xFF)
            XCTAssertEqual(Int((blue * 255).rounded()), hex & 0xFF)
        }
    }

    private static func degreesApart(_ a: CountryFocus, _ b: CountryFocus) -> Double {
        let (la, lb) = (a.lat * .pi / 180, b.lat * .pi / 180)
        let cosine = sin(la) * sin(lb) + cos(la) * cos(lb) * cos((a.lon - b.lon) * .pi / 180)
        return acos(max(-1, min(1, cosine))) * 180 / .pi
    }
}
