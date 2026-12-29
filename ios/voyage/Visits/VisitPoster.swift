import SwiftUI

/// How a visit's photos share its poster: the cover on top, the rest in a row
/// below it. Android `VisitCardLayout`, with the same tests.
enum VisitCardLayout {
    static let size = CGSize(width: 282, height: 376)
    static let cornerRadius: CGFloat = 34
    static let gap: CGFloat = 3
    static let spacing: CGFloat = 12
    static let coverShare: CGFloat = 0.66
    /// How far a cover drifts as its card is scrolled by.
    static let drift: CGFloat = 13
    static let yearSize: CGFloat = 34
    /// On the full page the year shrinks into the corner.
    static let openYearScale: CGFloat = 0.65
    static let buttonSize: CGFloat = 44

    static func slots(_ count: Int, in size: CGSize) -> [CGRect] {
        guard count > 1 else { return [CGRect(origin: .zero, size: size)] }
        let cover = size.height * coverShare
        let below = CGFloat(count - 1)
        let tile = CGSize(width: (size.width - gap * (below - 1)) / below, height: size.height - cover - gap)
        return [CGRect(x: 0, y: 0, width: size.width, height: cover)]
            + (0..<count - 1).map { CGRect(origin: CGPoint(x: CGFloat($0) * (tile.width + gap), y: cover + gap), size: tile) }
    }

    /// The height all the photos share between the card (0) and the full page (1).
    static func photosHeight(in size: CGSize, progress: CGFloat) -> CGFloat {
        between(size.height, size.height * coverShare, progress)
    }

    /// The bottom of the cover between the card (0) and the full page (1).
    static func coverHeight(_ count: Int, in size: CGSize, progress: CGFloat) -> CGFloat {
        between(slots(count, in: size)[0].height, size.height * coverShare, progress)
    }

    static func buttonsTop(insetTop: CGFloat) -> CGFloat { insetTop + 18 }

    /// The top of the year on the full page, level with the buttons.
    static func openYearTop(insetTop: CGFloat) -> CGFloat {
        buttonsTop(insetTop: insetTop) + (buttonSize - yearSize * openYearScale) / 2
    }

    /// A photo between the card (0) and the full page (1). The one on show grows over
    /// the others, which take their places beside it only once it hides them.
    static func photo(_ index: Int, of count: Int, position: CGFloat, in size: CGSize, progress: CGFloat) -> CGRect {
        let page = CGRect(x: (CGFloat(index) - position) * (size.width + gap), y: 0,
                          width: size.width, height: size.height * coverShare)
        let isOnShow = index == Int(position.rounded())
        if !isOnShow, progress >= 0.99 { return page }
        let photos = CGSize(width: size.width, height: photosHeight(in: size, progress: progress))
        let slot = slots(count, in: photos)[index]
        guard isOnShow else { return slot }
        return CGRect(x: between(slot.minX, page.minX, progress), y: between(slot.minY, page.minY, progress),
                      width: between(slot.width, page.width, progress), height: between(slot.height, page.height, progress))
    }

    /// The outline and meridians of the globe on the placeholder.
    static func globe(in size: CGSize) -> [CGRect] {
        let diameter = min(size.width, size.height) * 0.62
        let center = CGPoint(x: size.width / 2, y: size.height * 0.44)
        return [1, 0.64, 0.22].map { share in
            CGRect(x: center.x - diameter * share / 2, y: center.y - diameter / 2, width: diameter * share, height: diameter)
        }
    }

    /// The card waiting beside the one on show is a little smaller. `distance` is in cards.
    static func scale(distance: CGFloat) -> CGFloat { 1 - 0.05 * min(max(distance, 0), 1) }

    static func drift(distance: CGFloat) -> CGFloat { -drift * min(max(distance, -1), 1) }

    /// The card on show, which at the end of the row is the last one.
    static func onShow(scrolled: CGFloat, count: Int, end: CGFloat) -> Int {
        if count > 1, scrolled >= end - 4 { return count - 1 }
        return min(max(Int((scrolled / (size.width + spacing)).rounded()), 0), max(0, count - 1))
    }

    static func between(_ from: CGFloat, _ to: CGFloat, _ progress: CGFloat) -> CGFloat {
        from + (to - from) * progress
    }
}

/// A visit's photos with its year, title and dates over the cover, anywhere between
/// its card (0) and its full page (1).
struct VisitPoster: View {
    let visit: Visit
    let countryName: String
    let photos: [String]
    let size: CGSize
    var progress: CGFloat = 0
    /// The photo on show, with how far it is dragged to the next.
    var position: CGFloat = 0
    /// Where the year ends up on the full page, clear of the cutout.
    var openYear = CGPoint(x: 20, y: 0)
    var onTapPhoto: ((Int) -> Void)?

    var body: some View {
        let cover = VisitCardLayout.coverHeight(photos.count, in: size, progress: progress)
        ZStack(alignment: .topLeading) {
            if photos.isEmpty {
                VisitPlaceholder()
                    .visitDrift(in: CGSize(width: size.width, height: cover), progress: progress)
            }
            ForEach(Array(photos.enumerated()), id: \.element) { index, name in
                let place = VisitCardLayout.photo(index, of: photos.count, position: position, in: size, progress: progress)
                photo(name, index, in: CGSize(width: max(0, place.width), height: max(0, place.height)))
                    .offset(x: place.minX, y: place.minY)
                    .zIndex(index == Int(position.rounded()) ? 1 : 0)
            }
            words
                .frame(width: size.width, height: max(0, cover))
                .zIndex(2)
                .allowsHitTesting(false)
        }
        .frame(width: size.width, height: size.height, alignment: .topLeading)
        .clipped()
    }

    @ViewBuilder
    private func photo(_ name: String, _ index: Int, in size: CGSize) -> some View {
        if index == 0 {
            // The whole card opens the cover.
            VisitPhoto(name: name).visitDrift(in: size, progress: progress)
        } else {
            VisitPhoto(name: name)
                .frame(width: size.width, height: size.height)
                .contentShape(Rectangle())
                .gesture(TapGesture().onEnded { onTapPhoto?(index) }, isEnabled: onTapPhoto != nil)
        }
    }

    private var words: some View {
        LinearGradient(stops: [
            .init(color: AppColors.postcardShade.opacity(0.36), location: 0), .init(color: .clear, location: 0.28),
            .init(color: .clear, location: 0.6), .init(color: AppColors.postcardShade.opacity(0.74), location: 1),
        ], startPoint: .top, endPoint: .bottom)
        .overlay(alignment: .topLeading) {
            Text(visit.year)
                .font(.voyageText(VisitCardLayout.yearSize, weight: .bold))
                .fixedSize()
                .frame(height: VisitCardLayout.yearSize)
                .shadow(color: AppColors.postcardShade.opacity(0.3), radius: 6, y: 1)
                .scaleEffect(VisitCardLayout.between(1, VisitCardLayout.openYearScale, progress), anchor: .topLeading)
                .offset(x: VisitCardLayout.between(20, openYear.x, progress), y: VisitCardLayout.between(18, openYear.y, progress))
        }
        .overlay(alignment: .bottomLeading) {
            let leading = VisitCardLayout.between(20, openYear.x, progress)
            VStack(alignment: .leading, spacing: 3) {
                Text(visit.name(in: countryName))
                    .font(.voyageDisplay(24))
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
                    .fixedSize(horizontal: false, vertical: true)
                if let dates = visit.cardLine {
                    Text(dates)
                        .font(.voyageText(14, weight: .semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
            .multilineTextAlignment(.leading)
            .frame(width: max(0, size.width - leading - 20), alignment: .leading)
            .padding(.leading, leading)
            .padding(.bottom, VisitCardLayout.between(photos.count > 1 ? 14 : 18, 20, progress))
        }
        .foregroundStyle(.white)
    }
}

private extension View {
    /// A little wider than its place, and moving inside it as the card is scrolled by.
    func visitDrift(in size: CGSize, progress: CGFloat) -> some View {
        frame(width: size.width + 2 * VisitCardLayout.drift * (1 - progress), height: size.height)
            .modifier(VisitDrift())
            .frame(width: size.width, height: size.height)
            .clipped()
    }
}

extension EnvironmentValues {
    /// Set in the row of cards, where covers drift.
    @Entry var visitRow: String?
}

private struct VisitDrift: ViewModifier {
    @Environment(\.visitRow) private var row
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        let row = reduceMotion ? nil : row
        content.visualEffect { content, proxy in
            content.offset(x: row.map { VisitCardLayout.drift(distance: proxy.visitDistance(in: $0, bleed: VisitCardLayout.drift)) } ?? 0)
        }
    }
}

extension GeometryProxy {
    /// How many cards away from the first place in the row this is.
    func visitDistance(in row: String, bleed: CGFloat = 0) -> CGFloat {
        (frame(in: .named(row)).minX + bleed - VisitsSection.pageInset) / (VisitCardLayout.size.width + VisitCardLayout.spacing)
    }
}

/// Stands in for the photos of a visit without any, the same for every country.
private struct VisitPlaceholder: View {
    var body: some View {
        Canvas { context, size in
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .linearGradient(
                Gradient(colors: [AppColors.visitPlaceholderTop, AppColors.visitPlaceholderBottom]),
                startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)
            ))
            for line in VisitCardLayout.globe(in: size) {
                context.stroke(Path(ellipseIn: line), with: .color(.white.opacity(0.16)), lineWidth: 1.5)
            }
        }
    }
}

/// The country's painting, behind the invitation to add a first visit: by night
/// when the header above shows the day.
struct VisitPainting: View {
    let countryName: String
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        AppColors.postcardAccent
            .overlay {
                if let art = Self.image(for: countryName, isDarkMode: colorScheme == .dark) {
                    Image(uiImage: art)
                        .resizable()
                        .scaledToFill()
                }
            }
            .clipped()
    }

    static func image(for countryName: String, isDarkMode: Bool) -> UIImage? {
        CountryDataCache.shared.countryNamed(countryName)?.flagCode
            .flatMap { JourneyArt.image(for: $0, isDarkMode: !isDarkMode) }
    }
}

extension Visit {
    /// Only the names sync, so some of the photos may be on another device.
    var photosHere: [String] { photos.filter(VisitPhotos.shared.exists) }

    func name(in country: String) -> String { title.isEmpty ? country : title }

    /// The dates beside the large year, if there is more to say than that.
    var cardLine: String? {
        let isElsewhere = photosHere.isEmpty && !photos.isEmpty
        let parts = [periodBesideYear, isElsewhere ? VisitStrings.photosElsewhere : nil].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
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

/// The colour a visit lends the page around it, taken from its cover. Android `VisitAmbience`.
enum VisitAmbience {
    static func strength(isDarkMode: Bool) -> Double { isDarkMode ? 0.58 : 0.26 }

    @MainActor
    static func color(for visit: Visit?, in countryName: String, isDarkMode: Bool) async -> Color? {
        if let visit, visit.photosHere.isEmpty { return AppColors.visitPlaceholderTop }
        let cover = if let photo = visit?.photosHere.first {
            await VisitPhotos.shared.image(photo)
        } else {
            VisitPainting.image(for: countryName, isDarkMode: isDarkMode)
        }
        guard let average = cover?.cgImage.flatMap(average) else { return nil }
        return Color(vivid(average))
    }

    private static func average(_ image: CGImage) -> UIColor? {
        var pixel = [UInt8](repeating: 0, count: 4)
        guard let context = CGContext(
            data: &pixel, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return nil }
        context.interpolationQuality = .medium
        context.draw(image, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return UIColor(red: CGFloat(pixel[0]) / 255, green: CGFloat(pixel[1]) / 255, blue: CGFloat(pixel[2]) / 255, alpha: 1)
    }

    /// An average is greyer than the picture feels.
    private static func vivid(_ color: UIColor) -> UIColor {
        var hue: CGFloat = 0, saturation: CGFloat = 0, brightness: CGFloat = 0
        color.getHue(&hue, saturation: &saturation, brightness: &brightness, alpha: nil)
        return UIColor(hue: hue, saturation: min(1, saturation * 1.5), brightness: min(max(brightness, 0.35), 0.7), alpha: 1)
    }
}
