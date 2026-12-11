import Foundation

/// Trivia's rules (#204): answer the day's question with a country or one capital
/// in up to `maxGuesses` guesses. The hint is the player's choice, open after
/// `hintAfterWrongGuesses` wrong guesses, and doesn't change the score. Pinned by
/// `shared/fixtures/daily/trivia.json`; Android's `TriviaGame` matches.
struct TriviaGame {
    enum AnswerType: String {
        case country
        case capital
    }

    struct Puzzle: Equatable {
        let question: String
        let answerType: AnswerType
        /// An ISO code, or a capital's name exactly as in the dataset.
        let answer: String
        /// The ISO code of the country the answer is, or is the capital of.
        let country: String
        let hint: String
        /// Where the fact comes from, for the player to read more once the game is over.
        let source: URL?

        init?(_ puzzle: DailyPuzzle) {
            let payload = puzzle.payload
            guard let question = payload["question"]?.stringValue,
                  let answerType = payload["answer_type"]?.stringValue.flatMap(AnswerType.init),
                  let answer = payload["answer"]?.stringValue,
                  let hint = payload["hint"]?.stringValue else { return nil }
            self.question = question
            self.answerType = answerType
            self.answer = answer
            self.hint = hint
            source = payload["source"]?.stringValue.flatMap(URL.init(string:)).flatMap { $0.scheme == "https" ? $0 : nil }
            switch answerType {
            case .country: country = answer
            case .capital:
                guard let country = payload["country"]?.stringValue else { return nil }
                self.country = country
            }
        }
    }

    enum Entry: Equatable {
        case wrong
        case solved
        case outOfGuesses
        /// Refused without costing a guess.
        case alreadyGuessed
        case gameOver
    }

    static let maxGuesses = 5
    static let hintAfterWrongGuesses = 2
    static let rightMark = "🟩"
    static let wrongMark = "🟥"
    static let hintMark = "💡"

    let puzzle: Puzzle
    /// ISO codes for a country question, capital names for a capital one.
    private(set) var guesses: [String] = []
    private(set) var hintsUsed = 0
    private(set) var outcome: DailyOutcome?

    /// `guesses` and `hintsUsed` resume a game in progress.
    init(puzzle: Puzzle, guesses: [String] = [], hintsUsed: Int = 0) {
        self.puzzle = puzzle
        guesses.forEach { _ = guess($0) }
        self.hintsUsed = hintsUsed
    }

    var wrongGuesses: Int { guesses.filter { $0 != puzzle.answer }.count }
    var hintShown: Bool { hintsUsed > 0 }
    var canUseHint: Bool { outcome == nil && !hintShown && wrongGuesses >= Self.hintAfterWrongGuesses }

    mutating func guess(_ answer: String) -> Entry {
        guard outcome == nil else { return .gameOver }
        guard !guesses.contains(answer) else { return .alreadyGuessed }
        guesses.append(answer)
        if answer == puzzle.answer {
            outcome = DailyOutcome(score: guesses.count, solved: true)
            return .solved
        }
        if guesses.count == Self.maxGuesses {
            outcome = DailyOutcome(score: guesses.count, solved: false)
            return .outOfGuesses
        }
        return .wrong
    }

    mutating func useHint() -> Bool {
        guard canUseHint else { return false }
        hintsUsed = 1
        return true
    }

    var canGiveUp: Bool { outcome == nil }

    /// Ends the game unsolved.
    mutating func giveUp() -> DailyOutcome? {
        guard canGiveUp else { return nil }
        outcome = DailyOutcome(score: guesses.count, solved: false)
        return outcome
    }

    /// Whether an unsolved game ended with guesses left.
    static func gaveUp(_ outcome: DailyOutcome) -> Bool {
        !outcome.solved && outcome.score < maxGuesses
    }

    static func scoreText(for outcome: DailyOutcome) -> String {
        guard outcome.solved else { return gaveUp(outcome) ? DailyStrings.gaveUpAfter(outcome.score) : DailyStrings.outOfGuesses }
        return DailyStrings.Trivia.solved(outcome.score)
    }

    /// The score, then a mark per guess, and a bulb when the hint was used.
    static func shareSummary(for outcome: DailyOutcome, answer: String, guesses: [String], hintsUsed: Int) -> String {
        let marks = guesses.map { $0 == answer ? rightMark : wrongMark }.joined()
        let line = [marks, hintsUsed > 0 ? hintMark : ""].filter { !$0.isEmpty }.joined(separator: " ")
        return line.isEmpty ? scoreText(for: outcome) : scoreText(for: outcome) + "\n" + line
    }
}
