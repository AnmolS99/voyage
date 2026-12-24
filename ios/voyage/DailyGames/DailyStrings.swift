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
    /// Opens the app where it's installed, and otherwise the site's daily games (web/README.md).
    static let shareLink = "https://myvoyage.app/daily"
    static func shareLink(for game: DailyGame) -> String {
        "\(shareLink)/\(game.rawValue.replacingOccurrences(of: "_", with: "-"))"
    }
    static let readMore = "Read more"
    static let outOfGuesses = "Out of guesses"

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

    /// The current streak, in days.
    static func streak(_ days: Int) -> String {
        days == 1 ? "🔥 1 day" : "🔥 \(days) days"
    }

    static func betterThan(_ percent: Int) -> String {
        "You did better than \(percent)% of players today."
    }

    static func players(_ players: String, solvedPercent: Int) -> String {
        "🌍 \(players) played · \(solvedPercent)% solved"
    }

    static func shareText(game: DailyGame, day: String, summary: String) -> String {
        "\(name(of: game)) · \(day)\n\(summary)\n\(shareLink(for: game))"
    }

    static func guessesLeft(_ count: Int) -> String {
        count == 1 ? "1 guess left" : "\(count) guesses left"
    }

    static func alreadyGuessed(_ country: String) -> String {
        "You've already guessed \(country)"
    }

    static func unknownCountry(_ name: String) -> String {
        "No country called \(name)"
    }

    static func itWas(_ answer: String) -> String {
        "It was \(answer)"
    }

    static let revealAnswer = "Reveal answer"
    static let revealTitle = "Reveal the answer?"
    static let revealMessage = "This ends the game, and it counts as not solved."
    static let keepPlaying = "Keep playing"

    static let gaveUp = "Gave up"

    static func gaveUpAfter(_ guesses: Int) -> String {
        switch guesses {
        case 0: gaveUp
        case 1: "Gave up after 1 guess"
        default: "Gave up after \(guesses) guesses"
        }
    }

    enum ShortestRoute {
        static let placeholder = "Name a country on the way"
        static let perfect = "Perfect"
        static let nextCountry = "Next country"
        static let allOutlines = "All borders"
        static let initials = "Initials"

        static func prompt(from start: String, to end: String) -> String {
            "\(start) to \(end)"
        }

        static func flagPrompt(from start: String, to end: String) -> String {
            "\(start) → \(end)"
        }

        static func over(_ guesses: Int) -> String {
            "+\(guesses)"
        }

        static func startOrEnd(_ country: String) -> String {
            "\(country) is already on the map"
        }

        static func hintsUsed(_ count: Int) -> String {
            count == 1 ? "1 hint used" : "\(count) hints used"
        }

        static let resultPerfect = "Perfect! No extra guesses or hints used"
        static let someHintsUsed = "hints used"

        static func extraGuesses(_ count: Int) -> String {
            count == 1 ? "1 extra guess" : "\(count) extra guesses"
        }

        static func noExtraGuesses(_ hints: String) -> String {
            "No extra guesses, but \(hints)"
        }

        static func extraGuessesAndHints(_ guesses: String, _ hints: String) -> String {
            "\(guesses) and \(hints)"
        }

        static func resultLine(_ line: ShortestRouteGame.ResultLine) -> String {
            switch line {
            case .perfect: resultPerfect
            case .outOfGuesses: DailyStrings.outOfGuesses
            case .gaveUp: DailyStrings.gaveUp
            case .extra(0, let hints): noExtraGuesses(hints.map(hintsUsed) ?? someHintsUsed)
            case .extra(let guesses, nil): extraGuesses(guesses)
            case .extra(let guesses, let hints?): extraGuessesAndHints(extraGuesses(guesses), hintsUsed(hints))
            }
        }
    }

    enum HotOrCold {
        static let prompt = "Find today's country"
        static let start = "Tap a country, then tap it again to guess."
        static let confirm = "Tap again to confirm your guess"
        static let neighbour = "Neighbour"

        static func km(_ km: Int) -> String {
            "\(km.formatted()) km"
        }

        static func found(_ guesses: Int) -> String {
            guesses == 1 ? "Found it in 1 guess" : "Found it in \(guesses) guesses"
        }
    }

    enum Trivia {
        static let countryPlaceholder = "Name a country"
        static let capitalPlaceholder = "Name a capital"
        static let showHint = "Show hint"
        static let hintLocked = "Hint after 2 wrong guesses"
        static let hintUsed = "Hint used"

        static func unknownCapital(_ name: String) -> String {
            "No capital called \(name)"
        }

        static func solved(_ guesses: Int) -> String {
            guesses == 1 ? "Solved in 1 guess" : "Solved in \(guesses) guesses"
        }
    }
}
