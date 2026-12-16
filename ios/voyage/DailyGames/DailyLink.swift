import Foundation

/// The link shared results end with. Where voyage is installed, it opens the Daily tab.
struct DailyLink {
    let game: DailyGame?
    private static let shared = URL(string: DailyStrings.shareLink)!

    init?(_ url: URL) {
        guard url.scheme == Self.shared.scheme,
              url.host()?.lowercased() == Self.shared.host(),
              url.path() == Self.shared.path() else { return nil }
        let selector = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first { $0.name == "game" }
        game = selector.map { DailyGame(rawValue: $0.value ?? "") ?? .shortestRoute }
    }
}
