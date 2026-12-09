import Foundation
import PostgREST

/// The server's `daily_game` values (docs/DAILY_GAMES.md), in the order the
/// Daily tab lists them.
enum DailyGame: String, Codable, CaseIterable, Sendable {
    case trivia
    case shortestRoute = "shortest_route"
    case hotOrCold = "hot_or_cold"
}

/// One day's puzzle for one game. Each game parses its own payload.
struct DailyPuzzle: Codable, Equatable, Sendable {
    let date: String
    let game: DailyGame
    let payload: [String: AnyJSON]
}

/// How a finished game went, as `submit_result` scores it: lower is better.
struct DailyOutcome: Codable, Equatable, Sendable {
    let score: Int
    let solved: Bool
}

/// One of the player's results as the server keeps it (`daily_results`).
struct DailyRecordedResult: Decodable, Equatable, Sendable {
    let date: String
    let game: DailyGame
    let score: Int
    let solved: Bool

    var outcome: DailyOutcome { DailyOutcome(score: score, solved: solved) }
}

/// A finished game, as `submit_result` takes it.
struct DailyResult: Codable, Equatable, Sendable {
    let day: String
    let game: DailyGame
    let guesses: [String]
    var hintsUsed = 0
    var graphVersion: String?

    enum CodingKeys: String, CodingKey {
        case day, game, guesses
        case hintsUsed = "hints_used"
        case graphVersion = "graph_version"
    }
}
