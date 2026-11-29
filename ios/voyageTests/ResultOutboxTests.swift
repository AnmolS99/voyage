import XCTest
@testable import voyage

@MainActor
final class ResultOutboxTests: XCTestCase {
    // 2026-11-28 12:00 UTC
    private let noon = Date(timeIntervalSince1970: 1_795_867_200)
    private var backend: FakeBackend!
    private var store: InMemoryCredentialStore!
    private var account: UserAccount!
    private var fileURL: URL!

    override func setUp() async throws {
        backend = FakeBackend()
        store = InMemoryCredentialStore()
        account = UserAccount(store: store, backend: backend, defaults: UserDefaults(suiteName: UUID().uuidString)!)
        fileURL = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString)/outbox.json")
    }

    private func makeOutbox() -> ResultOutbox {
        ResultOutbox(account: account, backend: backend, fileURL: fileURL, now: { [noon] in noon })
    }

    private func result(_ day: String = "2026-11-28", _ game: DailyGame = .trivia) -> DailyResult {
        DailyResult(day: day, game: game, guesses: ["FR"])
    }

    func testSendsNothingWithoutAnAccount() async {
        let outbox = makeOutbox()
        await outbox.enqueue(result())

        XCTAssertTrue(backend.submitted.isEmpty)
        XCTAssertEqual(outbox.pending, [result()], "kept in case the player sets up an account today")
    }

    func testSendsAndForgetsAResultTheServerTakes() async throws {
        try await account.create(displayName: "Anna")
        let outbox = makeOutbox()

        await outbox.enqueue(result())

        XCTAssertEqual(backend.submitted, [result()])
        XCTAssertTrue(outbox.pending.isEmpty)
        XCTAssertFalse(FileManager.default.fileExists(atPath: fileURL.path))
    }

    func testDropsAResultTheServerRefuses() async throws {
        try await account.create(displayName: "Anna")
        backend.submitErrors = [.refused("hot_or_cold is not playable yet")]
        let outbox = makeOutbox()

        await outbox.enqueue(result())

        XCTAssertTrue(outbox.pending.isEmpty)
    }

    func testKeepsAResultThatCouldNotBeSentAcrossLaunches() async throws {
        try await account.create(displayName: "Anna")
        backend.submitErrors = [.unavailable]
        await makeOutbox().enqueue(result())

        let relaunched = makeOutbox()
        XCTAssertEqual(relaunched.pending, [result()])

        await relaunched.flush()
        XCTAssertEqual(backend.submitted, [result()])
        XCTAssertTrue(relaunched.pending.isEmpty)
    }

    func testStopsAtTheFirstResultThatCouldNotBeSent() async throws {
        try await account.create(displayName: "Anna")
        let outbox = makeOutbox()
        backend.submitErrors = [.unavailable]

        await outbox.enqueue(result("2026-11-28", .trivia))
        backend.submitErrors = [.unavailable]
        await outbox.enqueue(result("2026-11-28", .hotOrCold))

        XCTAssertEqual(outbox.pending.count, 2)
        XCTAssertTrue(backend.submitted.isEmpty)
    }

    func testDropsResultsTheServerWouldNoLongerTake() async throws {
        try await account.create(displayName: "Anna")
        backend.submitErrors = [.unavailable]
        let outbox = makeOutbox()
        await outbox.enqueue(result("2026-11-26"))

        await outbox.flush()

        XCTAssertTrue(outbox.pending.isEmpty)
        XCTAssertTrue(backend.submitted.isEmpty)
    }

    func testQueuesOneResultPerDayAndGame() async {
        let outbox = makeOutbox()
        await outbox.enqueue(result())
        await outbox.enqueue(result())

        XCTAssertEqual(outbox.pending.count, 1)
    }

    func testDeletingTheAccountEmptiesIt() async throws {
        try await account.create(displayName: "Anna")
        backend.submitErrors = [.unavailable]
        let outbox = makeOutbox()
        account.addLocalDataClearer { outbox.clear() }
        await outbox.enqueue(result())

        try await account.deleteOnlineData()

        XCTAssertTrue(outbox.pending.isEmpty)
        XCTAssertTrue(makeOutbox().pending.isEmpty)
    }
}

@MainActor
final class DailyPuzzlesTests: XCTestCase {
    private let noon = Date(timeIntervalSince1970: 1_795_867_200)

    func testServesTheCachedPuzzlesWhenOffline() async throws {
        let backend = FakeBackend()
        let day = DailyDate.string(from: noon)
        let puzzle = DailyPuzzle(date: day, game: .hotOrCold, payload: ["answer": "PE"])
        backend.puzzles[day] = [puzzle]
        let cacheURL = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString).json")
        let puzzles = DailyPuzzles(backend: backend, cacheURL: cacheURL, now: { [noon] in noon })

        let online = await puzzles.today()
        backend.nextError = .unavailable
        let offline = await puzzles.today()

        XCTAssertEqual(online, [puzzle])
        XCTAssertEqual(offline, [puzzle])
    }

    func testIgnoresAnotherDaysCache() async {
        let backend = FakeBackend()
        let cacheURL = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString).json")
        let yesterday = noon.addingTimeInterval(-86_400)
        let day = DailyDate.string(from: yesterday)
        backend.puzzles[day] = [DailyPuzzle(date: day, game: .trivia, payload: [:])]
        _ = await DailyPuzzles(backend: backend, cacheURL: cacheURL, now: { yesterday }).today()

        backend.nextError = .unavailable
        let today = await DailyPuzzles(backend: backend, cacheURL: cacheURL, now: { [noon] in noon }).today()

        XCTAssertTrue(today.isEmpty)
    }
}
