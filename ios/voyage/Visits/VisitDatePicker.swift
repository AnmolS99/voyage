import SwiftUI

/// From and To: a year is enough, then a month, then exact days in a calendar.
struct VisitDatePicker: View {
    @Binding var dates: VisitDates
    @Environment(\.colorScheme) private var colorScheme

    private var isDark: Bool { colorScheme == .dark }
    private var accent: Color { AppColors.postcardAccent(isDarkMode: isDark) }

    var body: some View {
        VStack(spacing: 0) {
            ends
            years
                .padding(.top, 10)
                .folded(dates.step != .months)
                .padding(.horizontal, -VisitForm.inset)
            months
                .padding(.top, 10)
                .folded(!dates.picksMonths)
            links
                .folded(dates.from?.month == nil)
            VisitCalendar(dates: $dates)
                .folded(dates.step != .days)
        }
        .font(.voyageText(15, weight: .medium))
        .monospacedDigit()
    }

    // MARK: - From and To

    private var ends: some View {
        HStack(spacing: 0) {
            endButton(.from, VisitStrings.from, dates.from, placeholder: VisitStrings.pickYear)
                .overlay(alignment: .trailing) { pickArrow(.from) }
            endButton(.to, VisitStrings.to, dates.to,
                      placeholder: dates.step == .days && dates.end == .to ? VisitStrings.lastDay : VisitStrings.optional)
                .disabled(dates.from == nil)
                .opacity(dates.from == nil ? 0.5 : 1)
                .overlay(alignment: .trailing) {
                    if dates.to != nil { clearEndButton.transition(.opacity) } else { pickArrow(.to) }
                }
        }
        .background {
            GeometryReader { proxy in
                RoundedRectangle(cornerRadius: 13, style: .continuous)
                    .fill(AppColors.cardBackground(isDarkMode: isDark))
                    .shadow(color: .black.opacity(isDark ? 0.25 : 0.1), radius: 4, y: 1)
                    .frame(width: proxy.size.width / 2)
                    .offset(x: dates.end == .to ? proxy.size.width / 2 : 0)
            }
            .opacity(dates.step == .done ? 0 : 1)
        }
        .padding(3)
        .background(CountriesDock.subtleFill, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private func endButton(_ end: VisitDates.End, _ name: String, _ date: VisitDate?, placeholder: String) -> some View {
        Button { dates.focus(end) } label: {
            VStack(alignment: .leading, spacing: 1) {
                Text(name)
                    .font(.voyageText(12, weight: .medium))
                    .foregroundStyle(.secondary)
                Text(date?.label() ?? placeholder)
                    .font(.voyageText(15, weight: .semibold))
                    .foregroundStyle(date == nil ? .secondary : .primary)
                    .contentTransition(.opacity)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .padding(.leading, 14)
            .padding(.trailing, 40)
            .frame(maxWidth: .infinity, minHeight: 58, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(dates.end == end ? .isSelected : [])
    }

    /// Points at the choices below: this is a pick, not a text field.
    private func pickArrow(_ end: VisitDates.End) -> some View {
        Image(systemName: "chevron.down")
            .font(.system(size: 12, weight: .bold))
            .foregroundStyle(dates.end == end && dates.step != .done ? AnyShapeStyle(accent) : AnyShapeStyle(.tertiary))
            .frame(width: 44)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }

    private var clearEndButton: some View {
        Button { dates.clearEnd() } label: {
            Image(systemName: "xmark")
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(VisitStrings.removeEnd)
    }

    // MARK: - Years and months

    private var years: some View {
        ScrollViewReader { scroller in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(dates.years, id: \.self) { year in
                        chip(String(year), VisitDate(year)) { dates.pickYear(year) }
                            .id(year)
                    }
                }
            }
            .contentMargins(.horizontal, VisitForm.inset, for: .scrollContent)
            .onAppear { showSelectedYear(scroller) }
            .onChange(of: dates.end) { showSelectedYear(scroller) }
            .onChange(of: dates.step) { showSelectedYear(scroller) }
        }
    }

    private func showSelectedYear(_ scroller: ScrollViewProxy) {
        guard let first = dates.years.first else { return }
        let year = dates.current?.year ?? first
        // After the row has the other end's years. Centered while the form still opens,
        // the first year would end up past the edge.
        Task { scroller.scrollTo(year, anchor: year == first ? .leading : .center) }
    }

    private var months: some View {
        let names = VisitDate.calendar.shortStandaloneMonthSymbols(.autoupdatingCurrent)
        return Grid(horizontalSpacing: 6, verticalSpacing: 6) {
            ForEach([1, 7], id: \.self) { first in
                GridRow {
                    ForEach(first..<first + 6, id: \.self) { month in
                        chip(names[month - 1], VisitDate(dates.current?.year ?? dates.today.year, month), fills: true) {
                            dates.pickMonth(month)
                        }
                    }
                }
            }
        }
    }

    private func chip(_ name: String, _ date: VisitDate, fills: Bool = false, action: @escaping () -> Void) -> some View {
        let mark = dates.mark(date)
        let isAllowed = dates.allows(date)
        return Button(action: action) {
            Text(name)
                .font(.voyageText(fills ? 14 : 15, weight: mark == .selected ? .semibold : .medium))
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .padding(.horizontal, fills ? 2 : 15)
                .frame(maxWidth: fills ? .infinity : nil, minHeight: 44)
                .visitMark(mark, idle: CountriesDock.subtleFill, cornerRadius: 14)
        }
        .buttonStyle(.pressable)
        .disabled(!isAllowed)
        .opacity(isAllowed ? 1 : 0.35)
        .accessibilityAddTraits(mark == .selected ? .isSelected : [])
    }

    // MARK: - Exact days

    private var links: some View {
        HStack {
            switch dates.step {
            case .months: link(VisitStrings.addDays) { dates.showDays() }
            case .days: link(VisitStrings.justMonth) { dates.justTheMonth() }
            case .done: link(VisitStrings.changeDays) { dates.focus(.from) }
            }
            Spacer()
            if dates.step == .days { link(VisitStrings.done) { dates.finishDays() } }
        }
        .padding(.top, 2)
    }

    private func link(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.voyageText(15, weight: .semibold))
                .foregroundStyle(accent)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .transition(.opacity)
    }
}

private struct VisitCalendar: View {
    @Binding var dates: VisitDates

    var body: some View {
        VStack(spacing: 2) {
            HStack {
                arrow("chevron.left", VisitStrings.previousMonth, by: -1)
                Text(dates.shown.label(longMonth: true))
                    .font(.voyageText(15, weight: .semibold))
                    .frame(maxWidth: .infinity)
                arrow("chevron.right", VisitStrings.nextMonth, by: 1)
                    .disabled(!dates.canShowNextMonth)
                    .opacity(dates.canShowNextMonth ? 1 : 0.35)
            }
            Grid(horizontalSpacing: 0, verticalSpacing: 2) {
                GridRow {
                    ForEach(Array(weekdays.enumerated()), id: \.offset) { _, name in
                        Text(name)
                            .font(.voyageText(12, weight: .medium))
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, minHeight: 20)
                    }
                }
                .accessibilityHidden(true)
                // Always six weeks, so the arrows stay put from month to month.
                ForEach(0..<6, id: \.self) { week in
                    GridRow {
                        ForEach(0..<7, id: \.self) { column in cell(week * 7 + column - leadingDays + 1) }
                    }
                }
            }
        }
    }

    private var firstWeekday: Int { Calendar.autoupdatingCurrent.firstWeekday }

    private var weekdays: [String] {
        var calendar = VisitDate.calendar
        calendar.locale = .autoupdatingCurrent
        let names = calendar.veryShortStandaloneWeekdaySymbols
        return Array(names[(firstWeekday - 1)...] + names[..<(firstWeekday - 1)])
    }

    private var firstDay: Date? {
        DailyDate.noon(of: VisitDate(dates.shown.year, dates.shown.month ?? 1, 1).text)
    }

    private var leadingDays: Int {
        firstDay.map { (VisitDate.calendar.component(.weekday, from: $0) - firstWeekday + 7) % 7 } ?? 0
    }

    private var dayCount: Int {
        firstDay.flatMap { VisitDate.calendar.range(of: .day, in: .month, for: $0)?.count } ?? 0
    }

    @ViewBuilder
    private func cell(_ day: Int) -> some View {
        if (1...max(1, dayCount)).contains(day) {
            let date = VisitDate(dates.shown.year, dates.shown.month, day)
            let mark = dates.mark(date)
            Button { dates.pickDay(date) } label: {
                Text("\(day)")
                    .font(.voyageText(14, weight: mark == .selected ? .semibold : .medium))
                    .frame(maxWidth: .infinity, minHeight: 34)
                    .visitMark(mark, idle: .clear, cornerRadius: 12)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.pressable)
            .disabled(!dates.allows(date))
            .opacity(dates.allows(date) ? 1 : 0.35)
            .accessibilityLabel(date.label())
            .accessibilityAddTraits(mark == .selected ? .isSelected : [])
        } else {
            Color.clear.frame(height: 34).accessibilityHidden(true)
        }
    }

    private func arrow(_ symbol: String, _ label: String, by offset: Int) -> some View {
        Button { dates.showMonth(by: offset) } label: {
            Image(systemName: symbol)
                .font(.system(size: 14, weight: .semibold))
                .frame(width: 44, height: 40)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(label)
    }
}

private extension View {
    func visitMark(_ mark: VisitDates.Mark, idle: Color, cornerRadius: CGFloat) -> some View {
        let fill = switch mark {
        case .none: idle
        case .selected: AppColors.buttonColor
        case .between: AppColors.buttonColor.opacity(0.28)
        }
        return foregroundStyle(mark == .selected ? Color.white : Color.primary)
            .background(fill, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
    }
}

private extension Calendar {
    func shortStandaloneMonthSymbols(_ locale: Locale) -> [String] {
        var calendar = self
        calendar.locale = locale
        return calendar.shortStandaloneMonthSymbols
    }
}
