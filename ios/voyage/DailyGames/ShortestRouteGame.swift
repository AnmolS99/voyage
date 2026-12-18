import Foundation

/// Shortest Route's rules (#206): get from the start to the end through
/// neighbouring countries in as few guesses as possible. Everything about routes
/// comes from `CountryGraph.borderCrossings`, never a route search. Pinned by
/// `shared/fixtures/daily/shortest_route.json`; Android's `ShortestRouteGame` matches.
struct ShortestRouteGame {
    struct Puzzle: Equatable {
        let start: String
        let end: String
        /// Countries in between on a shortest route, as the server scores it.
        let shortest: Int

        init(start: String, end: String, shortest: Int) {
            self.start = start
            self.end = end
            self.shortest = shortest
        }

        init?(_ puzzle: DailyPuzzle) {
            guard let start = puzzle.payload["start"]?.stringValue,
                  let end = puzzle.payload["end"]?.stringValue,
                  let shortest = puzzle.payload["shortest"]?.intValue else { return nil }
            self.init(start: start, end: end, shortest: shortest)
        }
    }

    /// Each one usable once. The raw values are the bits of `hintsUsed`, as the server takes it.
    enum Hint: Int, CaseIterable {
        case nextCountry = 1
        case allOutlines = 2
        case initials = 4
    }

    enum Entry: Equatable {
        /// `detour` is `detour(of:)` the guess.
        case guessed(detour: Int)
        case solved
        case outOfGuesses
        /// Refused without costing a guess.
        case rejected(Rejection)
    }

    enum Rejection: Equatable {
        case unknown
        case alreadyGuessed
        case startOrEnd
        case gameOver
    }

    /// Guesses allowed beyond the shortest route; the server's `spare`.
    static let spareGuesses = 5
    /// The highest `detour(of:)`: three extra countries, or more, or no route at all.
    static let maxDetour = 3
    static let shareMarks = ["🟩", "🟨", "🟧", "🟥"]
    static let hintMark = "💡"
    /// The bit of `hintsUsed` that tells the server the player gave up.
    static let revealedAnswerBit = 8
    /// The shortest route with no hints. With a hint the same game scores 1, "+0".
    static let perfect = 0

    let puzzle: Puzzle
    private(set) var guesses: [String] = []
    private(set) var hintsUsed = 0
    /// The country the next-country hint showed, kept so a resumed game shows the same one.
    private(set) var revealed: String?
    private(set) var outcome: DailyOutcome?
    private let graph: CountryGraph

    /// `guesses`, `hintsUsed` and `revealed` resume a game in progress.
    init(puzzle: Puzzle, guesses: [String] = [], hintsUsed: Int = 0, revealed: String? = nil, graph: CountryGraph) {
        self.puzzle = puzzle
        self.graph = graph
        self.hintsUsed = hintsUsed
        self.revealed = revealed
        guesses.forEach { _ = guess($0) }
    }

    var budget: Int { puzzle.shortest + Self.spareGuesses }
    var guessesLeft: Int { budget - guesses.count }

    func hasUsed(_ hint: Hint) -> Bool {
        hintsUsed & hint.rawValue != 0
    }

    static func hintCount(_ hintsUsed: Int) -> Int {
        Hint.allCases.filter { hintsUsed & $0.rawValue != 0 }.count
    }

    mutating func guess(_ code: String) -> Entry {
        guard outcome == nil else { return .rejected(.gameOver) }
        guard graph.borderCrossings(code, code) == 0 else { return .rejected(.unknown) }
        guard code != puzzle.start, code != puzzle.end else { return .rejected(.startOrEnd) }
        guard !guesses.contains(code) else { return .rejected(.alreadyGuessed) }

        guesses.append(code)
        if connects(guesses) {
            outcome = DailyOutcome(score: Self.score(extraGuesses: max(guesses.count - puzzle.shortest, 0), hintsUsed: hintsUsed), solved: true)
            return .solved
        }
        if guesses.count >= budget {
            outcome = DailyOutcome(score: Self.score(extraGuesses: guesses.count - puzzle.shortest, hintsUsed: hintsUsed), solved: false)
            return .outOfGuesses
        }
        return .guessed(detour: detour(of: code))
    }

    /// Marks `hint` used. The next-country hint also picks its country, or does
    /// nothing when every country of the route is found.
    mutating func use(_ hint: Hint) -> Bool {
        guard outcome == nil, !hasUsed(hint) else { return false }
        if hint == .nextCountry {
            guard let next = nextCountry else { return false }
            revealed = next
        }
        hintsUsed |= hint.rawValue
        return true
    }

    var canGiveUp: Bool { outcome == nil }

    /// Ends the game unsolved.
    mutating func giveUp() -> DailyOutcome? {
        guard canGiveUp else { return nil }
        hintsUsed |= Self.revealedAnswerBit
        outcome = DailyOutcome(score: Self.score(extraGuesses: max(guesses.count - puzzle.shortest, 0), hintsUsed: hintsUsed), solved: false)
        return outcome
    }

    // MARK: - Routes

    /// Whether `code` is on some shortest route from start to end (both ends included).
    func isOnRoute(_ code: String) -> Bool {
        extraCountries(via: code) == 0
    }

    /// How many more countries the shortest route through `code` needs than a
    /// shortest route, capped at `maxDetour`: 0 on one, `maxDetour` when there is none.
    func detour(of code: String) -> Int {
        min(extraCountries(via: code) ?? Self.maxDetour, Self.maxDetour)
    }

    private func extraCountries(via code: String) -> Int? {
        guard let total = graph.borderCrossings(puzzle.start, puzzle.end),
              let fromStart = graph.borderCrossings(puzzle.start, code),
              let toEnd = graph.borderCrossings(code, puzzle.end) else { return nil }
        return fromStart + toEnd - total
    }

    /// The countries in between on the shortest route through the most guessed
    /// countries, start's side first; a tie takes the earliest country by ISO code.
    var route: [String] {
        let found = Set(guesses)
        var best: [String: (found: Int, path: [String])] = [:]

        func bestFrom(_ code: String) -> (found: Int, path: [String]) {
            if code == puzzle.end { return (0, []) }
            if let known = best[code] { return known }
            let step = (graph.borderCrossings(puzzle.start, code) ?? 0) + 1
            var top: (found: Int, path: [String])?
            for next in graph.neighbors(of: code) where isOnRoute(next) && graph.borderCrossings(puzzle.start, next) == step {
                let rest = bestFrom(next)
                let count = rest.found + (found.contains(next) ? 1 : 0)
                if count > top?.found ?? -1 {
                    top = (count, [next] + rest.path)
                }
            }
            let result = top ?? (0, [])
            best[code] = result
            return result
        }

        return Array(bestFrom(puzzle.start).path.dropLast())
    }

    var revealRoute: [String] { [puzzle.start] + (foundRoute ?? route) + [puzzle.end] }

    /// The countries in between on the shortest chain of neighbours the guesses
    /// make from start to end, start's side first; a tie takes the earliest country
    /// by ISO code. Nil until the guesses connect them.
    var foundRoute: [String]? {
        let allowed = Set(guesses).union([puzzle.start, puzzle.end])
        var distance = [puzzle.end: 0]
        var frontier = [puzzle.end]
        while !frontier.isEmpty {
            var next: [String] = []
            for code in frontier {
                for neighbor in graph.neighbors(of: code) where allowed.contains(neighbor) && distance[neighbor] == nil {
                    distance[neighbor] = distance[code]! + 1
                    next.append(neighbor)
                }
            }
            frontier = next
        }
        guard var steps = distance[puzzle.start] else { return nil }
        var code = puzzle.start
        var path: [String] = []
        while steps > 1 {
            steps -= 1
            let step = steps
            guard let closer = graph.neighbors(of: code).filter({ distance[$0] == step }).min() else { return nil }
            code = closer
            path.append(code)
        }
        return path
    }

    /// What the next-country hint shows: the route's first country not guessed yet.
    var nextCountry: String? {
        route.first { !guesses.contains($0) }
    }

    /// The hint's country while it is still to be guessed, which the globe marks.
    var hinted: String? {
        revealed.flatMap { guesses.contains($0) ? nil : $0 }
    }

    /// Whether the guesses, with the start and end, hold a chain of neighbours
    /// from one to the other.
    private func connects(_ codes: [String]) -> Bool {
        let allowed = Set(codes).union([puzzle.start, puzzle.end])
        var reached: Set<String> = [puzzle.start]
        var frontier = [puzzle.start]
        while let code = frontier.popLast() {
            for next in graph.neighbors(of: code) where allowed.contains(next) && reached.insert(next).inserted {
                frontier.append(next)
            }
        }
        return reached.contains(puzzle.end)
    }

    // MARK: - Text

    /// The first letters of the words in `name` that start with a capital: "DRC".
    static func initials(of name: String) -> String {
        name.split { $0 == " " || $0 == "-" }
            .compactMap(\.first)
            .filter(\.isUppercase)
            .map(String.init)
            .joined()
    }

    /// As the server scores it: `perfect`, or the guesses beyond the shortest route plus one.
    static func score(extraGuesses: Int, hintsUsed: Int) -> Int {
        extraGuesses == 0 && hintsUsed == 0 ? perfect : extraGuesses + 1
    }

    static func extraGuesses(score: Int) -> Int { score - 1 }

    /// Whether an unsolved game ended with guesses left.
    static func gaveUp(_ outcome: DailyOutcome) -> Bool {
        !outcome.solved && extraGuesses(score: outcome.score) < spareGuesses
    }

    /// The result screen's line under the route.
    enum ResultLine: Equatable {
        case perfect
        case outOfGuesses
        case gaveUp
        /// `hints` is nil when none were used, or this device doesn't know.
        case extra(guesses: Int, hints: Int?)
    }

    /// `hints` is how many were used, nil when the game was played on another device.
    static func resultLine(for outcome: DailyOutcome, hints: Int?) -> ResultLine {
        guard outcome.solved else { return gaveUp(outcome) ? .gaveUp : .outOfGuesses }
        guard outcome.score != perfect else { return .perfect }
        return .extra(guesses: extraGuesses(score: outcome.score), hints: hints.flatMap { $0 > 0 ? $0 : nil })
    }

    static func scoreText(for outcome: DailyOutcome) -> String {
        guard outcome.solved else { return gaveUp(outcome) ? DailyStrings.gaveUp : DailyStrings.outOfGuesses }
        return outcome.score == perfect ? DailyStrings.ShortestRoute.perfect : DailyStrings.ShortestRoute.over(extraGuesses(score: outcome.score))
    }

    /// The score, then a mark per guess by its detour, and a
    /// bulb per hint.
    static func shareSummary(for outcome: DailyOutcome, puzzle: Puzzle, guesses: [String], hintsUsed: Int, graph: CountryGraph) -> String {
        let game = ShortestRouteGame(puzzle: puzzle, graph: graph)
        let marks = guesses.map { shareMarks[game.detour(of: $0)] }.joined()
        let hints = String(repeating: hintMark, count: hintCount(hintsUsed))
        let line = [marks, hints].filter { !$0.isEmpty }.joined(separator: " ")
        return line.isEmpty ? scoreText(for: outcome) : scoreText(for: outcome) + "\n" + line
    }
}
