import Foundation

/// What the Daily tab and the result screen say. Pinned to
/// `shared/fixtures/daily/strings.json`, which Android's strings match too.
enum DailyStrings {
    static let title = "Daily"
    static let notStarted = "Play today's puzzle"
    static let inProgress = "In progress"
    static let unavailable = "No puzzle today"
    static let locked = "Set up an account to play the daily games."
    static let toast = "Today's puzzles are ready"
    static let share = "Share"
    static let done = "Done"

    static func name(of game: DailyGame) -> String {
        switch game {
        case .shortestRoute: "Shortest Route"
        case .trivia: "Trivia"
        case .hotOrCold: "Hot or Cold"
        }
    }

    static func countdown(secondsLeft: TimeInterval) -> String {
        let minutes = Int((secondsLeft / 60).rounded(.up))
        return minutes >= 60
            ? "New puzzles in \(minutes / 60)h \(minutes % 60)m"
            : "New puzzles in \(minutes)m"
    }

    static func streak(_ streak: DailyStreak) -> String {
        "Streak \(streak.current) · Best \(streak.best)"
    }

    static func percentile(_ percent: Int) -> String {
        "You did better than \(percent)% of players today."
    }

    static func players(_ players: String, solvedPercent: Int) -> String {
        "\(players) played · \(solvedPercent)% solved"
    }

    static func shareText(game: DailyGame, day: String, summary: String) -> String {
        "\(name(of: game)) · \(day)\n\(summary)\nvoyage"
    }
}
