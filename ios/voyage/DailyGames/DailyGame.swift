import Foundation
import PostgREST

/// The server's `daily_game` values (docs/DAILY_GAMES.md).
enum DailyGame: String, Codable, CaseIterable, Sendable {
    case shortestRoute = "shortest_route"
    case trivia
    case hotOrCold = "hot_or_cold"
}

/// One day's puzzle for one game. Each game parses its own payload.
struct DailyPuzzle: Codable, Equatable, Sendable {
    let date: String
    let game: DailyGame
    let payload: [String: AnyJSON]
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
