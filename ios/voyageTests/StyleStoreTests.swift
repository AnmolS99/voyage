import StoreKitTest
import XCTest
@testable import voyage

@MainActor
final class StyleStoreTests: XCTestCase {
    private var session: SKTestSession!

    override func setUp() async throws {
        let url = try XCTUnwrap(Bundle.main.url(forResource: "TipJar", withExtension: "storekit"))
        session = try SKTestSession(contentsOf: url)
        session.resetToDefaultState()
        session.disableDialogs = true
        session.clearTransactions()
    }

    override func tearDown() async throws {
        session.clearTransactions()
    }

    func testOnlyAntiqueCostsMoney() {
        XCTAssertEqual(GlobeStyle.allCases.filter { $0.productID != nil }, [.antique])
        XCTAssertEqual(GlobeStyle.antique.productID, "com.anmol.voyage.style.antique")
    }

    func testFreeStylesAreUnlockedAndAntiqueIsNot() async {
        let store = StyleStore()
        await store.refresh()
        XCTAssertEqual(GlobeStyle.allCases.filter(store.isUnlocked), [.stylized, .natural, .realistic])
    }

    func testBuyingUnlocksTheStyleForLaterLaunchesToo() async {
        let store = StyleStore()
        await store.loadPrices()
        XCTAssertNotNil(store.prices[.antique])
        let bought = await store.buy(.antique)
        XCTAssertTrue(bought)

        let relaunched = StyleStore()
        await relaunched.refresh()
        XCTAssertTrue(relaunched.isUnlocked(.antique))
    }

    func testARefundTakesTheStyleBack() async throws {
        let store = StyleStore()
        await store.loadPrices()
        _ = await store.buy(.antique)
        let transaction = try XCTUnwrap(session.allTransactions().first)
        try session.refundTransaction(identifier: transaction.identifier)

        var revoked: [GlobeStyle] = []
        for _ in 0..<20 where revoked.isEmpty {
            await store.refresh { revoked.append($0) }
            try await Task.sleep(for: .milliseconds(100))
        }
        XCTAssertEqual(revoked, [.antique])
        XCTAssertFalse(store.isUnlocked(.antique))
    }

    func testAFailedPurchaseSaysSoAndUnlocksNothing() async {
        let store = StyleStore()
        await store.loadPrices()
        session.failTransactionsEnabled = true
        let bought = await store.buy(.antique)
        XCTAssertFalse(bought)
        XCTAssertNotNil(store.message)
        XCTAssertFalse(store.isBusy)
    }
}
