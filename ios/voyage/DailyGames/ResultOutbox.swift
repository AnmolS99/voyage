import Foundation

/// Finished daily games waiting to reach the server. Kept on disk and retried, so a
/// result made offline still counts, and never in the way of the result screen.
@MainActor
final class ResultOutbox {
    private(set) var pending: [DailyResult]

    private let account: UserAccount
    private let backend: any DailyBackend
    private let fileURL: URL
    private let now: () -> Date
    private var isFlushing = false

    init(
        account: UserAccount,
        backend: any DailyBackend,
        fileURL: URL = URL.applicationSupportDirectory.appending(path: "daily_outbox.json"),
        now: @escaping () -> Date = Date.init
    ) {
        self.account = account
        self.backend = backend
        self.fileURL = fileURL
        self.now = now
        pending = (try? Data(contentsOf: fileURL)).flatMap { try? JSONDecoder().decode([DailyResult].self, from: $0) } ?? []
    }

    func enqueue(_ result: DailyResult) async {
        guard !pending.contains(where: { $0.day == result.day && $0.game == result.game }) else { return }
        pending.append(result)
        save()
        await flush()
    }

    /// Sends what it can: a result the server takes or refuses leaves the queue, and
    /// one that couldn't be sent waits for the next flush.
    func flush() async {
        guard account.hasAccount, !isFlushing else { return }
        isFlushing = true
        defer {
            isFlushing = false
            save()
        }

        pending.removeAll { !DailyDate.isWithinServerWindow($0.day, now: now()) }
        guard !pending.isEmpty else { return }
        do {
            try await account.ensureSignedIn()
        } catch {
            return
        }

        while let next = pending.first {
            do {
                try await backend.submitResult(next)
            } catch BackendError.refused {
            } catch {
                return
            }
            pending.removeFirst()
        }
    }

    func clear() {
        pending = []
        try? FileManager.default.removeItem(at: fileURL)
    }

    private func save() {
        guard !pending.isEmpty else {
            try? FileManager.default.removeItem(at: fileURL)
            return
        }
        try? FileManager.default.createDirectory(at: fileURL.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? JSONEncoder().encode(pending).write(to: fileURL, options: .atomic)
    }
}
