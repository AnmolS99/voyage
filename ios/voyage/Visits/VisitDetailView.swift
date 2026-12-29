import SwiftUI

/// The page a card grows into: where it is on screen, how far it is open and which
/// photo it shows, each on its own spring. It can be caught and turned around
/// anywhere on the way. Android `VisitPageMotion`, with the same tests.
@MainActor @Observable
final class VisitPageMotion {
    struct Place: Equatable {
        var frame: CGRect
        var radius: CGFloat
        /// 0 is the card, 1 the full page.
        var progress: CGFloat
    }

    private static let response = 0.42
    private static let damping = 0.88

    private(set) var place: Place
    /// The photo on show, with how far it is dragged to the next.
    private(set) var photo: CGFloat
    /// Whether it is open, or on its way there.
    private(set) var isOpening = true
    @ObservationIgnored private(set) var isMoving = false
    @ObservationIgnored private var target: [CGFloat]
    @ObservationIgnored private var velocity = [CGFloat](repeating: 0, count: 7)

    init(place: Place, photo: Int) {
        self.place = place
        self.photo = CGFloat(photo)
        target = []
        target = values
    }

    static func open(in size: CGSize) -> Place {
        Place(frame: CGRect(origin: .zero, size: size), radius: 0, progress: 1)
    }

    /// The open page pulled down: it shrinks under the finger that holds it.
    static func pulled(by pull: CGSize, from grip: CGFloat, in size: CGSize) -> Place {
        let share = min(max(pull.height / size.height, 0), 1)
        let scale = 1 - 0.42 * share
        let frame = CGRect(
            x: size.width * (1 - scale) * grip + pull.width, y: pull.height * (pull.height < 0 ? 0.25 : 0.86),
            width: size.width * scale, height: size.height * scale
        )
        return Place(frame: frame, radius: min(1, share * 8) * VisitCardLayout.cornerRadius, progress: 1 - 0.5 * share)
    }

    func go(to place: Place, isOpening: Bool, velocity down: CGFloat = 0) {
        self.isOpening = isOpening
        target.replaceSubrange(0..<6, with: Self.values(of: place))
        velocity.replaceSubrange(0..<6, with: [0, min(max(down, -2000), 2000), 0, 0, 0, 0])
        isMoving = true
    }

    /// Changes course but keeps its speed.
    func turn(to place: Place, isOpening: Bool) {
        self.isOpening = isOpening
        target.replaceSubrange(0..<6, with: Self.values(of: place))
        isMoving = true
    }

    func showPhoto(_ index: Int, velocity: CGFloat = 0) {
        target[6] = CGFloat(index)
        self.velocity[6] = velocity
        isMoving = true
    }

    func hold(_ place: Place) {
        self.place = place
        isMoving = false
    }

    func hold(photo: CGFloat) { self.photo = photo }

    /// Moves it on by a frame, and tells whether there is more to come.
    func step(_ seconds: Double, reduceMotion: Bool) -> Bool {
        var values = values
        var isThere = true
        let stiffness = pow(2 * .pi / Self.response, 2), friction = 4 * .pi * Self.damping / Self.response
        let part = CGFloat(min(seconds, 0.034) / 4)
        for index in values.indices {
            for _ in 0..<4 {
                velocity[index] += (stiffness * (target[index] - values[index]) - friction * velocity[index]) * part
                values[index] += velocity[index] * part
            }
            let isShare = index > 4
            if abs(target[index] - values[index]) > (isShare ? 0.002 : 0.3) || abs(velocity[index]) > (isShare ? 0.02 : 4) {
                isThere = false
            }
        }
        if isThere || reduceMotion {
            values = target
            velocity = velocity.map { _ in 0 }
            isThere = true
        }
        place = Place(frame: CGRect(x: values[0], y: values[1], width: max(0, values[2]), height: max(0, values[3])),
                      radius: max(0, values[4]), progress: values[5])
        photo = values[6]
        isMoving = !isThere
        return isMoving
    }

    private var values: [CGFloat] { Self.values(of: place) + [photo] }

    private static func values(of place: Place) -> [CGFloat] {
        [place.frame.minX, place.frame.minY, place.frame.width, place.frame.height, place.radius, place.progress]
    }
}

/// A visit on a page of its own. The card grows into it and back; pulled down it
/// follows the finger. Android `VisitDetail`.
struct VisitDetailView: View {
    let visit: Visit
    let countryName: String
    let frames: VisitCardFrames
    let onEdit: () -> Void
    let onClosed: () -> Void
    private let firstPhoto: Int

    init(visit: Visit, photo: Int, countryName: String, frames: VisitCardFrames,
         onEdit: @escaping () -> Void, onClosed: @escaping () -> Void) {
        self.visit = visit
        self.countryName = countryName
        self.frames = frames
        self.onEdit = onEdit
        self.onClosed = onClosed
        firstPhoto = photo
    }

    var body: some View {
        GeometryReader { proxy in
            VisitPage(
                visit: visit, countryName: countryName, photos: visit.photosHere, size: proxy.size,
                insets: proxy.safeAreaInsets, card: { card(in: proxy) }, firstPhoto: firstPhoto,
                onEdit: onEdit, onClosed: onClosed
            )
        }
        .ignoresSafeArea()
    }

    private func card(in proxy: GeometryProxy) -> CGRect {
        let page = proxy.frame(in: .global)
        guard let card = frames.byID[visit.id] else {
            return CGRect(x: page.width / 2, y: page.height / 2, width: 0, height: 0)
        }
        return card.offsetBy(dx: -page.minX, dy: -page.minY)
    }
}

private struct VisitPage: View {
    private enum Hold {
        case undecided(photo: CGFloat)
        case turning(photo: CGFloat)
        case pulling(from: CGSize)
        /// Stopped on its way, wherever it was.
        case caught(VisitPageMotion.Place)
    }

    let visit: Visit
    let countryName: String
    let photos: [String]
    let size: CGSize
    let insets: EdgeInsets
    let card: () -> CGRect
    let onEdit: () -> Void
    let onClosed: () -> Void

    @State private var motion: VisitPageMotion
    @State private var clock = FrameClock()
    @State private var hold: Hold?
    /// With Reduce Motion the page only fades.
    @State private var isFadedIn = false
    @State private var ambience: Color?
    @GestureState private var isTouched = false
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(visit: Visit, countryName: String, photos: [String], size: CGSize, insets: EdgeInsets,
         card: @escaping () -> CGRect, firstPhoto: Int, onEdit: @escaping () -> Void, onClosed: @escaping () -> Void) {
        self.visit = visit
        self.countryName = countryName
        self.photos = photos
        self.size = size
        self.insets = insets
        self.card = card
        self.onEdit = onEdit
        self.onClosed = onClosed
        _motion = State(initialValue: VisitPageMotion(place: Self.cardPlace(card()), photo: firstPhoto))
    }

    private var isDark: Bool { colorScheme == .dark }
    private var lastPhoto: Int { max(0, photos.count - 1) }
    private var photo: Int { min(max(0, Int(motion.photo.rounded())), lastPhoto) }
    private var openPlace: VisitPageMotion.Place { VisitPageMotion.open(in: size) }

    private static func cardPlace(_ frame: CGRect) -> VisitPageMotion.Place {
        .init(frame: frame, radius: VisitCardLayout.cornerRadius, progress: 0)
    }

    var body: some View {
        let place = reduceMotion ? openPlace : motion.place
        let progress = min(max(place.progress, 0), 1)
        let shown = reduceMotion ? (isFadedIn ? 1 : 0) : progress
        ZStack(alignment: .topLeading) {
            Color.black.opacity(0.45 * shown)
            page(place, progress: progress)
                .frame(width: place.frame.width, height: place.frame.height, alignment: .topLeading)
                .clipShape(RoundedRectangle(cornerRadius: place.radius, style: .continuous))
                .offset(x: place.frame.minX, y: place.frame.minY)
                .opacity(reduceMotion ? shown : 1)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, close)
        .onAppear(perform: open)
        .onDisappear { clock.stop() }
        .onChange(of: size) {
            if motion.isOpening { motion.turn(to: openPlace, isOpening: true); run() }
        }
        .onChange(of: isTouched) { _, isTouched in
            // A gesture the system takes away never ends, but one that does is dealt with first.
            guard !isTouched else { return }
            Task { if hold != nil { letGo(moved: .zero, velocity: .zero) } }
        }
        .onChange(of: photos) {
            if photo != Int(motion.photo.rounded()) { motion.showPhoto(photo); run() }
        }
        .task(id: [visit.id, photos.first, "\(isDark)"]) {
            ambience = await VisitAmbience.color(for: visit, in: countryName, isDarkMode: isDark)
        }
    }

    private func page(_ place: VisitPageMotion.Place, progress: CGFloat) -> some View {
        let cover = VisitCardLayout.coverHeight(photos.count, in: place.frame.size, progress: progress)
        let photosHeight = max(0, VisitCardLayout.photosHeight(in: place.frame.size, progress: progress))
        let controls = min(max((progress - 0.5) * 2, 0), 1)
        return ZStack(alignment: .topLeading) {
            AppColors.pageBackground(isDarkMode: isDark)
            LinearGradient(colors: [(ambience ?? .clear).opacity(VisitAmbience.strength(isDarkMode: isDark)), .clear],
                           startPoint: .top, endPoint: .bottom)
            words
                .frame(width: size.width, height: max(0, place.frame.height - photosHeight))
                .offset(y: photosHeight)
                .opacity(min(max((progress - 0.55) / 0.45, 0), 1))
            VisitPoster(visit: visit, countryName: countryName, photos: photos, size: place.frame.size,
                        progress: progress, position: motion.photo,
                        openYear: CGPoint(x: 20 + insets.leading, y: VisitCardLayout.openYearTop(insetTop: insets.top)))
                .frame(height: photosHeight, alignment: .top)
                .clipped()
                .contentShape(Rectangle())
                .gesture(dragging)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(coverLabel)
                .accessibilityAdjustableAction { turn(to: photo + ($0 == .increment ? 1 : -1)) }
            if photos.count > 1 {
                dots
                    .offset(y: cover - 46)
                    .opacity(controls)
            }
            buttons
                .padding(.top, VisitCardLayout.buttonsTop(insetTop: insets.top))
                .padding(.trailing, 16 + insets.trailing)
                .frame(width: place.frame.width, alignment: .trailing)
                .opacity(controls)
        }
    }

    private var coverLabel: String {
        let name = "\(visit.name(in: countryName)), \(visit.period)"
        return photos.isEmpty ? name : "\(name). Photo \(photo + 1) of \(photos.count)"
    }

    // MARK: - Moving

    private func run() {
        clock.run { seconds in
            let moves = motion.step(seconds, reduceMotion: reduceMotion)
            if !moves, !motion.isOpening, !reduceMotion { onClosed() }
            return moves
        }
    }

    private func open() {
        withAnimation(.easeOut(duration: 0.2)) { isFadedIn = true }
        motion.go(to: openPlace, isOpening: true)
        run()
    }

    private func close() { close(velocity: 0) }

    private func close(velocity: CGFloat) {
        if reduceMotion {
            withAnimation(.easeOut(duration: 0.2)) { isFadedIn = false } completion: { onClosed() }
            return
        }
        motion.go(to: Self.cardPlace(card()), isOpening: false, velocity: velocity)
        run()
    }

    private func turn(to index: Int, velocity: CGFloat = 0) {
        motion.showPhoto(min(max(0, index), lastPhoto), velocity: velocity)
        run()
    }

    /// Sideways turns the photos, down pulls the page away. The page moves, so the
    /// finger is followed on the screen.
    private var dragging: some Gesture {
        DragGesture(minimumDistance: 0, coordinateSpace: .global)
            .updating($isTouched) { _, isTouched, _ in isTouched = true }
            .onChanged { value in
                let moved = value.translation
                switch hold {
                case nil:
                    if motion.isMoving, motion.place != openPlace {
                        clock.stop()
                        hold = .caught(motion.place)
                        motion.hold(motion.place)
                    } else {
                        hold = .undecided(photo: motion.photo)
                    }
                case .undecided(let photo):
                    if abs(moved.width) > 10, abs(moved.width) > abs(moved.height) {
                        clock.stop()
                        hold = .turning(photo: photo + moved.width / size.width)
                    } else if moved.height > 8, moved.height > abs(moved.width) {
                        hold = .pulling(from: moved)
                    }
                case .turning(let start):
                    let wanted = start - moved.width / size.width
                    let inside = min(max(wanted, 0), CGFloat(lastPhoto))
                    motion.hold(photo: inside + (wanted - inside) * 0.3)
                case .pulling(let start):
                    guard !reduceMotion else { return }
                    let pull = CGSize(width: moved.width - start.width, height: moved.height - start.height)
                    motion.hold(VisitPageMotion.pulled(by: pull, from: value.startLocation.x / size.width, in: size))
                case .caught(var place):
                    place.frame.origin.x += moved.width
                    place.frame.origin.y += moved.height
                    motion.hold(place)
                }
            }
            .onEnded { value in letGo(moved: value.translation, velocity: value.velocity) }
    }

    private func letGo(moved: CGSize, velocity: CGSize) {
        let thrown = moved.height + velocity.height * 0.18
        switch hold {
        case .turning(let start):
            let speed = -velocity.width / size.width
            let from = Int(start.rounded())
            let landing = Int((motion.photo + speed * 0.18).rounded())
            turn(to: min(max(landing, from - 1), from + 1), velocity: speed)
        case .pulling:
            if thrown > 150 { close(velocity: velocity.height) } else { reopen(velocity: velocity.height) }
        case .caught:
            if thrown > 20 || (thrown >= -20 && !motion.isOpening) {
                close(velocity: velocity.height)
            } else {
                reopen(velocity: velocity.height)
            }
        case .undecided, nil: break
        }
        hold = nil
    }

    private func reopen(velocity: CGFloat) {
        motion.go(to: openPlace, isOpening: true, velocity: velocity)
        run()
    }

    // MARK: - Over and under the photos

    private var dots: some View {
        HStack(spacing: 6) {
            ForEach(photos.indices, id: \.self) { index in
                Circle()
                    .fill(.white.opacity(index == photo ? 1 : 0.45))
                    .frame(width: 7, height: 7)
            }
        }
        .padding(.horizontal, 11)
        .frame(height: 26)
        .background(AppColors.postcardShade.opacity(0.4), in: Capsule())
        .animation(.easeOut(duration: 0.2), value: photo)
        .padding(.trailing, 20)
        .frame(width: motion.place.frame.width, alignment: .trailing)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private var buttons: some View {
        HStack(spacing: 10) {
            Button(action: onEdit) {
                Text(VisitStrings.editAction)
                    .font(.voyageText(15, weight: .semibold))
                    .padding(.horizontal, 18)
                    .frame(height: VisitCardLayout.buttonSize)
                    .floatingGlass(in: Capsule(), isInteractive: true)
                    .contentShape(Capsule())
            }
            .accessibilityLabel(VisitStrings.edit)
            Button(action: close) {
                Image(systemName: "xmark")
                    .font(.system(size: 16, weight: .semibold))
                    .frame(width: VisitCardLayout.buttonSize, height: VisitCardLayout.buttonSize)
                    .floatingGlass(in: Circle(), isInteractive: true)
                    .contentShape(Circle())
            }
            .accessibilityLabel("Close")
        }
        .foregroundStyle(.white)
        .buttonStyle(.pressable)
        // White on dark glass, whatever the photo.
        .environment(\.colorScheme, .dark)
    }

    private var words: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if let months = visit.months {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(String(months))
                            .font(.voyageText(34, weight: .bold))
                            .tracking(-1.4)
                            .foregroundStyle(AppColors.textPrimary(isDarkMode: isDark))
                        Text(VisitStrings.months)
                            .font(.voyageText(14, weight: .medium))
                            .foregroundStyle(AppColors.textSecondary(isDarkMode: isDark))
                    }
                    .accessibilityElement(children: .combine)
                }
                Text(visit.note.isEmpty ? VisitStrings.nothingYet : visit.note)
                    .font(.voyageText(17))
                    .lineSpacing(5)
                    .foregroundStyle(visit.note.isEmpty ? AppColors.textSecondary(isDarkMode: isDark)
                                                        : AppColors.textPrimary(isDarkMode: isDark))
                    .opacity(visit.note.isEmpty ? 0.7 : 1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 22 + insets.leading)
            .padding(.trailing, 22 + insets.trailing)
            .padding(.top, 20)
            .padding(.bottom, 20 + insets.bottom)
        }
        .scrollBounceBehavior(.basedOnSize)
    }
}
