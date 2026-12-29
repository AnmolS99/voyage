import Foundation

/// When a visit began or ended, as exactly as it is remembered: "2025",
/// "2025-04" or "2025-04-12". Android `VisitDate`.
struct VisitDate: Hashable {
    let year: Int
    let month: Int?
    let day: Int?

    init(_ year: Int, _ month: Int? = nil, _ day: Int? = nil) {
        self.year = year
        self.month = month
        self.day = month == nil ? nil : day
    }

    init?(_ text: String) {
        let parts = text.split(separator: "-").map { Int($0) }
        guard (1...3).contains(parts.count), let year = parts[0], !parts.contains(nil) else { return nil }
        self.init(year, parts.count > 1 ? parts[1] : nil, parts.count > 2 ? parts[2] : nil)
    }

    var text: String {
        ([String(format: "%04d", year)] + [month, day].compactMap { $0 }.map { String(format: "%02d", $0) })
            .joined(separator: "-")
    }

    /// 1 for a year, 2 for a month, 3 for a day.
    var precision: Int { day != nil ? 3 : month != nil ? 2 : 1 }

    func upTo(_ precision: Int) -> VisitDate {
        VisitDate(year, precision > 1 ? month : nil, precision > 2 ? day : nil)
    }

    /// Exactly the day this many days after 1 January 1970.
    init(day index: Int) {
        // Howard Hinnant's civil calendar: years that start in March, in 400-year eras.
        let days = index + 719_468
        let era = days.floored(by: 146_097)
        let ofEra = days - era * 146_097
        let yearOfEra = (ofEra - ofEra / 1_460 + ofEra / 36_524 - ofEra / 146_096) / 365
        let ofYear = ofEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
        let shifted = (5 * ofYear + 2) / 153
        let month = shifted < 10 ? shifted + 3 : shifted - 9
        self.init(yearOfEra + era * 400 + (month <= 2 ? 1 : 0), month, ofYear - (153 * shifted + 2) / 5 + 1)
    }

    /// The first day it covers, counted from 1 January 1970.
    var firstDay: Int {
        let month = month ?? 1
        let year = month <= 2 ? year - 1 : year
        let era = year.floored(by: 400)
        let yearOfEra = year - era * 400
        let ofYear = (153 * (month > 2 ? month - 3 : month + 9) + 2) / 5 + (day ?? 1) - 1
        return era * 146_097 + yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + ofYear - 719_468
    }

    /// The first day after it.
    var nextFirstDay: Int {
        guard let month else { return VisitDate(year + 1).firstDay }
        guard day == nil else { return firstDay + 1 }
        return (month == 12 ? VisitDate(year + 1) : VisitDate(year, month + 1)).firstDay
    }

    /// Compares only the parts both have, so neither of "2025" and "2025-04" is before the other.
    func isBefore(_ other: VisitDate) -> Bool {
        if year != other.year { return year < other.year }
        guard let month, let otherMonth = other.month else { return false }
        if month != otherMonth { return month < otherMonth }
        guard let day, let otherDay = other.day else { return false }
        return day < otherDay
    }

    func label(longMonth: Bool = false, locale: Locale = .autoupdatingCurrent) -> String {
        guard let date = noon else { return "" }
        let formatter = DateFormatter()
        formatter.calendar = Self.calendar
        formatter.locale = locale
        formatter.setLocalizedDateFormatFromTemplate(longMonth && precision == 2 ? "yMMMM" : template)
        return formatter.string(from: date)
    }

    /// The date without its year, which stands on its own: "12 Apr", "Apr" or "2025".
    func shortLabel(locale: Locale = .autoupdatingCurrent) -> String {
        guard precision > 1, let date = noon else { return String(year) }
        let formatter = DateFormatter()
        formatter.calendar = Self.calendar
        formatter.locale = locale
        formatter.setLocalizedDateFormatFromTemplate(precision == 2 ? "LLL" : "MMMd")
        return formatter.string(from: date)
    }

    /// "Nov – Dec 2024", "12 – 20 Apr 2025" or, with no end, "April 2025", in the device's own style.
    static func period(from: VisitDate, to: VisitDate?, locale: Locale = .autoupdatingCurrent) -> String {
        guard let to, from.isBefore(to) else { return from.label(longMonth: true, locale: locale) }
        guard from.precision == to.precision, let start = from.noon, let end = to.noon else {
            return "\(from.label(locale: locale)) – \(to.label(locale: locale))"
        }
        let formatter = DateIntervalFormatter()
        formatter.calendar = calendar
        formatter.locale = locale
        formatter.dateTemplate = from.template
        return formatter.string(from: start, to: end)
    }

    /// The period beside `from`'s year in large type: nil when the year says it all,
    /// and without the year when that is the only one.
    static func periodBesideYear(from: VisitDate, to: VisitDate?, locale: Locale = .autoupdatingCurrent) -> String? {
        let end = to.flatMap { from.isBefore($0) ? $0 : nil }
        guard from.year == (end ?? from).year else { return period(from: from, to: end, locale: locale) }
        guard from.precision > 1 else { return nil }
        guard let end, end.precision == from.precision, let first = from.noon, let last = end.noon else {
            return end == nil ? from.shortLabel(locale: locale) : period(from: from, to: end, locale: locale)
        }
        let formatter = DateIntervalFormatter()
        formatter.calendar = calendar
        formatter.locale = locale
        formatter.dateTemplate = from.precision == 2 ? "MMM" : "MMMd"
        return formatter.string(from: first, to: last)
    }

    /// The years in the picker are Gregorian, whatever calendar the device uses.
    static let calendar = Calendar(identifier: .gregorian)

    static var today: VisitDate {
        let now = calendar.dateComponents([.year, .month, .day], from: Date())
        return VisitDate(now.year ?? 0, now.month, now.day)
    }

    private var template: String { ["y", "yMMM", "yMMMd"][precision - 1] }
    private var noon: Date? { DailyDate.noon(of: VisitDate(year, month ?? 1, day ?? 1).text) }
}

/// How long a visit lasted, when its dates say. Android `VisitLength`.
enum VisitLength: Equatable {
    case days(Int), months(Int)

    init?(from: VisitDate, to: VisitDate) {
        guard from.isBefore(to), from.precision == to.precision, let first = from.month, let last = to.month else { return nil }
        self = from.day == nil
            ? .months((to.year - from.year) * 12 + last - first + 1)
            : .days(to.firstDay - from.firstDay + 1)
    }
}

/// The dates of a visit while the dial turns: a year is enough, and an end is
/// optional. Android `VisitDates`, with the same tests.
struct VisitDates: Equatable {
    enum End { case from, to }

    /// A whole day, of which the first `precision` parts are picked. The rest is where
    /// the dial lands when it zooms in.
    private struct Pick: Equatable {
        var day: VisitDate
        var precision: Int

        var date: VisitDate { day.upTo(precision) }

        init(_ date: VisitDate, today: VisitDate) {
            day = VisitDate(date.year, date.month ?? today.month, date.month == nil ? today.day : date.day ?? 1).inItsMonth
            precision = date.precision
        }
    }

    static let firstYear = 1900

    let today: VisitDate
    private var start: Pick
    private var finish: Pick?
    /// The end the dial turns.
    private(set) var end = End.from

    init(from: VisitDate? = nil, to: VisitDate? = nil, today: VisitDate) {
        self.today = today
        let from = from ?? today.upTo(1)
        start = Pick(from, today: today)
        if let to, from.isBefore(to) { finish = Pick(to, today: today) }
    }

    var from: VisitDate { start.date }
    /// Never before `from`, but it can be the same.
    var to: VisitDate? { finish?.date }
    var current: VisitDate { picked.date }
    /// 1 turns years, 2 months, 3 days.
    var precision: Int { picked.precision }
    var isUntouched: Bool { self == VisitDates(today: today) }

    /// The first and last mark the dial can stop at, as days.
    var bounds: ClosedRange<Int> {
        let first = end == .from ? VisitDate(Self.firstYear) : from.upTo(min(precision, from.precision))
        return first.firstDay...max(first.firstDay, today.upTo(precision).firstDay)
    }

    /// The mark nearest a place on the dial.
    func mark(nearest day: Double) -> Int {
        let day = min(max(day, Double(bounds.lowerBound)), Double(bounds.upperBound))
        let mark = VisitDate(day: Int(day.rounded(.down))).upTo(precision)
        let isPastHalf = day - Double(mark.firstDay) >= Double(mark.nextFirstDay) - day
        return clamped(isPastHalf ? mark.nextFirstDay : mark.firstDay)
    }

    /// The next mark, or with -1 the one before.
    func mark(_ offset: Int, from day: Int) -> Int {
        let date = VisitDate(day: day).upTo(precision)
        return clamped(offset > 0 ? date.nextFirstDay : VisitDate(day: date.firstDay - 1).upTo(precision).firstDay)
    }

    mutating func pick(_ day: Int) {
        let date = VisitDate(day: clamped(day))
        var pick = picked
        pick.day = VisitDate(date.year, precision > 1 ? date.month : pick.day.month, precision > 2 ? date.day : pick.day.day).inItsMonth
        picked = pick
    }

    mutating func zoom(to precision: Int) {
        picked.precision = precision
        let day = clamped(current.firstDay)
        if day != current.firstDay { pick(day) } else { picked = picked }
    }

    mutating func focus(_ end: End) {
        self.end = end
        if end == .to, finish == nil { finish = start }
    }

    mutating func clearEnd() {
        finish = nil
        end = .from
    }

    /// Moving the start past the end takes the end along.
    private var picked: Pick {
        get { end == .from ? start : finish ?? start }
        set {
            if end == .to { finish = newValue; return }
            start = newValue
            if let finish, finish.date.isBefore(start.date) { self.finish = start }
        }
    }

    private func clamped(_ day: Int) -> Int { min(max(day, bounds.lowerBound), bounds.upperBound) }
}

private extension VisitDate {
    /// 31 February is the 28th or 29th.
    var inItsMonth: VisitDate {
        guard let month, let day else { return self }
        let length = VisitDate(year, month).nextFirstDay - VisitDate(year, month).firstDay
        return VisitDate(year, month, min(day, length))
    }
}

private extension Int {
    func floored(by divisor: Int) -> Int { Int((Double(self) / Double(divisor)).rounded(.down)) }
}
