import XCTest
@testable import voyage

final class WhatsNewTests: XCTestCase {
    func testLegacyInstall() throws {
        let suite = UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        WhatsNew.migrateExistingInstall(defaults)
        XCTAssertNil(defaults.string(forKey: "lastSeenWhatsNewVersion"))
        defaults.set("2026-12-01", forKey: "dailyVisitedDay")
        WhatsNew.migrateExistingInstall(defaults)
        XCTAssertEqual(defaults.string(forKey: "lastSeenWhatsNewVersion"), "1.16.0")
        defaults.set("1.18.0", forKey: "lastSeenWhatsNewVersion")
        WhatsNew.migrateExistingInstall(defaults)
        XCTAssertEqual(defaults.string(forKey: "lastSeenWhatsNewVersion"), "1.18.0")
    }

    func testAnnouncements() throws {
        struct Example: Decodable {
            let seen: String?
            let release, installed: String
            let show: Bool
        }
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "whats-new", withExtension: "json"))
        for example in try JSONDecoder().decode([Example].self, from: Data(contentsOf: url)) {
            XCTAssertEqual(WhatsNew.shouldShow(seen: example.seen, release: example.release, installed: example.installed), example.show)
        }
        let news = try XCTUnwrap(WhatsNew.current)
        if let media = news.media { XCTAssertNotNil(WhatsNew.asset(media.poster)) }
    }
}
