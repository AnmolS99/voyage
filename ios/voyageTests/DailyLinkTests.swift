import XCTest
@testable import voyage

/// `shared/fixtures/daily/links.json`, which Android's `DailyLinkTest` reads too.
final class DailyLinkTests: XCTestCase {
    func testOnlyTheSharedLinkOpensDaily() throws {
        struct Fixture: Decodable {
            let opensDaily, ignored: [URL]
            let games: [String: DailyGame]
        }
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "links", withExtension: "json"))
        let fixture = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))

        for link in fixture.opensDaily { XCTAssertNil(try XCTUnwrap(DailyLink(link)).game) }
        for (url, game) in fixture.games {
            XCTAssertEqual(DailyLink(try XCTUnwrap(URL(string: url)))?.game, game, url)
        }
        for link in fixture.ignored { XCTAssertNil(DailyLink(link), link.absoluteString) }
    }
}
