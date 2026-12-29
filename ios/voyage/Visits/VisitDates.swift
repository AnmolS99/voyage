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

    /// The years in the picker are Gregorian, whatever calendar the device uses.
    static let calendar = Calendar(identifier: .gregorian)

    static var today: VisitDate {
        let now = calendar.dateComponents([.year, .month, .day], from: Date())
        return VisitDate(now.year ?? 0, now.month, now.day)
    }

    private var template: String { ["y", "yMMM", "yMMMd"][precision - 1] }
    private var noon: Date? { DailyDate.noon(of: VisitDate(year, month ?? 1, day ?? 1).text) }
}

/// The dates of a visit while they are picked: only a year is needed, and an
/// end is optional. Android `VisitDates`, with the same tests.
struct VisitDates: Equatable {
    enum End { case from, to }
    /// Years and months, a calendar, or exact days already picked.
    enum Step { case months, days, done }
    enum Mark { case none, selected, between }

    static let firstYear = 1900

    let today: VisitDate
    private(set) var from: VisitDate?
    /// The end as picked so far, which may not be after `from` yet.
    private var pickedTo: VisitDate?
    private(set) var end = End.from
    private(set) var step = Step.months
    /// The calendar's month.
    private(set) var shown: VisitDate

    init(from: VisitDate? = nil, to: VisitDate? = nil, today: VisitDate) {
        self.today = today
        self.from = from
        step = from?.day == nil ? .months : .done
        shown = (from ?? today).upTo(2)
        if let from, let to, from.isBefore(to) { pickedTo = to }
    }

    /// The end, once it is after the start.
    var to: VisitDate? {
        guard let from, let pickedTo, from.isBefore(pickedTo) else { return nil }
        return pickedTo
    }

    var current: VisitDate? { end == .from ? from : pickedTo }

    /// Every year since `firstYear`, newest first; for the end, from the start's year on.
    var years: [Int] {
        if end == .to, let from { return Array(from.year...max(from.year, today.year)) }
        return (Self.firstYear...max(Self.firstYear, today.year)).reversed()
    }

    var picksMonths: Bool { step == .months && current != nil && (end == .from || from?.month != nil) }

    var canShowNextMonth: Bool { shown.isBefore(today.upTo(2)) }

    func allows(_ date: VisitDate) -> Bool {
        if today.isBefore(date) { return false }
        guard end == .to, date.precision < 3, let from else { return true }
        return !date.isBefore(from)
    }

    func mark(_ date: VisitDate) -> Mark {
        let precision = date.precision
        if precision == 3 ? date == from || date == to : date == current?.upTo(precision) { return .selected }
        guard let from, let to, min(from.precision, to.precision) >= precision else { return .none }
        return date.isBefore(from) || to.isBefore(date) ? .none : .between
    }

    mutating func focus(_ end: End) {
        guard end == .from || from != nil else { return }
        self.end = end
        if end == .to, pickedTo == nil, let from { pickedTo = VisitDate(from.year) }
        if step == .done { step = .days }
        if let month = [current, from].compactMap({ $0 }).first(where: { $0.month != nil }) { shown = month.upTo(2) }
    }

    mutating func pickYear(_ year: Int) {
        if end == .to {
            if pickedTo?.year != year { pickedTo = VisitDate(year) }
        } else if from?.year == year {
            setFrom(nil)
        } else {
            let sameMonth = VisitDate(year, from?.month)
            setFrom(allows(sameMonth) ? sameMonth : VisitDate(year))
        }
    }

    mutating func pickMonth(_ month: Int) {
        guard let current else { return }
        let picked = VisitDate(current.year, current.month == month ? nil : month)
        if end == .to { pickedTo = picked } else { setFrom(picked) }
    }

    /// The first tap is the first day, the next one the last; an earlier day starts over.
    mutating func pickDay(_ date: VisitDate) {
        if end == .to, let from, from.day != nil, from.isBefore(date) {
            pickedTo = date
            return
        }
        let keepsEnd = end == .from && pickedTo?.day != nil && pickedTo.map(date.isBefore) == true
        from = date
        if !keepsEnd { pickedTo = nil }
        end = .to
    }

    mutating func clearEnd() {
        pickedTo = nil
        end = .from
    }

    mutating func showDays() {
        guard let from, from.month != nil else { return }
        step = .days
        end = .from
        shown = from.upTo(2)
    }

    mutating func finishDays() {
        step = from?.day == nil ? .months : .done
        pickedTo = to
        end = .from
    }

    mutating func justTheMonth() {
        step = .months
        end = .from
        setFrom(from?.upTo(2))
    }

    mutating func showMonth(by offset: Int) {
        let index = shown.year * 12 + (shown.month ?? 1) - 1 + offset
        let month = VisitDate(index / 12, index % 12 + 1)
        if !today.isBefore(month) { shown = month }
    }

    /// The end stays only while it is after the start, and never more exact than it.
    private mutating func setFrom(_ date: VisitDate?) {
        from = date
        pickedTo = to.flatMap { end in date.map { end.upTo($0.precision) } }
        pickedTo = to
    }
}
