import SwiftUI

@main
struct voyageApp: App {
    @Environment(\.scenePhase) private var scenePhase

    init() {
        WhatsNew.migrateExistingInstall()
        // Parse country data in the background while the globe scene loads
        CountryDataCache.prewarm()

        AppFonts.configureAppearance()

        // Pre-render 3D medal artwork so the Achievements tab opens instantly
        // (medal emojis mirror the achievements built in AchievementsView)
        MedalSceneView.prewarmArtwork(
            medals: ["🌍", "🏛️", "⭐️"] + Continent.allCases.filter { $0 != .antarctica }.map(\.medal)
        )
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environment(OnlineServices.shared.account)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { OnlineServices.shared.appBecameActive() }
        }
    }
}
