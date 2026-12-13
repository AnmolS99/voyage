import Foundation

/// The link shared results end with. Where voyage is installed, it opens the Daily tab.
enum DailyLink {
    private static let shared = URL(string: DailyStrings.shareLink)!

    static func opensDaily(_ url: URL) -> Bool {
        url.scheme == shared.scheme
            && url.host()?.lowercased() == shared.host()
            && url.path() == shared.path()
    }
}
