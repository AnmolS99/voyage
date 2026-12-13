import XCTest
@testable import voyage

/// `shared/fixtures/daily/links.json`, which Android's `DailyLinkTest` reads too.
final class DailyLinkTests: XCTestCase {
    func testOnlyTheSharedLinkOpensDaily() throws {
        struct Fixture: Decodable { let opensDaily, ignored: [URL] }
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "links", withExtension: "json"))
        let fixture = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))

        for link in fixture.opensDaily { XCTAssertTrue(DailyLink.opensDaily(link), link.absoluteString) }
        for link in fixture.ignored { XCTAssertFalse(DailyLink.opensDaily(link), link.absoluteString) }
    }
}
