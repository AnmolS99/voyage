import AVKit
import SwiftUI

struct WhatsNew: Decodable {
    struct Item: Decodable {
        let title, icon: String?
        let body: String
        let platforms: [String]?
        var applies: Bool { platforms?.contains("ios") ?? true }
    }

    struct Media: Decodable {
        let poster, alt: String
        let video: String?
    }

    let version: String
    let media: Media?
    let features, fixes: [Item]

    static func asset(_ name: String) -> URL? {
        Bundle.main.url(forResource: name, withExtension: nil, subdirectory: "whats-new")
    }

    private static let installed = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.0"

    static let current: WhatsNew? = {
        guard let url = asset("release.json"),
              let news = try? JSONDecoder().decode(Self.self, from: Data(contentsOf: url)),
              !newer(news.version, than: installed),
              (news.features + news.fixes).contains(where: \.applies) else { return nil }
        return news
    }()

    private static func newer(_ version: String, than other: String) -> Bool {
        func parts(_ value: String) -> [Int] {
            let numbers = value.split(separator: ".").compactMap { Int($0) }
            return numbers.count == 2 ? numbers + [0] : numbers
        }
        return parts(other).lexicographicallyPrecedes(parts(version))
    }

    static func shouldShow(seen: String?, release: String, installed: String) -> Bool {
        guard let seen else { return false }
        return newer(release, than: seen) && !newer(release, than: installed)
    }

    private static let key = "lastSeenWhatsNewVersion"

    // 1.16 predates announcements. Look for local use before startup writes today's Daily state.
    static func migrateExistingInstall(_ defaults: UserDefaults = .standard) {
        guard defaults.string(forKey: key) == nil else { return }
        let localKeys = ["dailyBadgeNextDate", "dailyToastDay", "dailyVisitedDay", "globeStyle", "themeMode"]
        if localKeys.contains(where: { defaults.object(forKey: $0) != nil }) {
            defaults.set("1.16.0", forKey: key)
        }
    }

    static func pending() -> Bool {
        guard let current else { return false }
        let defaults = UserDefaults.standard
        let seen = defaults.string(forKey: key)
        if seen == nil { current.markSeen() }
        return shouldShow(seen: seen, release: current.version, installed: installed)
    }

    func markSeen() {
        let defaults = UserDefaults.standard
        if let previous = defaults.string(forKey: Self.key), !Self.newer(version, than: previous) { return }
        defaults.set(version, forKey: Self.key)
    }
}

struct WhatsNewSheet: View {
    let news: WhatsNew
    let dark: Bool
    @Environment(\.dismiss) private var dismiss

    private var accent: Color { dark ? AppColors.buttonColor : AppColors.postcardAccent }
    private var secondary: Color { AppColors.textSecondary(isDarkMode: dark) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 4) {
                        heading("What’s new", size: 36)
                        Text("Version \(news.version)")
                            .font(.custom(AppFonts.textName(for: .semibold), size: 13))
                            .foregroundStyle(secondary)
                    }
                    if let media = news.media, news.features.first?.applies == true {
                        WhatsNewMedia(media: media)
                    }
                    ForEach(news.features.indices, id: \.self) { index in
                        let feature = news.features[index]
                        if feature.applies {
                            HStack(alignment: .top, spacing: 14) {
                                if index != 0 {
                                    Image(systemName: symbol(feature.icon))
                                        .foregroundStyle(accent)
                                        .frame(width: 42, height: 42)
                                        .background(AppColors.cardBackground(isDarkMode: dark), in: RoundedRectangle(cornerRadius: 14))
                                        .accessibilityHidden(true)
                                }
                                VStack(alignment: .leading, spacing: 4) {
                                    heading(feature.title ?? "", size: index == 0 ? 27 : 22)
                                    Text(feature.body).foregroundStyle(secondary)
                                }
                            }
                        }
                    }
                    let fixes = news.fixes.filter(\.applies)
                    if !fixes.isEmpty {
                        Divider()
                        VStack(alignment: .leading, spacing: 5) {
                            Text(news.features.contains(where: \.applies) ? "Also in this update" : "In this update")
                                .font(.custom(AppFonts.textName(for: .semibold), size: 14))
                                .foregroundStyle(accent)
                            Text(fixes.map(\.body).joined(separator: " ")).foregroundStyle(secondary)
                        }
                    }
                }
                .font(.custom(AppFonts.textName(for: .regular), size: 15))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: dark))
                .frame(maxWidth: 480, alignment: .leading)
                .padding(.horizontal, 23).padding(.bottom, 28)
                .frame(maxWidth: .infinity)
            }
            .background(AppColors.pageBackground(isDarkMode: dark))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { CloseToolbarItem(isDarkMode: dark, placement: .topBarTrailing) { dismiss() } }
        }
        .onAppear { news.markSeen() }
    }

    private func heading(_ text: String, size: CGFloat) -> some View {
        Text(text).font(.custom(AppFonts.displayName(for: .medium), size: size))
            .accessibilityAddTraits(.isHeader)
    }

    private func symbol(_ icon: String?) -> String {
        switch icon {
        case "route": "point.topleft.down.to.point.bottomright.curvepath"
        case "reveal": "eye"
        default: "sparkles"
        }
    }
}

private struct WhatsNewMedia: View {
    let media: WhatsNew.Media
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var phase
    @State private var player: AVPlayer?

    var body: some View {
        if let url = WhatsNew.asset(media.poster), let image = UIImage(contentsOfFile: url.path) {
            Image(uiImage: image).resizable().scaledToFit()
                .accessibilityLabel(media.alt)
                .overlay {
                    if let player, !reduceMotion, phase == .active {
                        VideoPlayer(player: player)
                            .onAppear { player.play() }
                            .onDisappear { player.pause() }
                    }
                }
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .task {
                    guard let name = media.video, let url = WhatsNew.asset(name) else { return }
                    let playback = AVPlayer(url: url)
                    playback.isMuted = true
                    player = playback
                }
        }
    }
}
