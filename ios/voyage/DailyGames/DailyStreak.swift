import Foundation

/// One game's streak, pinned by `shared/fixtures/daily/streaks.json`: only solved
/// days count.
struct DailyStreak: Equatable, Sendable {
    let current: Int
    let best: Int

    static let none = DailyStreak(current: 0, best: 0)

    /// `days` maps each day the game was finished to whether it was solved. The
    /// current streak ends today, or yesterday while today is still unplayed, so a
    /// puzzle failed today ends it. Days after today are ignored.
    static func of(days: [String: Bool], today: String) -> DailyStreak {
        guard let todayNumber = DailyDate.dayNumber(today) else { return .none }
        let numbers = Set(days.filter(\.value).keys.compactMap(DailyDate.dayNumber).filter { $0 <= todayNumber })

        var best = 0
        for day in numbers where !numbers.contains(day - 1) {
            var length = 1
            while numbers.contains(day + length) { length += 1 }
            best = max(best, length)
        }

        var end = days[today] == nil ? todayNumber - 1 : todayNumber
        var current = 0
        while numbers.contains(end) {
            current += 1
            end -= 1
        }
        return DailyStreak(current: current, best: best)
    }
}
