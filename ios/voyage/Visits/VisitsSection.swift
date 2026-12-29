import SwiftUI

enum VisitStrings {
    static let promptAction = "Add"

    /// The question with the country in it, then without for a name too long for the strip.
    static func prompts(for country: String) -> [String] {
        ["When were you in \(withArticle(country))?", "When were you there?"]
    }

    static func withArticle(_ country: String) -> String {
        if country.hasPrefix("The ") { return "the " + country.dropFirst(4) }
        return namesWithArticle.contains(country) ? "the \(country)" : country
    }

    private static let namesWithArticle: Set = [
        "Central African Republic", "Comoros", "Democratic Republic of the Congo",
        "Dominican Republic", "Falkland Islands", "Faroe Islands",
        "French Southern and Antarctic Lands", "Gambia", "Maldives",
        "Marshall Islands", "Netherlands", "Philippines",
        "Republic of the Congo", "Solomon Islands", "United Arab Emirates",
        "United Kingdom", "United States of America",
    ]

    static let saved = "Visit saved"
    static let section = "Your visits"
    static let add = "Add a visit"
    static let edit = "Edit visit"
    static let editAction = "Edit"
    static let from = "From"
    static let to = "To"
    static let optional = "Optional"
    static let yearIsEnough = "The year is enough"
    static let removeEnd = "Remove the end date"
    static let precisions = ["Year", "Month", "Day"]
    static let addMemories = "Add photos and a title"
    static let memories = "Photos and title"
    static let title = "Name this trip"
    static let note = "What do you remember?"
    static let addPhotos = "Add photos"
    static let removePhoto = "Remove photo"
    static let cover = "Cover"
    static let coverPhoto = "Cover photo"
    static let makeCover = "Make this the cover"
    static let photoFailed = "Some photos couldn't be added."
    static let photosElsewhere = "Photos not on this device"
    static let nothingYet = "Tap Edit to add photos or what you remember."
    static let save = "Save visit"
    static let delete = "Delete visit"
    static let deleteTitle = "Delete this visit?"
    static let deleteMessage = "Its description and photos will be deleted too."
    static let deleteConfirm = "Delete"

    static func length(_ length: VisitLength) -> (count: Int, unit: String) {
        switch length {
        case .days(let count): (count, "days")
        case .months(let count): (count, "months")
        }
    }
}

/// Where each card is on screen, for the page that grows out of it. Not
/// observed: it changes with every frame of a scroll.
final class VisitCardFrames {
    var byID: [String: CGRect] = [:]
}

/// The country's visits as posters, newest first, under the Journey header.
/// Android `VisitsSection`.
struct VisitsSection: View {
    let visits: [Visit]
    let countryName: String
    let isDarkMode: Bool
    let frames: VisitCardFrames
    /// The visit open on top, whose card is away.
    let openID: String?
    let onAdd: () -> Void
    let onOpen: (Visit, _ photo: Int) -> Void

    static let pageInset: CGFloat = 20
    private static let row = "visits"

    @State private var width: CGFloat = 0
    @State private var onShow = 0
    @State private var ambience: Color?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var visitOnShow: Visit? { visits.isEmpty ? nil : visits[min(onShow, visits.count - 1)] }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            header
            if visits.isEmpty {
                empty
            } else if visits.count == 1 {
                card(visits[0])
            } else {
                carousel
            }
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .background { glow }
        .task(id: [visitOnShow?.id, visitOnShow?.photos.first, "\(isDarkMode)"]) {
            let color = await VisitAmbience.color(for: visitOnShow, in: countryName, isDarkMode: isDarkMode)
            withAnimation(ambience == nil ? nil : .easeInOut(duration: 0.6)) { ambience = color }
        }
    }

    private var header: some View {
        HStack {
            Text(VisitStrings.section)
                .font(.voyageDisplay(26))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                .accessibilityAddTraits(.isHeader)
            Spacer()
            Button(action: onAdd) {
                Image(systemName: "plus")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                    .frame(width: 44, height: 44)
                    .floatingGlass(in: Circle(), isInteractive: true)
                    .contentShape(Circle())
            }
            .buttonStyle(.pressable)
            .accessibilityLabel(VisitStrings.add)
        }
    }

    /// The light the poster on show throws on the page.
    private var glow: some View {
        let strength = VisitAmbience.strength(isDarkMode: isDarkMode)
        return EllipticalGradient(
            colors: [(ambience ?? .clear).opacity(strength), (ambience ?? .clear).opacity(0)],
            center: .center, startRadiusFraction: 0, endRadiusFraction: 0.5
        )
        // Wider than the page, so that it fades out only above and below.
        .padding(.horizontal, -140)
        .padding(.bottom, -40)
        .allowsHitTesting(false)
    }

    private var carousel: some View {
        let step = VisitCardLayout.size.width + VisitCardLayout.spacing
        let end = CGFloat(visits.count) * step - VisitCardLayout.spacing - width
        return ScrollViewReader { scroll in
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: VisitCardLayout.spacing) {
                    ForEach(visits) { visit in
                        card(visit)
                            .frame(width: VisitCardLayout.size.width)
                            .visualEffect { [reduceMotion] content, proxy in
                                let distance = reduceMotion ? 0 : proxy.visitDistance(in: Self.row)
                                return content.scaleEffect(VisitCardLayout.scale(distance: distance), anchor: .leading)
                            }
                    }
                }
                .frame(height: VisitCardLayout.size.height)
                .scrollTargetLayout()
                .onGeometryChange(for: Int.self) { proxy in
                    let scrolled = Self.pageInset - proxy.frame(in: .named(Self.row)).minX
                    return VisitCardLayout.onShow(scrolled: scrolled, count: visits.count, end: end)
                } action: { onShow = $0 }
            }
            .contentMargins(.horizontal, Self.pageInset, for: .scrollContent)
            .scrollTargetBehavior(.viewAligned)
            .scrollClipDisabled()
            .coordinateSpace(.named(Self.row))
            .environment(\.visitRow, Self.row)
            .padding(.horizontal, -Self.pageInset)
            // Added or moved, the most recent visit is the one to see.
            .onChange(of: visits.map(\.id)) { _, ids in
                withAnimation(reduceMotion ? nil : .smooth(duration: 0.35)) { scroll.scrollTo(ids.first, anchor: .leading) }
            }
        }
    }

    private func card(_ visit: Visit) -> some View {
        VisitCard(visit: visit, countryName: countryName) { onOpen(visit, $0) }
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { frames.byID[visit.id] = $0 }
            .opacity(openID == visit.id ? 0 : 1)
    }

    private var empty: some View {
        VisitPainting(countryName: countryName)
            .overlay {
                LinearGradient(colors: [.clear, AppColors.postcardShade.opacity(0.72)],
                               startPoint: UnitPoint(x: 0.5, y: 0.2), endPoint: .bottom)
            }
            .overlay(alignment: .bottom) {
                HStack(alignment: .bottom, spacing: 12) {
                    Text(VisitStrings.prompts(for: countryName)[0])
                        .font(.voyageDisplay(25))
                        .foregroundStyle(.white)
                        .lineLimit(3)
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Button(action: onAdd) {
                        Text(VisitStrings.promptAction)
                            .font(.voyageText(16, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 18)
                            .frame(height: 44)
                            .background(AppColors.buttonColor.gradient, in: Capsule())
                    }
                    .buttonStyle(.pressable)
                    .accessibilityLabel(VisitStrings.add)
                }
                .padding(18)
            }
            .frame(height: 210)
            .clipShape(RoundedRectangle(cornerRadius: VisitCardLayout.cornerRadius, style: .continuous))
    }
}

private struct VisitCard: View {
    let visit: Visit
    let countryName: String
    let onOpen: (_ photo: Int) -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: VisitCardLayout.cornerRadius, style: .continuous)
        Button { onOpen(0) } label: {
            GeometryReader { proxy in
                VisitPoster(visit: visit, countryName: countryName, photos: visit.photosHere, size: proxy.size,
                            onTapPhoto: onOpen)
            }
            .frame(height: VisitCardLayout.size.height)
            .clipShape(shape)
            .background(shape.fill(AppColors.postcardShade).shadow(color: .black.opacity(0.24), radius: 14, y: 12))
        }
        .buttonStyle(.pressable)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(visit.name(in: countryName)), \(visit.period)")
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { onOpen(0) }
    }
}
