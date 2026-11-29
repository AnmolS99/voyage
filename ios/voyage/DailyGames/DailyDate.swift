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

    private static func formatter(_ timeZone: TimeZone) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = timeZone
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }
}
