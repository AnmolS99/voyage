import XCTest
@testable import voyage

final class DailyDateTests: XCTestCase {
    private let utc = TimeZone(identifier: "UTC")!
    // 2026-11-28 12:00 UTC
    private let noon = Date(timeIntervalSince1970: 1_795_867_200)

    func testWritesGregorianDaysWhateverTheDeviceCalendar() {
        let buddhist = DateFormatter()
        buddhist.calendar = Calendar(identifier: .buddhist)
        buddhist.timeZone = utc
        buddhist.dateFormat = "yyyy-MM-dd"
        XCTAssertEqual(buddhist.string(from: noon), "2569-11-28", "a naive formatter on a Thai device")

        XCTAssertEqual(DailyDate.string(from: noon, in: utc), "2026-11-28")
    }

    func testUsesTheDevicesLocalDay() {
        XCTAssertEqual(DailyDate.string(from: noon, in: TimeZone(identifier: "Pacific/Kiritimati")!), "2026-11-29")
        XCTAssertEqual(DailyDate.string(from: noon, in: TimeZone(identifier: "Pacific/Pago_Pago")!), "2026-11-28")
    }

    func testServerWindowIsADayEitherSideOfUTCToday() {
        XCTAssertTrue(DailyDate.isWithinServerWindow("2026-11-27", now: noon))
        XCTAssertTrue(DailyDate.isWithinServerWindow("2026-11-28", now: noon))
        XCTAssertTrue(DailyDate.isWithinServerWindow("2026-11-29", now: noon))
        XCTAssertFalse(DailyDate.isWithinServerWindow("2026-11-26", now: noon))
        XCTAssertFalse(DailyDate.isWithinServerWindow("2026-11-30", now: noon))
        XCTAssertFalse(DailyDate.isWithinServerWindow("not a day", now: noon))
    }

    func testCountsTheSecondsToTheNextLocalMidnight() {
        XCTAssertEqual(DailyDate.secondsUntilMidnight(after: noon.addingTimeInterval(6 * 3600 + 48 * 60), in: utc), 18_720)
        XCTAssertEqual(DailyDate.secondsUntilMidnight(after: noon, in: TimeZone(identifier: "Asia/Kolkata")!), 6.5 * 3600)
    }

    func testNumbersDaysAcrossMonthsAndLeapDays() {
        XCTAssertEqual(DailyDate.dayNumber("1970-01-01"), 0)
        XCTAssertEqual(DailyDate.dayNumber("2028-03-01").map { $0 - DailyDate.dayNumber("2028-02-28")! }, 2)
        XCTAssertNil(DailyDate.dayNumber("not a day"))
    }
}
