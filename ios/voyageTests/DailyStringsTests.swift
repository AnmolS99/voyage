import XCTest
@testable import voyage

/// What the Daily tab says matches `shared/fixtures/daily/strings.json`, as
/// Android's `DailyStringsTest` checks too.
final class DailyStringsTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Countdown: Decodable { let seconds: Double, text: String }
        let games: [String: String]
        let title, countdown, countdownMinutes, notStarted, inProgress, unavailable: String
        let locked, toast, betterThan, players, share, readMore, shareText: String
        let outOfGuesses, alreadyGuessed, unknownCountry, itWas: String
        let revealAnswer, revealTitle, revealMessage, keepPlaying, gaveUp: String
        let guessesLeft, streak, gaveUpAfter: HotOrCold.Plural
        let countdownVectors: [Countdown]
        let hotOrCold: HotOrCold
        let shortestRoute: ShortestRoute
        let trivia: Trivia
    }

    private struct ShortestRoute: Decodable {
        let prompt, flagPrompt, placeholder, perfect, over, startOrEnd: String
        let nextCountry, allOutlines, initials: String
        let resultPerfect, noExtraGuesses, someHintsUsed, extraGuessesAndHints: String
        let hintsUsed, extraGuesses: HotOrCold.Plural
    }

    private struct Trivia: Decodable {
        let countryPlaceholder, capitalPlaceholder, unknownCapital, showHint, hintLocked, hintUsed: String
        let solved: HotOrCold.Plural
    }

    private struct HotOrCold: Decodable {
        struct Plural: Decodable { let one, other: String }
        let prompt, start, confirm, km, neighbour: String
        let found: Plural
    }

    private func fill(_ template: String, _ values: [String: Any]) -> String {
        values.reduce(template) { $0.replacingOccurrences(of: "{\($1.key)}", with: "\($1.value)") }
    }

    func testShortestRouteStringsMatchTheSharedFixture() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "strings", withExtension: "json"))
        let route = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url)).shortestRoute
        typealias Strings = DailyStrings.ShortestRoute
        XCTAssertEqual(Strings.prompt(from: "Portugal", to: "Poland"), fill(route.prompt, ["start": "Portugal", "end": "Poland"]))
        XCTAssertEqual(Strings.flagPrompt(from: "🇵🇹", to: "🇵🇱"), fill(route.flagPrompt, ["start": "🇵🇹", "end": "🇵🇱"]))
        XCTAssertEqual(Strings.placeholder, route.placeholder)
        XCTAssertEqual(Strings.perfect, route.perfect)
        XCTAssertEqual(Strings.over(2), fill(route.over, ["n": 2]))
        XCTAssertEqual(Strings.startOrEnd("Poland"), fill(route.startOrEnd, ["country": "Poland"]))
        XCTAssertEqual(Strings.nextCountry, route.nextCountry)
        XCTAssertEqual(Strings.allOutlines, route.allOutlines)
        XCTAssertEqual(Strings.initials, route.initials)
        XCTAssertEqual(Strings.hintsUsed(1), fill(route.hintsUsed.one, ["n": 1]))
        XCTAssertEqual(Strings.hintsUsed(3), fill(route.hintsUsed.other, ["n": 3]))
        XCTAssertEqual(Strings.resultPerfect, route.resultPerfect)
        XCTAssertEqual(Strings.extraGuesses(1), fill(route.extraGuesses.one, ["n": 1]))
        XCTAssertEqual(Strings.extraGuesses(4), fill(route.extraGuesses.other, ["n": 4]))
        XCTAssertEqual(Strings.noExtraGuesses("2 hints used"), fill(route.noExtraGuesses, ["hints": "2 hints used"]))
        XCTAssertEqual(Strings.someHintsUsed, route.someHintsUsed)
        XCTAssertEqual(
            Strings.extraGuessesAndHints("1 extra guess", "1 hint used"),
            fill(route.extraGuessesAndHints, ["guesses": "1 extra guess", "hints": "1 hint used"])
        )
    }

    func testTriviaStringsMatchTheSharedFixture() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "strings", withExtension: "json"))
        let trivia = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url)).trivia
        typealias Strings = DailyStrings.Trivia
        XCTAssertEqual(Strings.countryPlaceholder, trivia.countryPlaceholder)
        XCTAssertEqual(Strings.capitalPlaceholder, trivia.capitalPlaceholder)
        XCTAssertEqual(Strings.unknownCapital("Atlantis"), fill(trivia.unknownCapital, ["name": "Atlantis"]))
        XCTAssertEqual(Strings.showHint, trivia.showHint)
        XCTAssertEqual(Strings.hintLocked, trivia.hintLocked)
        XCTAssertEqual(Strings.hintUsed, trivia.hintUsed)
        XCTAssertEqual(Strings.solved(1), fill(trivia.solved.one, ["n": 1]))
        XCTAssertEqual(Strings.solved(4), fill(trivia.solved.other, ["n": 4]))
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
        XCTAssertEqual(DailyStrings.readMore, fixture.readMore)
        XCTAssertEqual(DailyStrings.outOfGuesses, fixture.outOfGuesses)
        XCTAssertEqual(DailyStrings.alreadyGuessed("Spain"), fill(fixture.alreadyGuessed, ["country": "Spain"]))
        XCTAssertEqual(DailyStrings.unknownCountry("Atlantis"), fill(fixture.unknownCountry, ["name": "Atlantis"]))
        XCTAssertEqual(DailyStrings.itWas("Peru"), fill(fixture.itWas, ["answer": "Peru"]))
        XCTAssertEqual(DailyStrings.revealAnswer, fixture.revealAnswer)
        XCTAssertEqual(DailyStrings.revealTitle, fixture.revealTitle)
        XCTAssertEqual(DailyStrings.revealMessage, fixture.revealMessage)
        XCTAssertEqual(DailyStrings.keepPlaying, fixture.keepPlaying)
        XCTAssertEqual(DailyStrings.gaveUp, fixture.gaveUp)
        XCTAssertEqual(DailyStrings.gaveUpAfter(0), fixture.gaveUp)
        XCTAssertEqual(DailyStrings.gaveUpAfter(1), fill(fixture.gaveUpAfter.one, ["n": 1]))
        XCTAssertEqual(DailyStrings.gaveUpAfter(4), fill(fixture.gaveUpAfter.other, ["n": 4]))
        XCTAssertEqual(DailyStrings.guessesLeft(1), fill(fixture.guessesLeft.one, ["n": 1]))
        XCTAssertEqual(DailyStrings.guessesLeft(8), fill(fixture.guessesLeft.other, ["n": 8]))
        XCTAssertEqual(DailyStrings.streak(1), fill(fixture.streak.one, ["n": 1]))
        XCTAssertEqual(DailyStrings.streak(3), fill(fixture.streak.other, ["n": 3]))
        XCTAssertEqual(DailyStrings.betterThan(12), fill(fixture.betterThan, ["percent": 12]))
        XCTAssertEqual(DailyStrings.players("12,340", solvedPercent: 64), fill(fixture.players, ["players": "12,340", "percent": 64]))
        for game in DailyGame.allCases {
            XCTAssertEqual(
                DailyStrings.shareText(game: game, day: "2026-11-30", summary: "Solved in 2"),
                fill(fixture.shareText, ["game": DailyStrings.name(of: game), "slug": game.rawValue.replacingOccurrences(of: "_", with: "-"), "day": "2026-11-30", "summary": "Solved in 2"])
            )
        }
        XCTAssertEqual(DailyStrings.countdown(secondsLeft: 18_720), fill(fixture.countdown, ["hours": 5, "minutes": 12]))
        XCTAssertEqual(DailyStrings.countdown(secondsLeft: 59), fill(fixture.countdownMinutes, ["minutes": 1]))
        for vector in fixture.countdownVectors {
            XCTAssertEqual(DailyStrings.countdown(secondsLeft: vector.seconds), vector.text)
        }

        let hotOrCold = fixture.hotOrCold
        typealias Strings = DailyStrings.HotOrCold
        XCTAssertEqual(Strings.prompt, hotOrCold.prompt)
        XCTAssertEqual(Strings.start, hotOrCold.start)
        XCTAssertEqual(Strings.confirm, hotOrCold.confirm)
        XCTAssertEqual(Strings.neighbour, hotOrCold.neighbour)
        XCTAssertEqual(Strings.km(554), fill(hotOrCold.km, ["km": 554]))
        XCTAssertEqual(Strings.found(1), fill(hotOrCold.found.one, ["n": 1]))
        XCTAssertEqual(Strings.found(4), fill(hotOrCold.found.other, ["n": 4]))
    }
}
