import Auth
import Foundation
import PostgREST

/// What a call to the server came to, as far as the app needs to know.
enum BackendError: Error, Equatable {
    case notConfigured
    case notSignedIn
    /// The server said no. Sending the same thing again won't help.
    case refused(String)
    /// The network or the server is having trouble. Try again later.
    case unavailable
}

/// Why the server won't take a display name (`display_name_problem`).
enum DisplayNameProblem: String, Codable, Sendable {
    case tooShort = "too_short"
    case tooLong = "too_long"
    case invalidCharacters = "invalid_characters"
    case notAllowed = "not_allowed"
}

protocol AccountBackend: Sendable {
    var isConfigured: Bool { get }
    func hasSession() async -> Bool
    func signUp(_ credential: DeviceCredential, displayName: String) async throws
    func signIn(_ credential: DeviceCredential) async throws
    func signOutLocally() async
    func deleteMyData() async throws
    func displayNameProblem(_ name: String) async throws -> DisplayNameProblem?
    func fetchDisplayName() async throws -> String
    func setDisplayName(_ name: String) async throws -> String
}

protocol DailyBackend: Sendable {
    func fetchPuzzles(day: String) async throws -> [DailyPuzzle]
    func submitResult(_ result: DailyResult) async throws
    func fetchStats(day: String, game: DailyGame) async throws -> DailyWorldStats
    func fetchMyResults() async throws -> [DailyRecordedResult]
}

/// The app's one Supabase client. Each online feature talks to it through its own
/// protocol, so tests swap in a fake per feature.
final class SupabaseBackend: AccountBackend, DailyBackend {
    let isConfigured = true

    private let auth: AuthClient
    private let database: PostgrestClient

    init(
        url: URL,
        publishableKey: String,
        sessionStorage: any AuthLocalStorage = KeychainLocalStorage(service: "com.anmol.voyage.supabase-session"),
        fetch: @escaping @Sendable (URLRequest) async throws -> (Data, URLResponse) = { try await URLSession.shared.data(for: $0) }
    ) {
        let headers = ["apikey": publishableKey]
        let auth = AuthClient(configuration: .init(
            url: url.appendingPathComponent("auth/v1"),
            headers: headers,
            localStorage: sessionStorage,
            fetch: fetch
        ))
        self.auth = auth
        database = PostgrestClient(configuration: .init(
            url: url.appendingPathComponent("rest/v1"),
            headers: headers,
            fetch: { request in
                var request = request
                let token = (try? await auth.session.accessToken) ?? publishableKey
                request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
                return try await fetch(request)
            }
        ))
    }

    /// The project in `Secrets.xcconfig`, or nil when it isn't filled in.
    static func fromBundle(_ bundle: Bundle = .main) -> SupabaseBackend? {
        guard
            let url = (bundle.object(forInfoDictionaryKey: "SUPABASE_URL") as? String).flatMap(URL.init(string:)),
            url.host != nil,
            let key = bundle.object(forInfoDictionaryKey: "SUPABASE_PUBLISHABLE_KEY") as? String, !key.isEmpty
        else { return nil }
        return SupabaseBackend(url: url, publishableKey: key)
    }

    func hasSession() async -> Bool {
        auth.currentSession != nil
    }

    func signUp(_ credential: DeviceCredential, displayName: String) async throws {
        try await mapErrors {
            try await auth.signUp(
                email: credential.email,
                password: credential.password,
                data: ["display_name": .string(displayName)]
            )
        }
    }

    func signIn(_ credential: DeviceCredential) async throws {
        try await mapErrors { try await auth.signIn(email: credential.email, password: credential.password) }
    }

    /// Always the local scope: the global default would sign out the player's other devices.
    func signOutLocally() async {
        try? await auth.signOut(scope: .local)
    }

    func deleteMyData() async throws {
        try await mapErrors { try await database.rpc("delete_my_data").execute() }
    }

    func displayNameProblem(_ name: String) async throws -> DisplayNameProblem? {
        let problem: String? = try await mapErrors {
            try await database.rpc("display_name_problem", params: ["name": name]).execute().value
        }
        return problem.flatMap(DisplayNameProblem.init(rawValue:))
    }

    func fetchDisplayName() async throws -> String {
        struct Profile: Decodable { let display_name: String }
        let profile: Profile = try await mapErrors {
            try await database.from("profiles").select("display_name").single().execute().value
        }
        return profile.display_name
    }

    func setDisplayName(_ name: String) async throws -> String {
        try await mapErrors { try await database.rpc("set_display_name", params: ["name": name]).execute().value }
    }

    func fetchPuzzles(day: String) async throws -> [DailyPuzzle] {
        try await mapErrors {
            try await database.from("daily_puzzles").select("date,game,payload").eq("date", value: day).execute().value
        }
    }

    func submitResult(_ result: DailyResult) async throws {
        try await mapErrors { try await database.rpc("submit_result", params: result).execute() }
    }

    func fetchStats(day: String, game: DailyGame) async throws -> DailyWorldStats {
        struct Stats: Decodable { let players: Int, solved: Int, histogram: [Int] }
        struct Buckets: Decodable { let bucket_floors: [Int] }
        return try await mapErrors {
            async let stats: Stats = database
                .rpc("get_daily_stats", params: ["day": day, "game": game.rawValue]).single().execute().value
            async let buckets: Buckets = database
                .from("daily_games").select("bucket_floors").eq("game", value: game.rawValue).single().execute().value
            let (row, floors) = try await (stats, buckets)
            return DailyWorldStats(players: row.players, solved: row.solved, histogram: row.histogram, bucketFloors: floors.bucket_floors)
        }
    }

    func fetchMyResults() async throws -> [DailyRecordedResult] {
        try await mapErrors {
            try await database.from("daily_results").select("date,game,score,solved")
                .in("game", values: DailyGame.allCases.map(\.rawValue)).execute().value
        }
    }

    @discardableResult
    private func mapErrors<T>(_ call: () async throws -> T) async throws -> T {
        do {
            return try await call()
        } catch let error as PostgrestError {
            switch error.code {
            case "22023", "P0002": throw BackendError.refused(error.message)
            case "42501", "PGRST301", "PGRST302", "PGRST303": throw BackendError.notSignedIn
            default: throw BackendError.unavailable
            }
        } catch let error as AuthError {
            switch error {
            case .sessionMissing:
                throw BackendError.notSignedIn
            case .api(let message, _, _, let response) where (400..<500).contains(response.statusCode):
                throw BackendError.refused(message)
            default:
                throw BackendError.unavailable
            }
        } catch let error as HTTPError where [401, 403].contains(error.response.statusCode) {
            throw BackendError.notSignedIn
        } catch {
            throw BackendError.unavailable
        }
    }
}

/// Stands in when `Secrets.xcconfig` has no project, so the app still runs.
struct UnconfiguredBackend: AccountBackend, DailyBackend {
    let isConfigured = false
    func hasSession() async -> Bool { false }
    func signUp(_ credential: DeviceCredential, displayName: String) async throws { throw BackendError.notConfigured }
    func signIn(_ credential: DeviceCredential) async throws { throw BackendError.notConfigured }
    func signOutLocally() async {}
    func deleteMyData() async throws { throw BackendError.notConfigured }
    func displayNameProblem(_ name: String) async throws -> DisplayNameProblem? { throw BackendError.notConfigured }
    func fetchDisplayName() async throws -> String { throw BackendError.notConfigured }
    func setDisplayName(_ name: String) async throws -> String { throw BackendError.notConfigured }
    func fetchPuzzles(day: String) async throws -> [DailyPuzzle] { throw BackendError.notConfigured }
    func submitResult(_ result: DailyResult) async throws { throw BackendError.notConfigured }
    func fetchStats(day: String, game: DailyGame) async throws -> DailyWorldStats { throw BackendError.notConfigured }
    func fetchMyResults() async throws -> [DailyRecordedResult] { throw BackendError.notConfigured }
}
