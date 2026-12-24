import Foundation

/// The link shared results end with. Where voyage is installed, it opens the Daily tab.
struct DailyLink {
    let game: DailyGame?

    init?(_ url: URL) {
        guard url.scheme == "https", let host = url.host()?.lowercased() else { return nil }
        let address = "https://\(host)\(url.path())"
        game = DailyGame.allCases.first { DailyStrings.shareLink(for: $0) == address }
        guard game != nil || address == DailyStrings.shareLink else { return nil }
    }
}
