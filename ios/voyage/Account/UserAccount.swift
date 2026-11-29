import Foundation
import Observation

/// The player's online account: one anonymous Supabase user, set up only when the
/// player agrees (`AccountSetupView`), shared by every online feature. Daily games
/// are the first; friends and sharing come later.
@MainActor
@Observable
final class UserAccount {
    static let displayNameKey = "account.displayName"

    /// Whether this device holds the account's credential, which syncs between the
    /// player's devices.
    private(set) var hasAccount = false
    private(set) var displayName: String?

    var isConfigured: Bool { backend.isConfigured }

    private let store: any CredentialStore
    private let backend: any AccountBackend
    private let defaults: UserDefaults
    private var signingIn: Task<Void, Error>?
    private var clearers: [@MainActor () -> Void] = []

    init(store: any CredentialStore, backend: any AccountBackend, defaults: UserDefaults = .standard) {
        self.store = store
        self.backend = backend
        self.defaults = defaults
        displayName = defaults.string(forKey: Self.displayNameKey)
        refresh()
    }

    /// Re-reads the credential, which another device may have added or deleted.
    func refresh() {
        let found = ((try? store.load()) ?? nil) != nil
        if hasAccount && !found {
            forgetLocally()
        }
        hasAccount = found
    }

    /// Runs when the account goes away, so each feature can drop what it keeps locally.
    func addLocalDataClearer(_ clear: @escaping @MainActor () -> Void) {
        clearers.append(clear)
    }

    func problem(with name: String) async throws -> DisplayNameProblem? {
        try await backend.displayNameProblem(name)
    }

    /// Makes the account. Only the setup screen calls this, once the player has agreed.
    func create(displayName name: String) async throws {
        guard !hasAccount else { return }
        let credential = DeviceCredential.generate()
        try store.save(credential)
        do {
            try await backend.signUp(credential, displayName: name)
        } catch {
            try? store.delete()
            throw error
        }
        hasAccount = true
        await loadDisplayName()
    }

    /// Signs in with the stored credential unless this device already has a session.
    /// Never makes an account.
    func ensureSignedIn() async throws {
        if let signingIn {
            return try await signingIn.value
        }
        let task = Task { try await signIn() }
        signingIn = task
        defer { signingIn = nil }
        try await task.value
    }

    func rename(to name: String) async throws {
        try await ensureSignedIn()
        setDisplayName(try await backend.setDisplayName(name))
    }

    func signOut() async {
        await backend.signOutLocally()
    }

    /// Deletes the user on the server (and so everything stored under it), then
    /// everything this device keeps for it.
    func deleteOnlineData() async throws {
        if hasAccount {
            do {
                try await ensureSignedIn()
                try await backend.deleteMyData()
            } catch BackendError.notSignedIn where !hasAccount {
                // The server no longer knew the credential: already deleted elsewhere.
            }
        }
        await backend.signOutLocally()
        forgetLocally()
    }

    private func signIn() async throws {
        guard let credential = try store.load() else {
            refresh()
            throw BackendError.notSignedIn
        }
        if await !backend.hasSession() {
            do {
                try await backend.signIn(credential)
            } catch BackendError.refused {
                forgetLocally()
                throw BackendError.notSignedIn
            }
        }
        if displayName == nil {
            await loadDisplayName()
        }
    }

    private func loadDisplayName() async {
        if let name = try? await backend.fetchDisplayName() {
            setDisplayName(name)
        }
    }

    private func setDisplayName(_ name: String?) {
        displayName = name
        defaults.set(name, forKey: Self.displayNameKey)
    }

    private func forgetLocally() {
        try? store.delete()
        hasAccount = false
        setDisplayName(nil)
        clearers.forEach { $0() }
    }
}
