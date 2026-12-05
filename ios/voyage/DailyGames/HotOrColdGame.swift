import Foundation

/// Hot or Cold's rules (#205): find the day's country by tapping countries, each
/// one scored by its border distance to the answer. Pinned by
/// `shared/fixtures/daily/hot_or_cold.json`; Android's `HotOrColdGame` matches.
struct HotOrColdGame {
    struct Guess: Equatable {
        let code: String
        let km: Int
        let step: Int
    }

    enum Tap: Equatable {
        /// The first tap on a country: it is marked, not yet guessed.
        case marked
        case guessed(Guess)
        case solved(Guess)
        /// A country already guessed, or the game is over.
        case ignored
    }

    /// The upper bounds of heat steps 1 to 5. Step 0 is a neighbour (0 km), step 6 the rest.
    static let heatCeilingsKm = [500, 1000, 2000, 4000, 8000]
    static let shareMarks = ["🔥", "🟥", "🟧", "🟨", "🟩", "🟦", "⬜"]
    static let shareAnswerMark = "✅"
    static let shareLimit = 20
    static let listLimit = 3

    let answer: String
    private(set) var guesses: [Guess] = []
    private(set) var pendingGuess: String?
    private(set) var outcome: DailyOutcome?
    private let distanceKm: (String, String) -> Int?

    /// `guesses` resumes a game in progress.
    init(answer: String, guesses: [String] = [], distanceKm: @escaping (String, String) -> Int?) {
        self.answer = answer
        self.distanceKm = distanceKm
        guesses.forEach { _ = guess($0) }
    }

    var codes: [String] { guesses.map(\.code) }

    /// What the guess list shows: the closest guesses first (the newer of a tie
    /// first), at most `listLimit`, always keeping the newest in view.
    var listed: [Guess] {
        let closest = guesses.enumerated()
            .sorted { ($0.element.km, -$0.offset) < ($1.element.km, -$1.offset) }
            .map(\.element)
        let shown = Array(closest.prefix(Self.listLimit))
        guard let newest = guesses.last, !shown.contains(newest) else { return shown }
        return shown.prefix(Self.listLimit - 1) + [newest]
    }

    static func step(km: Int) -> Int {
        guard km > 0 else { return 0 }
        return (heatCeilingsKm.firstIndex { km < $0 } ?? heatCeilingsKm.count) + 1
    }

    static func answer(in puzzle: DailyPuzzle) -> String? {
        puzzle.payload["answer"]?.stringValue
    }

    mutating func tap(_ code: String) -> Tap {
        guard outcome == nil, !codes.contains(code) else { return .ignored }
        guard code == pendingGuess else {
            pendingGuess = code
            return .marked
        }
        pendingGuess = nil
        let guess = guess(code)
        return outcome == nil ? .guessed(guess) : .solved(guess)
    }

    /// Ends the game unsolved. Nil before the first guess: there's nothing to give up.
    mutating func giveUp() -> DailyOutcome? {
        guard outcome == nil, !guesses.isEmpty else { return nil }
        pendingGuess = nil
        outcome = DailyOutcome(score: guesses.count, solved: false)
        return outcome
    }

    private mutating func guess(_ code: String) -> Guess {
        let km = distanceKm(code, answer) ?? .max
        let guess = Guess(code: code, km: km, step: Self.step(km: km))
        guesses.append(guess)
        if code == answer {
            outcome = DailyOutcome(score: guesses.count, solved: true)
        }
        return guess
    }

    static func scoreText(for outcome: DailyOutcome) -> String {
        outcome.solved ? DailyStrings.HotOrCold.found(outcome.score) : DailyStrings.HotOrCold.gaveUp(outcome.score)
    }

    /// The score, then a mark per guess by its heat: how the search went, not where it ended.
    static func shareSummary(for outcome: DailyOutcome, answer: String, guesses: [String], distanceKm: (String, String) -> Int?) -> String {
        let score = scoreText(for: outcome)
        guard !guesses.isEmpty else { return score }
        let marks = guesses.map { $0 == answer ? shareAnswerMark : shareMarks[step(km: distanceKm($0, answer) ?? .max)] }
        let overflow = marks.count > shareLimit ? " +\(marks.count - shareLimit)" : ""
        return score + "\n" + marks.prefix(shareLimit).joined() + overflow
    }
}
