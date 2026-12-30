import Foundation

/// The one way the app writes a puzzle day: `yyyy-MM-dd` in the Gregorian
/// calendar, whatever calendar or locale the device uses.
enum DailyDate {
    private static let utc = TimeZone(identifier: "UTC")!

    static func string(from date: Date, in timeZone: TimeZone = .current) -> String {
        formatter(timeZone).string(from: date)
    }

    /// Whether the server still takes a result for this day: within a day of UTC
    /// today, which covers every time zone's today.
    static func isWithinServerWindow(_ day: String, now: Date = Date()) -> Bool {
        let utcFormatter = formatter(utc)
        guard let date = utcFormatter.date(from: day),
              let today = utcFormatter.date(from: utcFormatter.string(from: now))
        else { return false }
        return abs(date.timeIntervalSince(today)) <= 24 * 60 * 60
    }

    /// Days since 1970-01-01, so days can be counted and compared.
    static func dayNumber(_ day: String) -> Int? {
        formatter(utc).date(from: day).map { Int(($0.timeIntervalSince1970 / 86_400).rounded()) }
    }

    /// The middle of the day, which exists in every time zone; midnight can be
    /// skipped by a clock change.
    static func noon(of day: String, in timeZone: TimeZone = .current) -> Date? {
        let parts = day.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12))
    }

    /// Seconds from `date` to the next local midnight, when new puzzles arrive.
    static func secondsUntilMidnight(after date: Date, in timeZone: TimeZone = .current) -> TimeInterval {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let midnight = calendar.nextDate(after: date, matching: DateComponents(hour: 0, minute: 0, second: 0), matchingPolicy: .nextTime) ?? date
        return midnight.timeIntervalSince(date)
    }

    private static func formatter(_ timeZone: TimeZone) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = timeZone
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }
}
