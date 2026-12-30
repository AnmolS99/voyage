import SwiftUI

/// Where the dial is and how it moves: it follows the finger, runs on when it is
/// thrown, and eases to a mark. Android `VisitDialMotion`, with the same tests.
@MainActor @Observable
final class VisitDialMotion {
    /// Points per day when it turns years, months and days.
    static let scales: [Double] = [30 / 365.25, 50 / 30.44, 38]

    /// The day in the middle.
    private(set) var position: Double
    private(set) var scale: Double
    @ObservationIgnored private(set) var isHeld = false
    @ObservationIgnored private var goal: Double
    @ObservationIgnored private var goalScale: Double
    @ObservationIgnored private var settle = 0.13
    @ObservationIgnored private var grabbed = 0.0

    init(day: Int, precision: Int) {
        position = Double(day)
        goal = Double(day)
        goalScale = Self.scales[precision - 1]
        scale = Self.scales[precision - 1]
    }

    /// Marks pass too quickly to count while it zooms.
    var isZooming: Bool { abs(log(goalScale / scale)) > 0.6 }

    func aim(at day: Int, precision: Int, settle: Double = 0.13) {
        goal = Double(day)
        goalScale = Self.scales[precision - 1]
        self.settle = settle
        isHeld = false
    }

    func grab() {
        grabbed = position
        isHeld = true
    }

    /// `distance` counts from where it was grabbed; past the ends it gives less and less.
    func drag(by distance: Double, within bounds: ClosedRange<Int>, width: Double) {
        let day = grabbed - distance / scale
        let inside = min(max(day, Double(bounds.lowerBound)), Double(bounds.upperBound))
        let past = (day - inside) * scale
        position = inside + past * 0.55 * width / (width + 0.55 * abs(past)) / scale
    }

    /// Where it would come to rest, let go at this many points a second.
    func landing(velocity: Double) -> Double {
        position - min(max(velocity, -3000), 3000) * 0.325 / scale
    }

    /// Moves it on by a frame, and tells whether there is more to come.
    func step(_ seconds: Double, reduceMotion: Bool) -> Bool {
        func share(_ time: Double) -> Double { reduceMotion ? 1 : 1 - exp(-seconds / time) }
        if !isHeld { position += (goal - position) * share(settle) }
        scale *= exp(log(goalScale / scale) * share(0.11))
        let isZoomed = abs(log(goalScale / scale)) < 0.002
        if isZoomed { scale = goalScale }
        if isHeld { return !isZoomed }
        let isThere = abs(goal - position) * scale < 0.15
        if isThere { position = goal }
        return !(isThere && isZoomed)
    }
}

/// The timeline a visit's dates are picked on. Android `VisitDial`.
struct VisitDial: View {
    @Binding var dates: VisitDates

    static let height: CGFloat = 104
    private static let lens = CGSize(width: 62, height: 86)

    @State private var motion: VisitDialMotion
    @State private var clock = FrameClock()
    /// Only a turn by hand picks what it passes, not a zoom or a switch of ends.
    @State private var isTurning = false
    @State private var ticks = 0
    @State private var width: CGFloat = 0
    @GestureState private var isTouched = false
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(dates: Binding<VisitDates>) {
        _dates = dates
        let shown = dates.wrappedValue
        _motion = State(initialValue: VisitDialMotion(day: shown.current.firstDay, precision: shown.precision))
    }

    private var isDark: Bool { colorScheme == .dark }

    var body: some View {
        Canvas { context, size in draw(in: context, size: size) }
            .frame(height: Self.height)
            .mask {
                LinearGradient(stops: [
                    .init(color: .clear, location: 0), .init(color: .black, location: 0.16),
                    .init(color: .black, location: 0.84), .init(color: .clear, location: 1),
                ], startPoint: .leading, endPoint: .trailing)
            }
            .contentShape(Rectangle())
            .gesture(turning)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .onChange(of: [dates.end == .to ? 1 : 0, dates.precision]) {
                isTurning = false
                aim(at: dates.current.firstDay)
            }
            .onChange(of: isTouched) { _, isTouched in
                // A gesture the system takes away never ends.
                if !isTouched, motion.isHeld { aim(at: dates.mark(nearest: motion.position)) }
            }
            .onDisappear { clock.stop() }
            .sensoryFeedback(.selection, trigger: ticks)
            .accessibilityElement()
            .accessibilityLabel(dates.end == .from ? VisitStrings.from : VisitStrings.to)
            .accessibilityValue(dates.current.label(longMonth: true))
            .accessibilityAdjustableAction { direction in
                dates.pick(dates.mark(direction == .increment ? 1 : -1, from: dates.current.firstDay))
                aim(at: dates.current.firstDay)
            }
    }

    // MARK: - Turning

    private var turning: some Gesture {
        DragGesture(minimumDistance: 0)
            .updating($isTouched) { _, isTouched, _ in isTouched = true }
            .onChanged { value in
                if !motion.isHeld {
                    motion.grab()
                    isTurning = true
                }
                motion.drag(by: value.translation.width, within: dates.bounds, width: width)
                pickMark()
            }
            .onEnded { value in
                if abs(value.translation.width) < 4 {
                    let tapped = motion.position + (value.location.x - width / 2) / motion.scale
                    aim(at: dates.mark(nearest: tapped), settle: 0.12)
                } else {
                    let velocity = value.velocity.width
                    let isThrown = abs(velocity) > 250
                    let day = motion.landing(velocity: isThrown ? velocity : 0)
                    aim(at: dates.mark(nearest: day), settle: isThrown ? 0.325 : 0.12)
                }
            }
    }

    private func aim(at day: Int, settle: Double = 0.13) {
        motion.aim(at: day, precision: dates.precision, settle: settle)
        clock.run { seconds in
            let moves = motion.step(seconds, reduceMotion: reduceMotion)
            pickMark()
            return moves
        }
    }

    private func pickMark() {
        guard isTurning, !motion.isZooming else { return }
        let mark = dates.mark(nearest: motion.position)
        guard mark != dates.current.firstDay else { return }
        dates.pick(mark)
        ticks += 1
    }

    // MARK: - Drawing

    private func draw(in context: GraphicsContext, size: CGSize) {
        let lens = CGRect(x: (size.width - Self.lens.width) / 2, y: 6, width: Self.lens.width, height: Self.lens.height)
        let shape = Path(roundedRect: lens, cornerRadius: 26, style: .continuous)
        let center = CGPoint(x: size.width / 2, y: 52)

        var around = context
        around.clip(to: shape, options: .inverse)
        drawStrip(in: around, center: center.x, reach: center.x, isMagnified: false)

        var inside = context
        inside.clip(to: shape)
        inside.fill(shape, with: .color(.white.opacity(isDark ? 0.13 : 0.62)))
        inside.fill(shape, with: .radialGradient(
            Gradient(colors: [.clear, isDark ? .white.opacity(0.2) : AppColors.buttonColor.opacity(0.18)]),
            center: CGPoint(x: lens.midX, y: lens.midY), startRadius: 18, endRadius: 52
        ))
        inside.translateBy(x: center.x, y: center.y)
        inside.scaleBy(x: 1.22, y: 1.22)
        inside.translateBy(x: -center.x, y: -center.y)
        drawStrip(in: inside, center: center.x, reach: 60, isMagnified: true)

        if !isDark { context.stroke(shape, with: .color(.black.opacity(0.14)), lineWidth: 2) }
        context.stroke(shape, with: .linearGradient(
            Gradient(stops: [(0.95, 0), (0.18, 0.35), (0.12, 0.65), (0.8, 1)].map {
                .init(color: .white.opacity($0.0), location: $0.1)
            }),
            startPoint: lens.origin, endPoint: CGPoint(x: lens.maxX, y: lens.maxY)
        ), lineWidth: 1.3)
    }

    private func drawStrip(in context: GraphicsContext, center: CGFloat, reach: CGFloat, isMagnified: Bool) {
        let scale = motion.scale
        let first = Int(motion.position - reach / scale) - 40
        let last = Int(motion.position + reach / scale) + 40
        let today = dates.today.firstDay
        let start = VisitDate(VisitDates.firstYear).firstDay
        func x(_ day: Int) -> CGFloat { center + (Double(day) - motion.position) * scale }

        if let to = dates.to, dates.from.firstDay < to.firstDay {
            let left = x(dates.from.firstDay), right = x(to.firstDay)
            context.fill(Path(roundedRect: CGRect(x: left - 3, y: 30, width: right - left + 6, height: 32), cornerRadius: 12),
                         with: .color(AppColors.buttonColor.opacity(isDark ? 0.42 : 0.38)))
        }

        func tick(_ day: Int, height: CGFloat, opacity: Double) {
            guard opacity > 0, day >= start else { return }
            context.fill(Path(roundedRect: CGRect(x: x(day) - 1, y: 46 - height / 2, width: 2, height: height), cornerRadius: 1),
                         with: .color(.primary.opacity(opacity * (day > today ? 0.25 : 1))))
        }
        // Labels fade out at the edge of the lens rather than being cut by it.
        func label(_ text: String, _ day: Int, isAbove: Bool = false, opacity: Double) {
            let distance = abs(x(day) - center)
            let visible = opacity * (isMagnified ? 1 - ease(distance, 8, 22) : ease(distance, 38, 54))
            guard visible > 0, day >= start else { return }
            let baseline: CGFloat = isMagnified ? (isAbove ? 27 : 77) : (isAbove ? 20 : 84)
            let name = Text(text)
                .font(.voyageText(isAbove ? 13 : 14, weight: .semibold))
                .foregroundStyle(Color.primary.opacity(visible * (day > today ? 0.3 : 1)))
            context.draw(name, at: CGPoint(x: x(day), y: baseline - 5), anchor: .center)
        }

        let monthWidth = scale * 30.44, yearWidth = scale * 365.25
        if scale > 2 {
            for day in first...last {
                let number = VisitDate(day: day).day ?? 1
                if number > 1 { tick(day, height: 14, opacity: 0.55 * ease(scale, 4, 14)) }
                label(String(number), day, opacity: 0.85 * ease(scale, 16, 30))
            }
        }
        for year in max(VisitDates.firstYear, VisitDate(day: first).year)...max(VisitDates.firstYear, VisitDate(day: last).year) {
            if monthWidth > 4 {
                for month in 1...12 {
                    let day = VisitDate(year, month).firstDay
                    guard (first...last).contains(day) else { continue }
                    if month > 1 { tick(day, height: scale > 8 ? 24 : 18, opacity: 0.7 * ease(monthWidth, 5, 16)) }
                    let name = Self.months[month - 1]
                    label(name, day, opacity: 0.85 * ease(monthWidth, 24, 42) * (1 - ease(scale, 8, 20)))
                    label(name, day, isAbove: true, opacity: 0.7 * ease(scale, 10, 24))
                }
            }
            let day = VisitDate(year).firstDay
            let isFifth = year % 5 == 0
            tick(day, height: isFifth ? 28 : 20, opacity: isFifth ? 0.9 : 0.6)
            label(String(year), day, opacity: isFifth || isMagnified ? 0.85 * (1 - ease(yearWidth, 168, 360)) : 0)
            label(String(year), day, isAbove: true, opacity: 0.7 * ease(monthWidth, 20, 40) * (1 - ease(scale, 8, 16)))
        }

        for end in [dates.from, dates.to].compactMap({ $0?.firstDay }) {
            context.fill(Path(roundedRect: CGRect(x: x(end) - 2.5, y: 30, width: 5, height: 32), cornerRadius: 2.5),
                         with: .color(AppColors.postcardAccent(isDarkMode: isDark)))
        }
    }

    private func ease(_ value: Double, _ from: Double, _ to: Double) -> Double {
        min(max((value - from) / (to - from), 0), 1)
    }

    private static let months: [String] = {
        var calendar = VisitDate.calendar
        calendar.locale = .autoupdatingCurrent
        return calendar.shortStandaloneMonthSymbols
    }()
}
