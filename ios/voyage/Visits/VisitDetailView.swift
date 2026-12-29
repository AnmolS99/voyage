import SwiftUI

/// A visit on a page of its own. The card grows into it, each photo moving from
/// its place on the card to the pager, and back when it closes. Android `VisitDetail`.
struct VisitDetailView: View {
    let visit: Visit
    let countryName: String
    let frames: VisitCardFrames
    let onEdit: () -> Void
    let onClosed: () -> Void

    @State private var page: Int
    @State private var isExpanded = false
    @State private var drag = CGSize.zero
    @State private var dragAxis: Axis?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(visit: Visit, photo: Int, countryName: String, frames: VisitCardFrames,
         onEdit: @escaping () -> Void, onClosed: @escaping () -> Void) {
        self.visit = visit
        self.countryName = countryName
        self.frames = frames
        self.onEdit = onEdit
        self.onClosed = onClosed
        _page = State(initialValue: photo)
    }

    private var isDark: Bool { colorScheme == .dark }
    /// With Reduce Motion the page only fades.
    private var isFull: Bool { isExpanded || reduceMotion }

    var body: some View {
        GeometryReader { proxy in
            let photos = visit.photosHere
            let page = min(page, max(0, photos.count - 1))
            let photoHeight = min(430, proxy.size.height * 0.55)
            let box = isFull ? CGRect(origin: .zero, size: proxy.size) : cardFrame(in: proxy)
            ZStack(alignment: .topLeading) {
                AppColors.pageBackground(isDarkMode: isDark)
                pictures(photos, page: page, width: proxy.size.width, height: photoHeight)
                    .contentShape(Rectangle())
                    .gesture(dragging(pageCount: photos.count, width: proxy.size.width))
                Group {
                    if photos.count > 1 { dots(photos.count, page: page).offset(y: photoHeight - 22) }
                    words
                        .padding(.bottom, proxy.safeAreaInsets.bottom)
                        .frame(height: max(0, proxy.size.height - photoHeight))
                        .offset(y: photoHeight + (isFull ? 0 : 14))
                    closeButton
                        .padding(.top, 18 + proxy.safeAreaInsets.top)
                        .padding(.trailing, 16 + proxy.safeAreaInsets.trailing)
                }
                .frame(width: proxy.size.width, alignment: .trailing)
                .opacity(isFull ? 1 : 0)
            }
            .frame(width: box.width, height: box.height, alignment: .topLeading)
            .clipShape(RoundedRectangle(
                cornerRadius: isFull && drag.height == 0 ? 0 : VisitCardLayout.cornerRadius, style: .continuous
            ))
            .offset(x: box.minX, y: box.minY + drag.height)
            .opacity(reduceMotion && !isExpanded ? 0 : 1)
        }
        .ignoresSafeArea()
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, close)
        .onAppear { withAnimation(animation) { isExpanded = true } }
    }

    private var animation: Animation {
        reduceMotion ? .easeOut(duration: 0.2) : .spring(response: 0.42, dampingFraction: 0.86)
    }

    private func close() {
        withAnimation(animation, completionCriteria: .logicallyComplete) {
            isExpanded = false
            drag = .zero
        } completion: {
            if !isExpanded { onClosed() }
        }
    }

    private func cardFrame(in proxy: GeometryProxy) -> CGRect {
        let page = proxy.frame(in: .global)
        guard let card = frames.byID[visit.id] else {
            return CGRect(origin: CGPoint(x: page.width / 2, y: page.height / 2), size: .zero)
        }
        return card.offsetBy(dx: -page.minX, dy: -page.minY)
    }

    // MARK: - Photos

    private func pictures(_ photos: [String], page: Int, width: CGFloat, height: CGFloat) -> some View {
        VisitPictures(
            visit: visit,
            countryName: countryName,
            photos: photos,
            pager: CGSize(width: width, height: height),
            progress: isFull ? 1 : 0,
            position: CGFloat(page) - drag.width / width
        )
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(photos.isEmpty ? visit.cardLine : "Photo \(page + 1) of \(photos.count)")
        .accessibilityAdjustableAction { direction in
            turn(to: page + (direction == .increment ? 1 : -1), of: photos.count)
        }
    }

    private func turn(to page: Int, of count: Int) {
        withAnimation(animation) {
            self.page = min(max(0, page), max(0, count - 1))
            drag = .zero
        }
    }

    /// Sideways turns the page, down closes it.
    private func dragging(pageCount: Int, width: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 10)
            .onChanged { value in
                let moved = value.translation
                let axis = dragAxis ?? (abs(moved.width) > abs(moved.height) ? .horizontal : .vertical)
                dragAxis = axis
                if axis == .vertical {
                    drag = CGSize(width: 0, height: max(0, moved.height) * 0.6)
                } else {
                    let isPastEnd = moved.width > 0 ? page == 0 : page >= pageCount - 1
                    drag = CGSize(width: moved.width * (isPastEnd ? 0.3 : 1), height: 0)
                }
            }
            .onEnded { value in
                let axis = dragAxis
                dragAxis = nil
                if axis == .vertical {
                    if value.translation.height > 90 || value.predictedEndTranslation.height > 220 { return close() }
                    return turn(to: page, of: pageCount)
                }
                let thrown = value.predictedEndTranslation.width
                turn(to: page + (thrown < -width / 2 ? 1 : thrown > width / 2 ? -1 : 0), of: pageCount)
            }
    }

    private func dots(_ count: Int, page: Int) -> some View {
        HStack(spacing: 6) {
            ForEach(0..<count, id: \.self) { index in
                Circle()
                    .fill(.white.opacity(index == page ? 1 : 0.5))
                    .frame(width: 7, height: 7)
            }
        }
        .shadow(color: .black.opacity(0.4), radius: 1.5)
        .frame(maxWidth: .infinity)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    // MARK: - Words

    private var words: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 6) {
                Text(visit.name(in: countryName))
                    .font(.voyageDisplay(30))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDark))
                    .accessibilityAddTraits(.isHeader)
                Text(visit.period)
                    .font(.voyageText(15, weight: .medium))
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDark))
                if !visit.note.isEmpty {
                    Text(visit.note)
                        .font(.voyageText(16))
                        .lineSpacing(4)
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDark))
                        .padding(.top, 10)
                }
                Button(action: onEdit) {
                    Text(VisitStrings.edit)
                        .font(.voyageText(14, weight: .semibold))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDark))
                        .padding(.horizontal, 20)
                        .frame(height: 44)
                        .background(Capsule().fill(CountriesDock.subtleFill))
                }
                .buttonStyle(.pressable)
                .padding(.top, 16)
            }
            .frame(maxWidth: 640, alignment: .leading)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 20)
            .padding(.vertical, 22)
        }
    }

    private var closeButton: some View {
        Button(action: close) {
            Image(systemName: "xmark")
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(Circle().fill(AppColors.postcardShade.opacity(0.55)))
        }
        .buttonStyle(.pressable)
        .accessibilityLabel("Close")
    }
}

/// The photos and the caption between the card and the pager, laid out anew for
/// every frame in between.
private struct VisitPictures: View, Animatable {
    let visit: Visit
    let countryName: String
    let photos: [String]
    let pager: CGSize
    var progress: CGFloat
    /// The page on show, with how far it is dragged to the next.
    var position: CGFloat

    var animatableData: AnimatablePair<CGFloat, CGFloat> {
        get { AnimatablePair(progress, position) }
        set { (progress, position) = (newValue.first, newValue.second) }
    }

    var body: some View {
        let area = VisitCardLayout.area(pager: pager, progress: progress)
        let cover = VisitCardLayout.stretched(VisitCardLayout.slots(photos.count)[0], pager: pager, progress: progress)
        ZStack(alignment: .topLeading) {
            if photos.isEmpty { VisitPainting(countryName: countryName) }
            ForEach(Array(photos.enumerated()), id: \.element) { index, name in
                let place = VisitCardLayout.photo(index, of: photos.count, position: position, pager: pager, progress: progress)
                VisitPhoto(name: name)
                    .frame(width: max(0, place.width), height: max(0, place.height))
                    .offset(x: place.minX, y: place.minY)
                    .zIndex(index == Int(position.rounded()) ? 1 : 0)
            }
            VisitCaption(visit: visit, countryName: countryName)
                .frame(width: max(0, cover.width), height: max(0, cover.height))
                .opacity(1 - 2 * progress)
                .zIndex(2)
        }
        .frame(width: max(0, area.width), height: max(0, area.height), alignment: .topLeading)
        .clipped()
    }
}
