import Foundation
@testable import voyage

final class InMemoryCredentialStore: CredentialStore, @unchecked Sendable {
    var credential: DeviceCredential?
    var failsToSave = false

    func load() throws -> DeviceCredential? { credential }

    func save(_ credential: DeviceCredential) throws {
        if failsToSave { throw KeychainError(status: errSecIO) }
        self.credential = credential
    }

    func delete() throws { credential = nil }
}

/// A server in memory: records what the app asked for, and fails on request.
final class FakeBackend: AccountBackend, DailyBackend, @unchecked Sendable {
    var isConfigured = true
    var session = false
    var users: [String: String] = [:]
    var signUps: [(email: String, name: String)] = []
    var signIns = 0
    var localSignOuts = 0
    var deletedUsers = 0
    var nextError: BackendError?
    var problems: [String: DisplayNameProblem] = [:]
    var submitted: [DailyResult] = []
    var submitErrors: [BackendError] = []
    var puzzles: [String: [DailyPuzzle]] = [:]
    var signInDelay: Duration?

    private func failIfAsked() throws {
        if let error = nextError {
            nextError = nil
            throw error
        }
    }

    func hasSession() async -> Bool { session }

    func signUp(_ credential: DeviceCredential, displayName: String) async throws {
        try failIfAsked()
        signUps.append((credential.email, displayName))
        users[credential.email] = displayName
        session = true
    }

    func signIn(_ credential: DeviceCredential) async throws {
        if let signInDelay { try await Task.sleep(for: signInDelay) }
        try failIfAsked()
        signIns += 1
        guard users[credential.email] != nil else { throw BackendError.refused("Invalid login credentials") }
        session = true
    }

    func signOutLocally() async {
        localSignOuts += 1
        session = false
    }

    func deleteMyData() async throws {
        try failIfAsked()
        deletedUsers += 1
        users = [:]
    }

    func displayNameProblem(_ name: String) async throws -> DisplayNameProblem? {
        try failIfAsked()
        return problems[name]
    }

    func fetchDisplayName() async throws -> String {
        try failIfAsked()
        return users.values.first ?? ""
    }

    func setDisplayName(_ name: String) async throws -> String {
        try failIfAsked()
        let cleaned = name.trimmingCharacters(in: .whitespaces)
        for key in users.keys { users[key] = cleaned }
        return cleaned
    }

    func fetchPuzzles(day: String) async throws -> [DailyPuzzle] {
        try failIfAsked()
        return puzzles[day] ?? []
    }

    func submitResult(_ result: DailyResult) async throws {
        if !submitErrors.isEmpty { throw submitErrors.removeFirst() }
        submitted.append(result)
    }
}
