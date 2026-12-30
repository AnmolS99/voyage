import XCTest
@testable import voyage

/// Mirrored by Android's `VisitDatesTest`; the written-out periods are iOS only,
/// since Android's unit tests have no ICU.
final class VisitDatesTests: XCTestCase {
    private func dates(_ from: String? = nil, _ to: String? = nil) -> VisitDates {
        VisitDates(from: from.flatMap(VisitDate.init), to: to.flatMap(VisitDate.init), today: VisitDate(2026, 12, 29))
    }

    private func picked(_ dates: VisitDates) -> [String?] { [dates.from.text, dates.to?.text] }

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

    func testDaysAreCountedFrom1970() {
        XCTAssertEqual(VisitDate(1970, 1, 1).firstDay, 0)
        XCTAssertEqual(VisitDate(2024, 3).firstDay, 19783)
        for date in [VisitDate(1900, 1, 1), VisitDate(2000, 2, 29), VisitDate(2024, 12, 31)] {
            XCTAssertEqual(VisitDate(day: date.firstDay), date)
        }
        XCTAssertEqual(VisitDate(2024, 2).nextFirstDay - VisitDate(2024, 2).firstDay, 29)
    }

    func testItStartsOnThisYear() {
        let dates = self.dates()
        XCTAssertEqual(picked(dates), ["2026", nil])
        XCTAssertTrue(dates.isUntouched)
        XCTAssertEqual(dates.bounds, VisitDate(1900).firstDay...VisitDate(2026).firstDay)
    }

    func testTheDialStopsAtTheNearestMark() {
        var dates = self.dates("2014")
        XCTAssertEqual(dates.mark(nearest: Double(VisitDate(2014, 5).firstDay)), VisitDate(2014).firstDay)
        XCTAssertEqual(dates.mark(nearest: Double(VisitDate(2014, 9).firstDay)), VisitDate(2015).firstDay)
        XCTAssertEqual(dates.mark(nearest: 1_000_000), VisitDate(2026).firstDay)
        XCTAssertEqual(dates.mark(-1, from: VisitDate(2014).firstDay), VisitDate(2013).firstDay)
        dates.zoom(to: 2)
        XCTAssertEqual(dates.mark(1, from: VisitDate(2014, 12).firstDay), VisitDate(2015, 1).firstDay)
        XCTAssertEqual(dates.mark(1, from: VisitDate(2026, 12).firstDay), VisitDate(2026, 12).firstDay)
    }

    func testZoomingKeepsWhatWasPicked() {
        var dates = self.dates("2025-04-12")
        dates.zoom(to: 1)
        XCTAssertEqual(dates.from.text, "2025")
        dates.pick(VisitDate(2024).firstDay)
        dates.zoom(to: 3)
        XCTAssertEqual(dates.from.text, "2024-04-12")
        dates = self.dates()
        dates.zoom(to: 3)
        XCTAssertEqual(dates.from.text, "2026-12-29")
    }

    func testAShortMonthTakesTheLastDay() {
        var dates = self.dates("2025-01-31")
        dates.zoom(to: 2)
        dates.pick(VisitDate(2025, 2).firstDay)
        dates.zoom(to: 3)
        XCTAssertEqual(dates.from.text, "2025-02-28")
    }

    func testAVisitCanStartInOneYearAndEndInAnother() {
        var dates = self.dates("2024-12")
        dates.focus(.to)
        XCTAssertEqual(picked(dates), ["2024-12", "2024-12"])
        dates.pick(VisitDate(2025, 1).firstDay)
        XCTAssertEqual(picked(dates), ["2024-12", "2025-01"])
    }

    func testTheEndCannotComeFirstOrBeInTheFuture() {
        var dates = self.dates("2025-04-12")
        dates.focus(.to)
        dates.pick(VisitDate(2025, 4, 1).firstDay)
        XCTAssertEqual(dates.to?.text, "2025-04-12")
        dates.pick(VisitDate(2027, 1, 1).firstDay)
        XCTAssertEqual(dates.to?.text, "2026-12-29")
        dates.zoom(to: 1)
        XCTAssertEqual(dates.bounds, VisitDate(2025).firstDay...VisitDate(2026).firstDay)
    }

    func testMovingTheStartPastTheEndTakesItAlong() {
        var dates = self.dates("2019-05", "2021-02")
        dates.pick(VisitDate(2020, 5).firstDay)
        XCTAssertEqual(picked(dates), ["2020-05", "2021-02"])
        dates.pick(VisitDate(2022, 5).firstDay)
        XCTAssertEqual(picked(dates), ["2022-05", "2022-05"])
    }

    func testRemovingTheEndTurnsTheStartAgain() {
        var dates = self.dates("2019", "2021")
        dates.focus(.to)
        XCTAssertEqual(dates.current.text, "2021")
        dates.clearEnd()
        XCTAssertEqual(picked(dates), ["2019", nil])
        XCTAssertEqual(dates.end, .from)
    }

    func testBothEndsAreEquallyExact() {
        var dates = self.dates("2024-06-29")
        dates.focus(.to)
        XCTAssertEqual(picked(dates), ["2024-06-29", "2024-06-29"])
        dates.pick(VisitDate(2024, 7, 14).firstDay)
        dates.zoom(to: 2)
        XCTAssertEqual(picked(dates), ["2024-06", "2024-07"])
        dates.focus(.from)
        dates.zoom(to: 3)
        XCTAssertEqual(picked(dates), ["2024-06-29", "2024-07-14"])
    }

    func testAnEarlierMixOfPrecisionsTakesTheLessExact() {
        XCTAssertEqual(picked(dates("2026-06-29", "2026-12")), ["2026-06", "2026-12"])
        XCTAssertEqual(picked(dates("2024-12", "2025")), ["2024", "2025"])
    }

    func testZoomingInKeepsTheOrderAndStaysOutOfTheFuture() {
        var dates = self.dates("2024-10-20")
        dates.focus(.to)
        dates.pick(VisitDate(2025, 3, 5).firstDay)
        dates.zoom(to: 1)
        dates.pick(VisitDate(2024).firstDay)
        dates.zoom(to: 3)
        XCTAssertEqual(picked(dates), ["2024-10-20", "2024-10-20"])
        dates = self.dates("2025-12-31")
        dates.zoom(to: 1)
        dates.pick(VisitDate(2026).firstDay)
        dates.zoom(to: 3)
        XCTAssertEqual(dates.from.text, "2026-12-29")
    }

    func testTheLengthIsShownForMonthsOnly() {
        func months(_ from: String, _ to: String) -> Int? {
            VisitDate(from).flatMap { from in VisitDate(to).flatMap { VisitDate.months(from: from, to: $0) } }
        }
        XCTAssertEqual(months("2024-12", "2025-01"), 2)
        XCTAssertNil(months("2025-04-12", "2025-05-03"))
        XCTAssertNil(months("2019", "2021"))
        XCTAssertNil(months("2025-04", "2025-04"))
        XCTAssertNil(months("2025-04", "2025-05-03"))
    }

    @MainActor
    func testTheDialComesToRestOnItsGoal() {
        let motion = VisitDialMotion(day: 100, precision: 1)
        motion.aim(at: 400, precision: 3)
        var frames = 0
        while motion.step(1.0 / 60, reduceMotion: false), frames < 600 { frames += 1 }
        XCTAssertLessThan(frames, 180)
        XCTAssertEqual(motion.position, 400)
        XCTAssertEqual(motion.scale, VisitDialMotion.scales[2], accuracy: 0.001)
    }

    @MainActor
    func testTheDialGivesPastItsEnds() {
        let motion = VisitDialMotion(day: 0, precision: 3)
        motion.grab()
        motion.drag(by: -38 * 10, within: -100...0, width: 380)
        XCTAssertGreaterThan(motion.position, 0)
        XCTAssertLessThan(motion.position, 6)
        XCTAssertEqual(motion.landing(velocity: 0), motion.position)
        XCTAssertLessThan(motion.landing(velocity: 1000), motion.position)
    }

    func testThePeriodLeavesOutTheLargeYear() {
        let locale = Locale(identifier: "en_GB")
        let expected = [
            ("2014", "2014", nil), ("2019", "2021", "2019–2021"), ("2025-04", "2025-04", "Apr"),
            ("2025-04-12", "2025-05-03", "12 Apr–3 May"), ("2024-12", "2025-01", "Dec 2024–Jan 2025"),
        ]
        for (from, to, text) in expected {
            let period = VisitDate(from).flatMap { VisitDate.periodBesideYear(from: $0, to: VisitDate(to), locale: locale) }
            XCTAssertEqual(period?.replacing(/\s*–\s*/, with: "–"), text)
        }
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
