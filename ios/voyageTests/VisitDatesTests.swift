import SwiftUI
import XCTest
@testable import voyage

/// Mirrored by Android's `VisitDatesTest`; the written-out periods are iOS only,
/// since Android's unit tests have no ICU.
final class VisitDatesTests: XCTestCase {
    private func dates(_ from: String? = nil, _ to: String? = nil) -> VisitDates {
        VisitDates(from: from.flatMap(VisitDate.init), to: to.flatMap(VisitDate.init), today: VisitDate(2026, 12, 29))
    }

    private func picked(_ dates: VisitDates) -> [String?] { [dates.from?.text, dates.to?.text] }

    func testDatesReadBackAsExactlyAsTheyWereWritten() {
        for text in ["2025", "2025-04", "2025-04-12"] { XCTAssertEqual(VisitDate(text)?.text, text) }
        XCTAssertNil(VisitDate(""))
        XCTAssertNil(VisitDate("2025-xx"))
    }

    func testOnlySharedPartsAreCompared() {
        XCTAssertTrue(VisitDate(2024, 12).isBefore(VisitDate(2025, 1)))
        XCTAssertTrue(VisitDate(2024, 12).isBefore(VisitDate(2025)))
        XCTAssertFalse(VisitDate(2025).isBefore(VisitDate(2025, 4)))
        XCTAssertFalse(VisitDate(2025, 4).isBefore(VisitDate(2025, 4, 12)))
    }

    @MainActor
    func testTheYearsStartInLineWithTheForm() throws {
        let host = UIHostingController(rootView: OpeningLedge())
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = host
        window.makeKeyAndVisible()
        RunLoop.main.run(until: Date().addingTimeInterval(1.5))
        let row = try XCTUnwrap(horizontalScroller(in: host.view))
        XCTAssertEqual(row.contentOffset.x, -row.adjustedContentInset.left, accuracy: 0.5)
    }

    @MainActor
    private func horizontalScroller(in view: UIView) -> UIScrollView? {
        if let scroller = view as? UIScrollView, scroller.contentSize.width > scroller.bounds.width { return scroller }
        return view.subviews.lazy.compactMap { self.horizontalScroller(in: $0) }.first
    }

    func testTheYearsGoBackTo1900() {
        XCTAssertEqual(dates().years.first, 2026)
        XCTAssertEqual(dates().years.last, 1900)
    }

    func testAVisitCanStartInOneYearAndEndInAnother() {
        var dates = self.dates()
        dates.pickYear(2024)
        dates.pickMonth(12)
        dates.focus(.to)
        XCTAssertEqual(dates.years, [2024, 2025, 2026])
        XCTAssertNil(dates.to)
        dates.pickYear(2025)
        dates.pickMonth(1)
        XCTAssertEqual(picked(dates), ["2024-12", "2025-01"])
    }

    func testTheEndCannotComeFirstOrBeInTheFuture() {
        var dates = self.dates("2025-04")
        XCTAssertFalse(dates.allows(VisitDate(2027)))
        dates.focus(.to)
        XCTAssertFalse(dates.allows(VisitDate(2025, 3)))
        XCTAssertTrue(dates.allows(VisitDate(2025, 5)))
        XCTAssertFalse(dates.allows(VisitDate(2026, 12, 30)))
    }

    func testMovingTheStartDropsAnEndThatIsNoLongerAfterIt() {
        var dates = self.dates("2019-05", "2021-02")
        dates.pickYear(2020)
        XCTAssertEqual(picked(dates), ["2020-05", "2021-02"])
        dates.pickYear(2022)
        XCTAssertEqual(picked(dates), ["2022-05", nil])
    }

    func testTheEndIsNeverMoreExactThanTheStart() {
        var dates = self.dates("2019-05", "2021-02")
        dates.pickMonth(5)
        XCTAssertEqual(picked(dates), ["2019", "2021"])
    }

    func testPickingAgainClears() {
        var dates = self.dates("2019-05", "2021-02")
        dates.pickYear(2019)
        XCTAssertEqual(picked(dates), [nil, nil])
        dates = self.dates("2019", "2021")
        dates.focus(.to)
        dates.clearEnd()
        XCTAssertEqual(picked(dates), ["2019", nil])
        XCTAssertEqual(dates.end, .from)
    }

    func testDaysArePickedFirstToLast() {
        var dates = self.dates("2025-04")
        dates.showDays()
        dates.pickDay(VisitDate(2025, 4, 12))
        XCTAssertEqual(dates.end, .to)
        dates.pickDay(VisitDate(2025, 4, 20))
        XCTAssertEqual(picked(dates), ["2025-04-12", "2025-04-20"])
        dates.pickDay(VisitDate(2025, 4, 3))
        XCTAssertEqual(picked(dates), ["2025-04-03", nil])
        dates.focus(.from)
        dates.pickDay(VisitDate(2025, 4, 5))
        XCTAssertEqual(picked(dates), ["2025-04-05", nil])
    }

    func testDoneKeepsTheDaysAndTheMonthAloneDropsThem() {
        var dates = self.dates("2024-12")
        dates.showDays()
        dates.finishDays()
        XCTAssertEqual(dates.step, .months)
        dates.showDays()
        dates.pickDay(VisitDate(2024, 12, 28))
        dates.showMonth(by: 1)
        dates.pickDay(VisitDate(2025, 1, 3))
        dates.finishDays()
        XCTAssertEqual(dates.step, .done)
        XCTAssertEqual(picked(dates), ["2024-12-28", "2025-01-03"])
        dates.focus(.to)
        XCTAssertEqual(dates.step, .days)
        XCTAssertEqual(dates.shown, VisitDate(2025, 1))
        dates.justTheMonth()
        XCTAssertEqual(picked(dates), ["2024-12", "2025-01"])
    }

    func testTheCalendarStopsAtThisMonth() {
        var dates = self.dates("2026-12")
        dates.showMonth(by: 1)
        XCTAssertEqual(dates.shown, VisitDate(2026, 12))
        XCTAssertFalse(dates.canShowNextMonth)
        dates.showMonth(by: -12)
        XCTAssertEqual(dates.shown, VisitDate(2025, 12))
    }

    func testMonthsBetweenTheEndsAreMarked() {
        var dates = self.dates("2024-11", "2025-02")
        XCTAssertEqual((10...12).map { dates.mark(VisitDate(2024, $0)) }, [.none, .selected, .between])
        dates.focus(.to)
        XCTAssertEqual((1...3).map { dates.mark(VisitDate(2025, $0)) }, [.between, .selected, .none])
    }

    func testPeriodsAreWrittenOut() {
        let locale = Locale(identifier: "en_GB")
        let expected = [
            ("2014", "2014", "2014"), ("2019", "2021", "2019–2021"), ("2025-04", "2025-04", "April 2025"),
            ("2024-11", "2024-12", "Nov–Dec 2024"), ("2024-12", "2025-01", "Dec 2024–Jan 2025"),
            ("2025-04-12", "2025-04-20", "12–20 Apr 2025"), ("2024-12-28", "2025-01-03", "28 Dec 2024–3 Jan 2025"),
            ("2024-12", "2025", "Dec 2024–2025"),
        ]
        for (from, to, text) in expected {
            let period = VisitDate(from).map { VisitDate.period(from: $0, to: VisitDate(to), locale: locale) }
            // ICU's thin spaces around the dash differ between versions.
            XCTAssertEqual(period?.replacing(/\s*–\s*/, with: "–"), text)
        }
    }
}

/// The strip as the dock opens it: asked first, then grown into the form.
private struct OpeningLedge: View {
    @State private var draft: VisitDraft?

    var body: some View {
        VisitLedge(mode: draft == nil ? .ask : .form, country: "Japan", draft: $draft, tuck: 26, cardRadius: 26,
                   showsHeader: true, maxFormHeight: 600, onAdd: {}, onSave: { _ in }, onSee: {})
            .padding(.horizontal, 16)
            .task {
                try? await Task.sleep(for: .milliseconds(300))
                withAnimation(CountriesDock.morph(opening: true, reduceMotion: false)) { draft = VisitDraft(country: "Japan") }
            }
    }
}
