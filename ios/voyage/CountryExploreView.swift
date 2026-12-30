import SwiftUI

struct CountryHighlights: Codable {
    let cities: [String]
    let attractions: [String]
}

class CountryHighlightsParser {
    static func loadHighlights() -> [String: CountryHighlights] {
        guard let url = Bundle.main.url(forResource: "country_highlights", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let highlights = try? JSONDecoder().decode([String: CountryHighlights].self, from: data) else {
            print("Failed to load country highlights")
            return [:]
        }
        return highlights
    }
}

/// Painted header art for the Explore sheet, one day (light mode) and one night
/// (dark mode) image per country, made by `scripts/journey_art.py` and bundled
/// from `shared/data/journey/` as `<ISO>_day.webp` / `<ISO>_night.webp`.
/// Countries without art yet keep the plain header.
enum JourneyArt {
    /// The banner's shape: the Journey design's 390 x 240 pt header.
    static let aspectRatio: CGFloat = 390.0 / 240.0

    private static var cache: [String: UIImage] = [:]

    static func image(for countryCode: String, isDarkMode: Bool) -> UIImage? {
        let name = "\(countryCode)_\(isDarkMode ? "night" : "day")"
        if let cached = cache[name] { return cached }
        guard let url = Bundle.main.url(forResource: name, withExtension: "webp", subdirectory: "journey"),
              let image = UIImage(contentsOfFile: url.path) else { return nil }
        cache[name] = image
        return image
    }

    /// What each painting shows, keyed by ISO code (`journey/places.json`,
    /// written by `journey_art.py export`).
    private static let places: [String: String] = {
        guard let url = Bundle.main.url(forResource: "places", withExtension: "json", subdirectory: "journey"),
              let data = try? Data(contentsOf: url),
              let places = try? JSONDecoder().decode([String: String].self, from: data) else { return [:] }
        return places
    }()

    static let codes = places.keys.sorted()

    static func place(for countryCode: String) -> String? {
        places[countryCode]
    }
}

struct CountryExploreView: View {
    let globeState: GlobeState
    let countryName: String
    @Environment(\.dismiss) private var dismiss
    @State private var visitDraft: VisitDraft?
    @State private var openVisit: (id: String, photo: Int)?
    @State private var visitFrames = VisitCardFrames()

    private var country: GeoJSONCountry? {
        CountryDataCache.shared.countryNamed(countryName)
    }

    /// Nil once it is deleted from its own page.
    private var openedVisit: Visit? {
        globeState.visits(in: countryName).first { $0.id == openVisit?.id }
    }

    private var highlights: CountryHighlights? {
        guard let code = country?.flagCode else { return nil }
        return CountryDataCache.shared.countryHighlights[code]
    }

    private var journeyArt: UIImage? {
        guard let code = country?.flagCode else { return nil }
        return JourneyArt.image(for: code, isDarkMode: globeState.isDarkMode)
    }

    var body: some View {
        let art = journeyArt
        NavigationStack {
            ScrollView {
                VStack(spacing: 0) {
                    if let art {
                        JourneyHeader(
                            image: art,
                            flag: globeState.flagForCountry(countryName),
                            countryName: countryName,
                            place: country?.flagCode.flatMap(JourneyArt.place(for:)),
                            isDarkMode: globeState.isDarkMode
                        )
                    }

                    VStack(spacing: 24) {
                        // Without art, the plain header: name, capital and a flag card.
                        // With it, the name and flag sit on the art, and the capitals
                        // are marked in Top Cities.
                        if art == nil {
                            Text(countryName)
                                .font(.voyageDisplay(32))
                                .foregroundColor(AppColors.textPrimary(isDarkMode: globeState.isDarkMode))

                            if let capitals = country?.capitalsLine {
                                Text(capitals)
                                    .font(.voyageText(18, weight: .medium))
                                    .foregroundColor(AppColors.textSecondary(isDarkMode: globeState.isDarkMode))
                            }

                            Text(globeState.flagForCountry(countryName))
                                .font(.system(size: 80))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 20)
                                .background(
                                    RoundedRectangle(cornerRadius: 16)
                                        .fill(AppColors.cardBackground(isDarkMode: globeState.isDarkMode))
                                )
                        }

                        VisitsSection(
                            visits: globeState.visits(in: countryName),
                            countryName: countryName,
                            isDarkMode: globeState.isDarkMode,
                            frames: visitFrames,
                            openID: openedVisit?.id,
                            onAdd: { visitDraft = VisitDraft(country: countryName) },
                            onOpen: { openVisit = ($0.id, $1) }
                        )

                        if let highlights = highlights {
                            ChecklistSection(
                                title: "Top Cities",
                                icon: "building.2.fill",
                                items: highlights.cities,
                                checkedItems: globeState.checkedCitiesForCountry(countryName),
                                isDarkMode: globeState.isDarkMode,
                                capitalNames: country?.capitalNames ?? [],
                                onToggle: { globeState.toggleCheckedCity($0, for: countryName) }
                            )

                            ChecklistSection(
                                title: "Top Attractions",
                                icon: "star.fill",
                                items: highlights.attractions,
                                checkedItems: globeState.checkedAttractionsForCountry(countryName),
                                isDarkMode: globeState.isDarkMode,
                                onToggle: { globeState.toggleCheckedAttraction($0, for: countryName) }
                            )
                        }
                    }
                    .padding(.horizontal, VisitsSection.pageInset)
                    .padding(.vertical, 16)
                }
            }
            // The art runs to the sheet's top edge, under the close button.
            .ignoresSafeArea(.container, edges: art == nil ? [] : .top)
            .toolbarBackground(art == nil ? .automatic : .hidden, for: .navigationBar)
            .hidingTopScrollEdgeEffect(art != nil)
            .background(AppColors.pageBackground(isDarkMode: globeState.isDarkMode))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                CloseToolbarItem(isDarkMode: globeState.isDarkMode, placement: .topBarTrailing) { dismiss() }
            }
        }
        .overlay {
            if let visit = openedVisit {
                VisitDetailView(
                    visit: visit, photo: openVisit?.photo ?? 0, countryName: countryName, frames: visitFrames,
                    onEdit: { visitDraft = VisitDraft(visit) },
                    onClosed: { self.openVisit = nil }
                )
                .id(visit.id)
            }
        }
        .interactiveDismissDisabled(openedVisit != nil)
        .preferredColorScheme(globeState.colorScheme)
        .sheet(item: $visitDraft) { draft in
            VisitEditorView(globeState: globeState, draft: draft)
        }
    }
}

/// The Journey design's header: the country's painted art full-bleed, with its
/// flag and name over the top-left, which the art keeps as calm sky.
/// How the Journey header sets a country's name beside its flag — Android
/// `JourneyTitle`, same sizes and same rule. One line at 40 pt, shrunk to fit
/// down to 30 pt; a name still too long for that ("Democratic Republic of the
/// Congo") goes on two lines at 30 pt, broken where the two come out most even,
/// and shrunk only if its wider line still doesn't fit. Two lines at 30 pt stay
/// in the art's top third, which every painting keeps as open sky.
enum JourneyTitle {
    static let fullSize: CGFloat = 40
    static let smallestSingleLine: CGFloat = 30
    static let twoLineSize: CGFloat = 30

    struct Fit: Equatable {
        let size: CGFloat
        let lines: [String]
    }

    /// The size and lines for `name` in `width`, where `widthAtFullSize` is how
    /// wide a piece of it is set at `fullSize`. Sizes are floored to half points
    /// so measuring and drawing never disagree by a fraction.
    static func fit(_ name: String, in width: CGFloat, widthAtFullSize: (String) -> CGFloat) -> Fit {
        let oneLine = floorToHalf(min(fullSize, fullSize * width / widthAtFullSize(name)))
        let words = name.split(separator: " ").map(String.init)
        if oneLine >= smallestSingleLine || words.count < 2 {
            return Fit(size: oneLine, lines: [name])
        }
        let splits = (1..<words.count).map { i -> (first: String, second: String, wider: CGFloat) in
            let first = words[..<i].joined(separator: " ")
            let second = words[i...].joined(separator: " ")
            return (first, second, max(widthAtFullSize(first), widthAtFullSize(second)))
        }
        let best = splits.min { $0.wider < $1.wider }!
        return Fit(
            size: floorToHalf(min(twoLineSize, fullSize * width / best.wider)),
            lines: [best.first, best.second]
        )
    }

    private static func floorToHalf(_ size: CGFloat) -> CGFloat {
        (size * 2).rounded(.down) / 2
    }

    static func widthAtFullSize(_ text: String) -> CGFloat {
        guard let font = UIFont(name: AppFonts.displayName(for: .medium), size: fullSize) else { return 0 }
        return ceil((text as NSString).size(withAttributes: [.font: font]).width)
    }

    static func flagWidth(_ flag: String) -> CGFloat {
        ceil((flag as NSString).size(withAttributes: [.font: UIFont.systemFont(ofSize: fullSize)]).width)
    }
}

struct JourneyHeader: View {
    let image: UIImage
    let flag: String
    let countryName: String
    let place: String?
    let isDarkMode: Bool

    private static let titleLeading: CGFloat = 20
    private static let titleTrailing: CGFloat = 72 // clear of the close button
    private static let flagGap: CGFloat = 12

    var body: some View {
        Image(uiImage: image)
            .resizable()
            .aspectRatio(JourneyArt.aspectRatio, contentMode: .fill)
            .frame(maxWidth: .infinity)
            .clipped()
            .overlay(alignment: .bottom) {
                // Dissolves the art into the page instead of ending it on a hard edge.
                let page = AppColors.pageBackground(isDarkMode: isDarkMode)
                LinearGradient(
                    stops: [
                        .init(color: page.opacity(0), location: 0),
                        .init(color: page.opacity(0.55), location: 0.55),
                        .init(color: page, location: 1),
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: 56)
            }
            .overlay(alignment: .topLeading) {
                GeometryReader { proxy in
                    let flagWidth = JourneyTitle.flagWidth(flag)
                    let title = JourneyTitle.fit(
                        countryName,
                        in: proxy.size.width - Self.titleLeading - Self.titleTrailing - flagWidth - Self.flagGap,
                        widthAtFullSize: JourneyTitle.widthAtFullSize
                    )
                    HStack(spacing: Self.flagGap) {
                        Text(flag)
                            .font(.system(size: JourneyTitle.fullSize))
                        Text(title.lines.joined(separator: "\n"))
                            .font(.voyageDisplay(title.size, weight: .medium))
                            .foregroundColor(AppColors.textPrimary(isDarkMode: isDarkMode))
                            .lineLimit(title.lines.count)
                            // Only a guard against rounding: `fit` already sized it.
                            .minimumScaleFactor(0.9)
                            .fixedSize(horizontal: false, vertical: true)
                            .centredOnDisplayCapitals(lines: title.lines.count)
                            .accessibilityLabel(countryName)
                    }
                    .padding(.leading, Self.titleLeading)
                    .padding(.trailing, Self.titleTrailing)
                    .padding(.top, 14)
                    .accessibilityElement(children: .combine)
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if let place {
                    JourneyPlaceButton(place: place)
                        .padding(.horizontal, 12) // clear of both edges when the name is long
                        .padding(.bottom, 24) // above the fade
                }
            }
    }
}

/// A small pin over the Journey art that opens into the name of the place the
/// painting shows, and closes again on a second tap. Kept faint so the art
/// stays the subject.
struct JourneyPlaceButton: View {
    let place: String
    @State private var isOpen = false

    var body: some View {
        Button {
            withAnimation(.spring(response: 0.35, dampingFraction: 0.85)) { isOpen.toggle() }
        } label: {
            HStack(spacing: 5) {
                Image(systemName: "mappin")
                    .font(.system(size: 11, weight: .semibold))
                if isOpen {
                    BackAndForthText(text: place)
                        .font(.voyageText(12, weight: .medium))
                        .transition(.opacity)
                }
            }
            .foregroundColor(AppColors.journeyChipContent)
            .frame(minWidth: 26, minHeight: 26)
            .padding(.horizontal, isOpen ? 10 : 0)
            .background(Capsule().fill(AppColors.journeyChipBackground))
            // The name fades out where it stood while the pill shrinks around
            // it; without the clip it hangs outside the pill mid-animation.
            .clipShape(Capsule())
            .contentShape(Capsule().inset(by: -9)) // a full-size target around the small pin
        }
        .buttonStyle(.pressable)
        .accessibilityLabel("About this place")
        .accessibilityValue(place)
    }
}

/// A line of text that, when too long for the room it has, scrolls to its end
/// and back again, pausing at each, so all of it can be read — "The Bahrain
/// World Trade Center and Financial Harbour, Manama" in the Journey place pill.
/// Android `BackAndForthText`, same pace and pauses. Under Reduce Motion it
/// stays still and truncates.
struct BackAndForthText: View {
    let text: String

    /// Scrolling pace, in points per second.
    static let speed: CGFloat = 30
    /// The pause at each end, in seconds.
    static let pause: Double = 1.5

    @State private var fullWidth: CGFloat = 0
    @State private var visibleWidth: CGFloat = 0
    @State private var offset: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var overflow: CGFloat { reduceMotion ? 0 : max(0, (fullWidth - visibleWidth).rounded()) }

    var body: some View {
        // The truncating copy sizes the window, and is what shows under Reduce
        // Motion; otherwise the full-length copy shows through it.
        Text(text)
            .lineLimit(1)
            .opacity(reduceMotion ? 1 : 0)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { visibleWidth = $0 }
            .overlay(alignment: .leading) {
                Text(text)
                    .lineLimit(1)
                    .fixedSize()
                    .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { fullWidth = $0 }
                    .offset(x: offset)
                    .opacity(reduceMotion ? 0 : 1)
            }
            .clipped()
            .task(id: overflow) {
                offset = 0
                guard overflow > 0 else { return }
                let travel = Double(overflow / Self.speed)
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(Self.pause))
                    guard !Task.isCancelled else { return }
                    withAnimation(.linear(duration: travel)) { offset = -overflow }
                    try? await Task.sleep(for: .seconds(travel + Self.pause))
                    guard !Task.isCancelled else { return }
                    withAnimation(.linear(duration: travel)) { offset = 0 }
                    try? await Task.sleep(for: .seconds(travel))
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(text)
    }
}

private extension View {
    /// iOS 26 blurs and fades whatever scrolls under the toolbar, which washes
    /// out the title laid over the Journey art.
    @ViewBuilder
    func hidingTopScrollEdgeEffect(_ hidden: Bool) -> some View {
        if #available(iOS 26, *) {
            scrollEdgeEffectHidden(hidden, for: .top)
        } else {
            self
        }
    }
}

struct ExploreSectionHeader: View {
    let title: String
    let icon: String
    let isDarkMode: Bool

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: icon)
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(AppColors.buttonColor)
            Text(title)
                .font(.voyageDisplay(20))
                .foregroundColor(AppColors.textPrimary(isDarkMode: isDarkMode))
                .centredOnDisplayCapitals()
        }
    }
}

extension View {
    func exploreCard(isDarkMode: Bool) -> some View {
        background(
            RoundedRectangle(cornerRadius: 12)
                .fill(AppColors.cardBackground(isDarkMode: isDarkMode))
                .shadow(color: .black.opacity(isDarkMode ? 0.2 : 0.06), radius: 8, y: 2)
        )
    }
}

struct ChecklistSection: View {
    let title: String
    let icon: String
    let items: [String]
    let checkedItems: Set<String>
    let isDarkMode: Bool
    /// Badged in the list — every capital, for a country with several.
    var capitalNames: [String] = []
    let onToggle: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ExploreSectionHeader(title: title, icon: icon, isDarkMode: isDarkMode)

            VStack(spacing: 0) {
                ForEach(Array(items.enumerated()), id: \.element) { index, item in
                    Button(action: {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.7)) {
                            onToggle(item)
                        }
                    }) {
                        HStack(spacing: 12) {
                            Image(systemName: checkedItems.contains(item) ? "checkmark.circle.fill" : "circle")
                                .font(.system(size: 22))
                                .foregroundColor(checkedItems.contains(item) ?
                                    AppColors.buttonVisited :
                                    AppColors.textMuted(isDarkMode: isDarkMode))

                            Text(item)
                                .font(.voyageText(16, weight: .medium))
                                .foregroundColor(AppColors.textPrimary(isDarkMode: isDarkMode))

                            if capitalNames.contains(item) {
                                Image(systemName: "building.columns.fill")
                                    .font(.system(size: 13))
                                    .foregroundColor(AppColors.buttonColor)
                            }

                            Spacer()
                        }
                        .padding(.vertical, 12)
                        .padding(.horizontal, 16)
                    }
                    .buttonStyle(.pressable)

                    if index < items.count - 1 {
                        Divider()
                            .padding(.leading, 50)
                    }
                }
            }
            .exploreCard(isDarkMode: isDarkMode)
        }
    }
}
