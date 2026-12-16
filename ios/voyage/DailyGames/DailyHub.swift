import Foundation
import Observation

/// Where one of today's games stands, as its card on the hub shows it.
enum DailyCardState: Equatable {
    /// No puzzle today, or the app can't play this game yet.
    case unavailable
    case notStarted
    case inProgress
    case done(DailyOutcome)

    /// How the card is marked: its outline, status color and trailing icon.
    var mark: DailyCardMark {
        switch self {
        case .unavailable, .notStarted: .unmarked
        case .inProgress: .inProgress
        case .done(let outcome): outcome.solved ? .solved : .failed
        }
    }
}

/// A card's mark on the hub: started games in terracotta, solved in green,
/// failed in red, the rest unmarked.
enum DailyCardMark: Equatable {
    case unmarked, inProgress, solved, failed
}

/// The Daily tab: today's three games, their streaks, and the game being played.
/// Only today can be played. At local midnight `tick` moves the hub to the new
/// day and closes, without a result, any game left in progress.
@MainActor
@Observable
final class DailyHub {
    private(set) var today: String
    private(set) var puzzles: [DailyGame: DailyPuzzle] = [:]
    var presented: DailyGameSession?
    var requestedGame: DailyGame?

    let store: DailyGamesStore
    private let account: UserAccount
    private let source: DailyPuzzles
    private let outbox: ResultOutbox
    private let backend: any DailyBackend
    private let games: [DailyGame: any PlayableDailyGame]
    private let now: () -> Date
    private var hasMergedServerResults = false

    init(
        account: UserAccount,
        puzzles: DailyPuzzles,
        outbox: ResultOutbox,
        backend: any DailyBackend,
        store: DailyGamesStore,
        games: [any PlayableDailyGame] = DailyGames.playable,
        now: @escaping () -> Date = Date.init
    ) {
        self.account = account
        source = puzzles
        self.outbox = outbox
        self.backend = backend
        self.store = store
        self.games = Dictionary(games.map { ($0.game, $0) }) { first, _ in first }
        self.now = now
        today = DailyDate.string(from: now())
    }

    /// Before the first new puzzle the tab keeps the old daily.
    var isLive: Bool { store.isLive }

    var isLocked: Bool { !account.hasAccount }

    /// Today's puzzles are here and there's still one to play.
    var hasUnplayedGame: Bool {
        !isLocked && DailyGame.allCases.contains { [.notStarted, .inProgress].contains(cardState(of: $0)) }
    }

    /// The tab's badge: a game left to play, until the tab is opened that day.
    var showsBadge: Bool {
        hasUnplayedGame && store.visitedDay != today
    }

    func markVisited() {
        store.markVisited(today)
    }

    func cardState(of game: DailyGame) -> DailyCardState {
        guard puzzles[game] != nil, games[game] != nil else { return .unavailable }
        if let outcome = store.outcome(of: game, on: today) { return .done(outcome) }
        return store.progress[game]?.day == today ? .inProgress : .notStarted
    }

    func streak(of game: DailyGame) -> DailyStreak {
        store.streak(of: game, today: today)
    }

    func scoreText(for outcome: DailyOutcome, of game: DailyGame) -> String? {
        games[game]?.scoreText(for: outcome)
    }

    func secondsUntilNewPuzzles() -> TimeInterval {
        DailyDate.secondsUntilMidnight(after: now())
    }

    /// Fetches today's puzzles and, once a launch, the player's results from the server.
    func refresh() async {
        moveToToday()
        let day = today
        let fetched = await source.today()
        guard day == today else { return }
        puzzles = Dictionary(fetched.filter { $0.date == day }.map { ($0.game, $0) }) { first, _ in first }
        if !puzzles.isEmpty { store.markLive() }
        await mergeServerResults()
    }

    /// Called every minute: past midnight, the hub turns to the new day.
    func tick() async {
        guard DailyDate.string(from: now()) != today else { return }
        puzzles = [:]
        await refresh()
    }

    func request(_ game: DailyGame?) {
        if let presented, presented.id == game, presented.day == DailyDate.string(from: now()) { return }
        presented = nil
        requestedGame = game
    }

    func openRequestedGame() async {
        guard let game = requestedGame, !isLocked else { return }
        await refresh()
        guard !Task.isCancelled, requestedGame == game, !isLocked else { return }
        requestedGame = nil
        if presented == nil { open(game) }
    }

    func open(_ game: DailyGame) {
        requestedGame = nil
        guard let puzzle = puzzles[game], let playable = games[game] else { return }
        let outcome = store.outcome(of: game, on: today)
        let progress = store.progress[game].flatMap { $0.day == today ? $0 : nil } ?? .init(day: today)
        let session = DailyGameSession(
            game: playable,
            puzzle: puzzle,
            progress: progress,
            outcome: outcome,
            onSave: { [store] in store.setProgress($0, of: game) },
            onFinish: { [weak self] session, result, outcome in self?.finished(session, result, outcome) }
        )
        presented = session
        if outcome != nil {
            Task { await loadStats(for: session) }
        }
    }

    func shareText(for session: DailyGameSession) -> String? {
        guard let outcome = session.outcome else { return nil }
        return DailyStrings.shareText(
            game: session.game.game,
            day: session.day,
            summary: session.game.shareSummary(for: outcome, puzzle: session.puzzle, progress: session.progress)
        )
    }

    private func finished(_ session: DailyGameSession, _ result: DailyResult, _ outcome: DailyOutcome) {
        store.record(outcome, of: result.game, on: result.day)
        Task {
            await outbox.enqueue(result)
            await loadStats(for: session)
        }
    }

    private func loadStats(for session: DailyGameSession) async {
        guard account.hasAccount else { return session.show(.unavailable) }
        do {
            try await account.ensureSignedIn()
            session.show(.loaded(try await backend.fetchStats(day: session.day, game: session.id)))
        } catch {
            session.show(.unavailable)
        }
    }

    private func moveToToday() {
        today = DailyDate.string(from: now())
        store.dropProgress(before: today)
        if let presented, presented.day != today, presented.outcome == nil {
            self.presented = nil
        }
    }

    /// The player's results on the server, which a new device doesn't have yet.
    private func mergeServerResults() async {
        guard !hasMergedServerResults, account.hasAccount else { return }
        do {
            try await account.ensureSignedIn()
            store.merge(try await backend.fetchMyResults())
            hasMergedServerResults = true
        } catch {}
    }
}
