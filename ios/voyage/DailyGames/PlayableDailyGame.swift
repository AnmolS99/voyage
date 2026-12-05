import SwiftUI

/// What the Daily tab needs from one game: how to show its score, a spoiler-free
/// summary to share, and the screen it is played on. Each game (#204, #205, #206)
/// adds one to `DailyGames.playable`. Android's `PlayableDailyGame` matches.
@MainActor
protocol PlayableDailyGame {
    var game: DailyGame { get }
    /// "Perfect", "+2", "3 clicks", "Solved in 2".
    func scoreText(for outcome: DailyOutcome) -> String
    /// A summary that gives nothing of the answer away. `guesses` are the day's
    /// moves on this device, empty when the game was played on another one.
    func shareSummary(for outcome: DailyOutcome, puzzle: DailyPuzzle, guesses: [String]) -> String
    /// The day's answer for the result screen, once the game is over: "Peru 🇵🇪".
    func answer(in puzzle: DailyPuzzle) -> String?
    /// The game, full screen. It resumes from `session.progress`, saves each move
    /// with `session.save`, and ends with `session.finish`. `globe` is the main
    /// globe, for a game globe that looks like it (`GlobeState.forGame`).
    func playView(puzzle: DailyPuzzle, session: DailyGameSession, globe: GlobeState) -> AnyView
}

@MainActor
enum DailyGames {
    static let playable: [any PlayableDailyGame] = [HotOrColdDailyGame()]
}

/// One game opened from the hub, for today: being played, then its result.
@MainActor
@Observable
final class DailyGameSession: Identifiable {
    enum StatsState: Equatable {
        case loading
        case loaded(DailyWorldStats)
        /// Offline, no account, or the server had nothing: the result shows alone.
        case unavailable
    }

    let game: any PlayableDailyGame
    let puzzle: DailyPuzzle
    private(set) var progress: DailyGamesStore.Progress
    private(set) var outcome: DailyOutcome?
    private(set) var stats: StatsState = .loading

    nonisolated let id: DailyGame
    var day: String { puzzle.date }

    private let onSave: (DailyGamesStore.Progress) -> Void
    private let onFinish: (DailyGameSession, DailyResult, DailyOutcome) -> Void

    init(
        game: any PlayableDailyGame,
        puzzle: DailyPuzzle,
        progress: DailyGamesStore.Progress,
        outcome: DailyOutcome? = nil,
        onSave: @escaping (DailyGamesStore.Progress) -> Void,
        onFinish: @escaping (DailyGameSession, DailyResult, DailyOutcome) -> Void
    ) {
        self.game = game
        id = game.game
        self.puzzle = puzzle
        self.progress = progress
        self.outcome = outcome
        self.onSave = onSave
        self.onFinish = onFinish
    }

    func save(guesses: [String], hintsUsed: Int = 0) {
        guard outcome == nil else { return }
        progress.guesses = guesses
        progress.hintsUsed = hintsUsed
        onSave(progress)
    }

    /// The game is over: `outcome` is the game's own scoring, which the server repeats.
    func finish(guesses: [String], hintsUsed: Int = 0, graphVersion: String? = nil, outcome: DailyOutcome) {
        guard self.outcome == nil else { return }
        save(guesses: guesses, hintsUsed: hintsUsed)
        self.outcome = outcome
        let result = DailyResult(day: day, game: game.game, guesses: guesses, hintsUsed: hintsUsed, graphVersion: graphVersion)
        onFinish(self, result, outcome)
    }

    func show(_ stats: StatsState) {
        self.stats = stats
    }
}
