import XCTest
@testable import voyage

/// The Daily tab's logic, as Android's `DailyHubTest` pins it too.
@MainActor
final class DailyHubTests: XCTestCase {
    // 2026-11-28 12:00 UTC
    private var now = Date(timeIntervalSince1970: 1_795_867_200)
    private var backend: FakeBackend!
    private var account: UserAccount!
    private var store: DailyGamesStore!
    private var defaults: UserDefaults!
    private var directory: URL!

    private var today: String { DailyDate.string(from: now) }

    override func setUp() async throws {
        backend = FakeBackend()
        defaults = UserDefaults(suiteName: UUID().uuidString)!
        account = UserAccount(store: InMemoryCredentialStore(), backend: backend, defaults: defaults)
        store = DailyGamesStore(defaults: defaults, cloud: nil)
        directory = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
    }

    private func makeHub(games: [DailyGame] = DailyGame.allCases) -> DailyHub {
        let clock = { [unowned self] in self.now }
        return DailyHub(
            account: account,
            puzzles: DailyPuzzles(backend: backend, cacheURL: directory.appending(path: "puzzles.json"), now: clock),
            outbox: ResultOutbox(account: account, backend: backend, fileURL: directory.appending(path: "outbox.json"), now: clock),
            backend: backend,
            store: store,
            games: games.map(FakeDailyGame.init),
            now: clock
        )
    }

    private func publishPuzzles(_ games: [DailyGame] = DailyGame.allCases, on day: String? = nil) {
        let day = day ?? today
        backend.puzzles[day] = games.map { DailyPuzzle(date: day, game: $0, payload: [:]) }
    }

    private func waitUntil(_ condition: () -> Bool) async {
        for _ in 0..<200 where !condition() {
            try? await Task.sleep(for: .milliseconds(10))
        }
    }

    func testStaysOnTheOldDailyUntilTheFirstPuzzle() async {
        let hub = makeHub()
        await hub.refresh()
        XCTAssertFalse(hub.isLive)

        publishPuzzles()
        await hub.refresh()
        XCTAssertTrue(hub.isLive)

        backend.puzzles = [:]
        await hub.refresh()
        XCTAssertTrue(hub.isLive, "the cutover never goes back")
    }

    func testSharedGamesWaitForSetupAndResumeToday() async throws {
        publishPuzzles()
        let hub = makeHub()
        hub.request(.trivia)
        await hub.openRequestedGame()
        XCTAssertNil(hub.presented)
        try await account.create(displayName: "Anna")
        store.setProgress(.init(day: today, guesses: ["FR"]), of: .trivia)
        await hub.openRequestedGame()
        XCTAssertEqual(hub.presented?.progress.guesses, ["FR"])
        for game in DailyGame.allCases {
            hub.request(game)
            await hub.openRequestedGame()
            XCTAssertEqual(hub.presented?.id, game)
            XCTAssertNil(hub.requestedGame)
        }
        store.record(DailyOutcome(score: 2, solved: true), of: .trivia, on: today)
        hub.request(.trivia)
        await hub.openRequestedGame()
        XCTAssertEqual(hub.presented?.outcome, DailyOutcome(score: 2, solved: true))
        hub.request(nil)
        XCTAssertNil(hub.presented)
        now.addTimeInterval(86400)
        publishPuzzles([.trivia])
        hub.request(.hotOrCold)
        await hub.openRequestedGame()
        XCTAssertNil(hub.presented)
        hub.request(.trivia)
        await hub.openRequestedGame()
        XCTAssertEqual(hub.presented?.day, today)
        XCTAssertEqual(hub.presented?.progress.guesses, [])
    }

    func testCardStates() async throws {
        publishPuzzles([.trivia, .hotOrCold, .shortestRoute])
        let hub = makeHub(games: [.trivia, .hotOrCold])
        store.record(DailyOutcome(score: 2, solved: true), of: .trivia, on: today)
        store.setProgress(.init(day: today, guesses: ["FR"]), of: .hotOrCold)
        await hub.refresh()

        XCTAssertEqual(hub.cardState(of: .trivia), .done(DailyOutcome(score: 2, solved: true)))
        XCTAssertEqual(hub.cardState(of: .hotOrCold), .inProgress)
        XCTAssertEqual(hub.cardState(of: .shortestRoute), .unavailable, "no game to play it with yet")

        store.clear()
        XCTAssertEqual(hub.cardState(of: .trivia), .notStarted)
        XCTAssertEqual(hub.cardState(of: .hotOrCold), .notStarted)
    }

    func testTheHubListsTriviaFirst() {
        XCTAssertEqual(DailyGame.allCases, [.trivia, .shortestRoute, .hotOrCold])
    }

    func testCardMarks() {
        XCTAssertEqual(DailyCardState.unavailable.mark, .unmarked)
        XCTAssertEqual(DailyCardState.notStarted.mark, .unmarked)
        XCTAssertEqual(DailyCardState.inProgress.mark, .inProgress)
        XCTAssertEqual(DailyCardState.done(DailyOutcome(score: 3, solved: true)).mark, .solved)
        XCTAssertEqual(DailyCardState.done(DailyOutcome(score: 8, solved: false)).mark, .failed)
    }

    func testAGameWithoutTodaysPuzzleIsUnavailable() async {
        publishPuzzles([.trivia])
        let hub = makeHub()
        await hub.refresh()

        XCTAssertEqual(hub.cardState(of: .trivia), .notStarted)
        XCTAssertEqual(hub.cardState(of: .hotOrCold), .unavailable)
    }

    func testBadgesOnlyWhenTodaysPuzzlesCameAndOneIsUnplayed() async throws {
        let hub = makeHub()
        try await account.create(displayName: "Anna")
        await hub.refresh()
        XCTAssertFalse(hub.hasUnplayedGame, "no puzzles fetched, whatever the date")

        publishPuzzles([.trivia])
        await hub.refresh()
        XCTAssertTrue(hub.hasUnplayedGame)

        store.record(DailyOutcome(score: 1, solved: true), of: .trivia, on: today)
        XCTAssertFalse(hub.hasUnplayedGame)
    }

    func testOpeningTheTabClearsTheBadgeUntilTheNextDay() async throws {
        try await account.create(displayName: "Anna")
        publishPuzzles()
        let hub = makeHub()
        await hub.refresh()
        XCTAssertTrue(hub.showsBadge)

        hub.markVisited()
        XCTAssertFalse(hub.showsBadge, "games are left, but the tab was opened")
        XCTAssertEqual(DailyGamesStore(defaults: defaults, cloud: nil).visitedDay, today, "remembered across launches")

        now = now.addingTimeInterval(24 * 60 * 60)
        publishPuzzles()
        await hub.tick()
        XCTAssertTrue(hub.showsBadge, "new puzzles badge again")
    }

    func testIsLockedWithoutAnAccount() async throws {
        publishPuzzles()
        let hub = makeHub()
        await hub.refresh()
        XCTAssertTrue(hub.isLocked)
        XCTAssertFalse(hub.hasUnplayedGame, "a locked game doesn't nag")

        try await account.create(displayName: "Anna")
        XCTAssertFalse(hub.isLocked)
    }

    func testMidnightClosesYesterdaysGameWithoutAResult() async throws {
        let yesterday = today
        publishPuzzles()
        let hub = makeHub()
        await hub.refresh()
        hub.open(.trivia)
        hub.presented?.save(guesses: ["FR"])
        XCTAssertEqual(hub.cardState(of: .trivia), .inProgress)

        now = now.addingTimeInterval(24 * 60 * 60)
        publishPuzzles()
        await hub.tick()

        XCTAssertNotEqual(hub.today, yesterday)
        XCTAssertNil(hub.presented, "the open game closes")
        XCTAssertNil(store.progress[.trivia])
        XCTAssertNil(store.outcome(of: .trivia, on: yesterday), "closed without a result")
        XCTAssertEqual(hub.cardState(of: .trivia), .notStarted)
        XCTAssertEqual(hub.puzzles[.trivia]?.date, today)
    }

    func testTickBeforeMidnightChangesNothing() async {
        publishPuzzles()
        let hub = makeHub()
        await hub.refresh()
        hub.open(.trivia)
        let day = hub.today

        now = now.addingTimeInterval(60)
        await hub.tick()

        XCTAssertNotNil(hub.presented)
        XCTAssertEqual(hub.today, day)
    }

    func testFinishingRecordsSendsAndShowsTheWorld() async throws {
        try await account.create(displayName: "Anna")
        publishPuzzles()
        let world = DailyWorldStats(players: 10, solved: 7, histogram: [2, 3, 2, 0, 0, 3], bucketFloors: [1, 2, 3, 4, 5])
        backend.stats["trivia|\(today)"] = world
        let hub = makeHub()
        await hub.refresh()

        hub.open(.trivia)
        let session = try XCTUnwrap(hub.presented)
        session.finish(guesses: ["DE", "FR"], outcome: DailyOutcome(score: 2, solved: true))

        XCTAssertEqual(store.outcome(of: .trivia, on: today), DailyOutcome(score: 2, solved: true))
        XCTAssertEqual(hub.streak(of: .trivia), DailyStreak(current: 1, best: 1))
        await waitUntil { session.stats != .loading }
        XCTAssertEqual(backend.submitted, [DailyResult(day: today, game: .trivia, guesses: ["DE", "FR"])])
        XCTAssertEqual(session.stats, .loaded(world))
        XCTAssertEqual(hub.shareText(for: session), "Trivia · \(today)\nSolved in 2 DE FR\nhttps://myvoyage.app/daily?game=trivia")

        hub.presented = nil
        hub.open(.trivia)
        XCTAssertEqual(hub.presented.flatMap(hub.shareText), "Trivia · \(today)\nSolved in 2 DE FR\nhttps://myvoyage.app/daily?game=trivia", "the day's moves stay for sharing")
    }

    func testTheResultStandsAloneWhenTheWorldIsOutOfReach() async throws {
        try await account.create(displayName: "Anna")
        publishPuzzles()
        let hub = makeHub()
        await hub.refresh()

        hub.open(.trivia)
        let session = try XCTUnwrap(hub.presented)
        session.finish(guesses: ["FR"], outcome: DailyOutcome(score: 1, solved: true))
        await waitUntil { session.stats != .loading }

        XCTAssertEqual(session.stats, .unavailable)
    }

    func testReopeningAFinishedGameShowsItsResult() async throws {
        publishPuzzles()
        store.record(DailyOutcome(score: 3, solved: false), of: .trivia, on: today)
        let hub = makeHub()
        await hub.refresh()

        hub.open(.trivia)
        let session = try XCTUnwrap(hub.presented)
        XCTAssertEqual(session.outcome, DailyOutcome(score: 3, solved: false))
        await waitUntil { session.stats != .loading }
        XCTAssertEqual(session.stats, .unavailable, "no account, no world stats")
        XCTAssertEqual(backend.statsRequests, 0)
    }

    func testResumesTodaysGameInProgress() async throws {
        publishPuzzles()
        store.setProgress(.init(day: today, guesses: ["FR", "DE"], hintsUsed: 1), of: .trivia)
        let hub = makeHub()
        await hub.refresh()

        hub.open(.trivia)
        XCTAssertEqual(hub.presented?.progress.guesses, ["FR", "DE"])
        XCTAssertEqual(hub.presented?.progress.hintsUsed, 1)
    }

    func testMergesTheServersResultsOnceALaunch() async throws {
        try await account.create(displayName: "Anna")
        backend.recorded = [
            DailyRecordedResult(date: "2026-11-26", game: .trivia, score: 1, solved: true),
            DailyRecordedResult(date: "2026-11-27", game: .trivia, score: 5, solved: false),
        ]
        store.record(DailyOutcome(score: 2, solved: true), of: .trivia, on: "2026-11-27")
        let hub = makeHub()
        await hub.refresh()
        await hub.refresh()

        XCTAssertEqual(backend.resultFetches, 1)
        XCTAssertEqual(store.outcome(of: .trivia, on: "2026-11-26"), DailyOutcome(score: 1, solved: true))
        XCTAssertEqual(store.outcome(of: .trivia, on: "2026-11-27"), DailyOutcome(score: 2, solved: true), "this device's own result stands")
    }

    func testStoreKeepsResultsAcrossLaunchesButNotOtherDevicesProgress() {
        store.record(DailyOutcome(score: 4, solved: true), of: .hotOrCold, on: "2026-11-28")
        store.setProgress(.init(day: "2026-11-28", guesses: ["NO"]), of: .trivia)
        store.markLive()

        let reloaded = DailyGamesStore(defaults: defaults, cloud: nil)
        XCTAssertEqual(reloaded.outcome(of: .hotOrCold, on: "2026-11-28"), DailyOutcome(score: 4, solved: true))
        XCTAssertEqual(reloaded.progress[.trivia]?.guesses, ["NO"])
        XCTAssertTrue(reloaded.isLive)
    }

    func testOnlySolvedGamesCountTowardTheStreak() {
        store.record(DailyOutcome(score: 1, solved: true), of: .trivia, on: "2026-11-27")
        store.record(DailyOutcome(score: 5, solved: false), of: .trivia, on: "2026-11-28")
        store.record(DailyOutcome(score: 2, solved: true), of: .hotOrCold, on: "2026-11-28")

        XCTAssertEqual(store.streak(of: .trivia, today: "2026-11-28"), DailyStreak(current: 0, best: 1))
        XCTAssertEqual(store.streak(of: .hotOrCold, today: "2026-11-28"), DailyStreak(current: 1, best: 1))
    }

    func testTheToastShowsOnceADay() {
        XCTAssertTrue(store.claimToast(for: "2026-11-28"))
        XCTAssertFalse(store.claimToast(for: "2026-11-28"))
        XCTAssertTrue(store.claimToast(for: "2026-11-29"))
    }
}
