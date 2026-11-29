import Foundation
import Network

/// The app's online pieces, made once: the account and what the daily games need
/// from the server.
@MainActor
final class OnlineServices {
    static let shared = OnlineServices()

    let account: UserAccount
    let puzzles: DailyPuzzles
    let outbox: ResultOutbox

    private let monitor = NWPathMonitor()

    init(backend: (any AccountBackend & DailyBackend)? = nil, store: any CredentialStore = KeychainCredentialStore()) {
        let backend = backend ?? SupabaseBackend.fromBundle() ?? UnconfiguredBackend()
        account = UserAccount(store: store, backend: backend)
        puzzles = DailyPuzzles(backend: backend)
        outbox = ResultOutbox(account: account, backend: backend)
        account.addLocalDataClearer { [outbox] in outbox.clear() }

        monitor.pathUpdateHandler = { [weak self] path in
            guard path.status == .satisfied else { return }
            Task { @MainActor in await self?.outbox.flush() }
        }
        monitor.start(queue: DispatchQueue(label: "com.anmol.voyage.network"))
    }

    func appBecameActive() {
        account.refresh()
        Task { await outbox.flush() }
    }
}
