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
    static let see = "See it"
    static let section = "Your visits"
    static let add = "Add a visit"
    static let edit = "Edit visit"
    static let from = "From"
    static let to = "To"
    static let pickYear = "Pick a year"
    static let optional = "Optional"
    static let lastDay = "Last day"
    static let removeEnd = "Remove the end date"
    static let addDays = "Add exact days"
    static let changeDays = "Change days"
    static let justMonth = "Just the month"
    static let done = "Done"
    static let previousMonth = "Previous month"
    static let nextMonth = "Next month"
    static let title = "Title (optional)"
    static let note = "Description (optional)"
    static let addPhotos = "Add photos"
    static let removePhoto = "Remove photo"
    static let cover = "Cover"
    static let coverPhoto = "Cover photo"
    static let makeCover = "Make this the cover"
    static let photoFailed = "Some photos couldn't be added."
    static let photosElsewhere = "Photos not on this device"
    static let save = "Save visit"
    static let delete = "Delete visit"
    static let deleteTitle = "Delete this visit?"
    static let deleteMessage = "Its description and photos will be deleted too."
    static let deleteConfirm = "Delete"
}

/// Where each card is on screen, for the page that grows out of it. Not
/// observed: it changes with every frame of a scroll.
final class VisitCardFrames {
    var byID: [String: CGRect] = [:]
}

/// How a visit's photos share its card: the cover on top, the rest below it.
/// Android `VisitCardLayout`.
enum VisitCardLayout {
    static let size = CGSize(width: 286, height: 352)
    static let cornerRadius: CGFloat = 22
    static let gap: CGFloat = 3

    static func slots(_ count: Int) -> [CGRect] {
        let width = size.width
        guard count > 1 else { return [CGRect(origin: .zero, size: size)] }
        let cover: CGFloat = count == 2 ? 212 : 232
        let below = CGFloat(count - 1)
        let tile = CGSize(width: (width - gap * (below - 1)) / below, height: size.height - cover - gap)
        return [CGRect(x: 0, y: 0, width: width, height: cover)]
            + (0..<count - 1).map { CGRect(origin: CGPoint(x: CGFloat($0) * (tile.width + gap), y: cover + gap), size: tile) }
    }

    /// The photos' own area between the card (0) and the pager (1).
    static func area(pager: CGSize, progress: CGFloat) -> CGSize {
        CGSize(width: size.width + (pager.width - size.width) * progress,
               height: size.height + (pager.height - size.height) * progress)
    }

    /// A slot while the card's photos stretch to `pager` as the visit opens.
    static func stretched(_ slot: CGRect, pager: CGSize, progress: CGFloat) -> CGRect {
        let area = area(pager: pager, progress: progress)
        return slot.applying(CGAffineTransform(scaleX: area.width / size.width, y: area.height / size.height))
    }

    /// A photo between the card (0) and the pager (1). The one on show grows over
    /// the others, which take their places beside it only once it hides them.
    static func photo(_ index: Int, of count: Int, position: CGFloat, pager: CGSize, progress: CGFloat) -> CGRect {
        let slot = slots(count)[index]
        let page = CGRect(origin: CGPoint(x: (CGFloat(index) - position) * (pager.width + gap), y: 0), size: pager)
        if index == Int(position.rounded()) {
            func between(_ from: CGFloat, _ to: CGFloat) -> CGFloat { from + (to - from) * progress }
            return CGRect(x: between(slot.minX, page.minX), y: between(slot.minY, page.minY),
                          width: between(slot.width, page.width), height: between(slot.height, page.height))
        }
        return progress >= 0.99 ? page : stretched(slot, pager: pager, progress: progress)
    }
}

/// The country's visits, newest first, under the Journey header.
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

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ExploreSectionHeader(title: VisitStrings.section, icon: "suitcase.fill", isDarkMode: isDarkMode)
            if visits.isEmpty {
                addTile.frame(height: 96)
            } else {
                carousel
            }
        }
    }

    private var carousel: some View {
        ScrollViewReader { scroll in
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 12) {
                    ForEach(visits) { visit in
                        VisitCard(visit: visit, countryName: countryName) { onOpen(visit, $0) }
                            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { frames.byID[visit.id] = $0 }
                            .opacity(openID == visit.id ? 0 : 1)
                    }
                    addTile.frame(width: 116)
                }
                .frame(height: VisitCardLayout.size.height)
                .scrollTargetLayout()
            }
            .contentMargins(.horizontal, Self.pageInset, for: .scrollContent)
            .scrollTargetBehavior(.viewAligned)
            .scrollClipDisabled()
            .padding(.horizontal, -Self.pageInset)
            // Added or moved, the most recent visit is the one to see.
            .onChange(of: visits.map(\.id)) { _, ids in
                withAnimation(reduceMotion ? nil : .smooth(duration: 0.35)) { scroll.scrollTo(ids.first, anchor: .leading) }
            }
        }
    }

    private var addTile: some View {
        Button(action: onAdd) {
            VStack(spacing: 8) {
                Image(systemName: "plus")
                    .font(.system(size: 22, weight: .medium))
                Text(VisitStrings.add)
                    .font(.voyageText(15, weight: .semibold))
            }
            .foregroundStyle(AppColors.postcardAccent(isDarkMode: isDarkMode))
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background {
                RoundedRectangle(cornerRadius: VisitCardLayout.cornerRadius, style: .continuous)
                    .strokeBorder(AppColors.textMuted(isDarkMode: isDarkMode).opacity(0.6),
                                  style: StrokeStyle(lineWidth: 1.5, dash: [5, 5]))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
    }
}

private struct VisitCard: View {
    let visit: Visit
    let countryName: String
    let onOpen: (_ photo: Int) -> Void

    var body: some View {
        let photos = visit.photosHere
        let slots = VisitCardLayout.slots(photos.count)
        Button { onOpen(0) } label: {
            ZStack(alignment: .topLeading) {
                if photos.isEmpty { VisitPainting(countryName: countryName) }
                ForEach(Array(photos.enumerated()), id: \.element) { index, name in
                    VisitPhoto(name: name)
                        .frame(width: slots[index].width, height: slots[index].height)
                        .overlay {
                            // The cover opens with the card itself.
                            if index > 0 { Color.clear.contentShape(Rectangle()).onTapGesture { onOpen(index) } }
                        }
                        .offset(x: slots[index].minX, y: slots[index].minY)
                }
                VisitCaption(visit: visit, countryName: countryName)
                    .frame(width: slots[0].width, height: slots[0].height)
            }
            .frame(width: VisitCardLayout.size.width, height: VisitCardLayout.size.height, alignment: .topLeading)
            .clipShape(RoundedRectangle(cornerRadius: VisitCardLayout.cornerRadius, style: .continuous))
        }
        .buttonStyle(.pressable)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(visit.name(in: countryName)), \(visit.period)")
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { onOpen(0) }
    }
}

/// The title and dates over the bottom of the cover.
struct VisitCaption: View {
    let visit: Visit
    let countryName: String

    var body: some View {
        LinearGradient(
            stops: [(0, 0.38), (0.62, 0.74), (0.84, 1)].map {
                .init(color: AppColors.postcardShade.opacity($0.0), location: $0.1)
            },
            startPoint: .top, endPoint: .bottom
        )
        .overlay(alignment: .bottomLeading) {
            VStack(alignment: .leading, spacing: 3) {
                Text(visit.name(in: countryName))
                    .font(.voyageDisplay(22))
                    .lineLimit(2)
                Text(visit.cardLine)
                    .font(.voyageText(14, weight: .medium))
                    .opacity(0.92)
            }
            .foregroundStyle(.white)
            .multilineTextAlignment(.leading)
            .padding(.horizontal, 16)
            .padding(.bottom, 14)
        }
        .allowsHitTesting(false)
    }
}

/// The country's painting stands in for the cover of a visit without photos, by
/// night when the header above shows the day.
struct VisitPainting: View {
    let countryName: String
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        AppColors.track(isDarkMode: colorScheme == .dark)
            .overlay {
                if let code = CountryDataCache.shared.countryNamed(countryName)?.flagCode,
                   let art = JourneyArt.image(for: code, isDarkMode: colorScheme != .dark) {
                    Image(uiImage: art)
                        .resizable()
                        .scaledToFill()
                }
            }
            .clipped()
    }
}

extension Visit {
    /// Only the names sync, so some of the photos may be on another device.
    var photosHere: [String] { photos.filter(VisitPhotos.shared.exists) }

    func name(in country: String) -> String { title.isEmpty ? country : title }

    var cardLine: String {
        photosHere.isEmpty && !photos.isEmpty ? "\(period) · \(VisitStrings.photosElsewhere)" : period
    }
}

/// One photo, filling the size it is given.
struct VisitPhoto: View {
    let name: String
    @State private var image: UIImage?
    @Environment(\.colorScheme) private var colorScheme

    init(name: String) {
        self.name = name
        _image = State(initialValue: VisitPhotos.shared.cached(name))
    }

    var body: some View {
        AppColors.track(isDarkMode: colorScheme == .dark)
            .overlay {
                if let image {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                        .transition(.opacity)
                }
            }
            .clipped()
            .task(id: name) {
                let loaded = await VisitPhotos.shared.image(name)
                guard loaded !== image else { return }
                withAnimation(.easeOut(duration: 0.15)) { image = loaded }
            }
    }
}
