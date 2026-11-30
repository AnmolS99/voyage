import Foundation
import Network

/// The app's online pieces, made once: the account, what the daily games need
/// from the server, and the Daily tab.
@MainActor
final class OnlineServices {
    static let shared = OnlineServices()

    let account: UserAccount
    let puzzles: DailyPuzzles
    let outbox: ResultOutbox
    let daily: DailyHub

    private let monitor = NWPathMonitor()

    init(backend: (any AccountBackend & DailyBackend)? = nil, store: any CredentialStore = KeychainCredentialStore()) {
        let backend = backend ?? SupabaseBackend.fromBundle() ?? UnconfiguredBackend()
        account = UserAccount(store: store, backend: backend)
        puzzles = DailyPuzzles(backend: backend)
        outbox = ResultOutbox(account: account, backend: backend)
        let dailyStore = DailyGamesStore()
        daily = DailyHub(account: account, puzzles: puzzles, outbox: outbox, backend: backend, store: dailyStore)
        account.addLocalDataClearer { [outbox] in
            outbox.clear()
            dailyStore.clear()
        }

        monitor.pathUpdateHandler = { [weak self] path in
            guard path.status == .satisfied else { return }
            Task { @MainActor in await self?.outbox.flush() }
        }
        monitor.start(queue: DispatchQueue(label: "com.anmol.voyage.network"))
    }

    func appBecameActive() {
        account.refresh()
        Task {
            await outbox.flush()
            await daily.refresh()
        }
    }
}
