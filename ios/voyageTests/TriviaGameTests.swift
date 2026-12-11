import XCTest
@testable import voyage

/// `shared/fixtures/daily/trivia.json`, which Android's `TriviaGameTest` and the
/// server's pgTAP read too.
final class TriviaGameTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Marks: Decodable { let right, wrong, hint: String }
        struct Share: Decodable {
            let name, answer: String
            let guesses: [String]
            let hintsUsed: Int
            let solved: Bool
            let summary: String

            enum CodingKeys: String, CodingKey {
                case name, answer, guesses, solved, summary
                case hintsUsed = "hints_used"
            }
        }
        struct Case: Decodable {
            struct App: Decodable {
                let guesses: [String]
                let hintsUsed: Int
                let outcome: DailyOutcome?

                enum CodingKeys: String, CodingKey {
                    case guesses, outcome
                    case hintsUsed = "hints_used"
                }
            }
            let name: String
            let puzzle: [String: String]
            let moves: [String]?
            let app: App?
        }
        let maxGuesses: Int
        let hintAfterWrongGuesses: Int
        let shareMarks: Marks
        let share: [Share]
        let cases: [Case]
    }

    private static let fixture: Fixture = {
        let url = Bundle(for: TriviaGameTests.self).url(forResource: "trivia", withExtension: "json")!
        return try! JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))
    }()

    private func puzzle(_ payload: [String: String]) throws -> TriviaGame.Puzzle {
        try XCTUnwrap(parse(payload))
    }

    private func parse(_ payload: [String: String]) -> TriviaGame.Puzzle? {
        TriviaGame.Puzzle(DailyPuzzle(date: "2026-12-06", game: .trivia, payload: payload.mapValues { .string($0) }))
    }

    func testRulesMatchTheFixture() {
        XCTAssertEqual(TriviaGame.maxGuesses, Self.fixture.maxGuesses)
        XCTAssertEqual(TriviaGame.hintAfterWrongGuesses, Self.fixture.hintAfterWrongGuesses)
        XCTAssertEqual(TriviaGame.rightMark, Self.fixture.shareMarks.right)
        XCTAssertEqual(TriviaGame.wrongMark, Self.fixture.shareMarks.wrong)
        XCTAssertEqual(TriviaGame.hintMark, Self.fixture.shareMarks.hint)
    }

    func testCases() throws {
        for vector in Self.fixture.cases {
            guard let moves = vector.moves, let expected = vector.app else { continue }
            var game = TriviaGame(puzzle: try puzzle(vector.puzzle))
            for move in moves {
                switch move {
                case "hint": _ = game.useHint()
                case "reveal": _ = game.giveUp()
                default: _ = game.guess(move)
                }
            }
            XCTAssertEqual(game.guesses, expected.guesses, vector.name)
            XCTAssertEqual(game.hintsUsed, expected.hintsUsed, vector.name)
            XCTAssertEqual(game.outcome, expected.outcome, vector.name)
        }
    }

    func testResumesWhereItWasLeft() throws {
        for vector in Self.fixture.cases {
            guard let expected = vector.app, expected.outcome.map(TriviaGame.gaveUp) != true else { continue }
            let game = TriviaGame(puzzle: try puzzle(vector.puzzle), guesses: expected.guesses, hintsUsed: expected.hintsUsed)
            XCTAssertEqual(game.guesses, expected.guesses, vector.name)
            XCTAssertEqual(game.hintsUsed, expected.hintsUsed, vector.name)
            XCTAssertEqual(game.outcome, expected.outcome, vector.name)
        }
    }

    func testTheCapitalNeedsItsCountry() {
        XCTAssertNil(parse(["question": "?", "answer_type": "capital", "answer": "La Paz", "hint": "…"]))
    }

    func testReadsMoreAtAnHttpsSourceOnly() throws {
        let payload = try XCTUnwrap(Self.fixture.cases.first?.puzzle)
        XCTAssertEqual(try puzzle(payload).source?.absoluteString, payload["source"])
        XCTAssertNil(try puzzle(payload.merging(["source": "http://example.com"]) { $1 }).source)
    }

    func testShareSummaries() {
        for vector in Self.fixture.share {
            let outcome = DailyOutcome(score: vector.guesses.count, solved: vector.solved)
            XCTAssertEqual(
                TriviaGame.shareSummary(for: outcome, answer: vector.answer, guesses: vector.guesses, hintsUsed: vector.hintsUsed),
                vector.summary,
                vector.name
            )
        }
    }
}
