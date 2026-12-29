import PhotosUI
import SwiftUI

/// Everything a visit is made of: the dates first, then photos and words. In the
/// dock and in `VisitEditorView`. Android `VisitForm`.
struct VisitForm: View {
    private enum Pane { case dates, memories }

    @Binding var draft: VisitDraft
    var maxHeight = CGFloat.infinity
    let onClose: () -> Void
    let onSave: () -> Void
    var onDelete: (() -> Void)?
    /// How tall it is with everything in sight.
    var onHeight: ((CGFloat) -> Void)?

    private static let inset: CGFloat = 16
    private static let headerHeight: CGFloat = 60

    @State private var pane = Pane.dates
    @State private var heights: [Pane: CGFloat] = [:]
    @State private var picked: [PhotosPickerItem] = []
    @State private var isAddingPhotos = false
    @State private var photoFailed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var animation: Animation { CountriesDock.morph(opening: true, reduceMotion: reduceMotion) }

    var body: some View {
        VStack(spacing: 0) {
            // Outside the scroll view, so saving is in reach with the keyboard up.
            header
            ScrollView {
                ZStack(alignment: .top) {
                    dates.visitPane(isShown: pane == .dates) { measure(.dates, $0) }
                    memories.visitPane(isShown: pane == .memories) { measure(.memories, $0) }
                }
                .frame(height: heights[pane], alignment: .top)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDismissesKeyboard(.interactively)
            .frame(maxHeight: max(0, min(heights[pane] ?? 0, maxHeight - Self.headerHeight)))
        }
        .onChange(of: heights[pane]) { _, height in
            if let height { onHeight?(Self.headerHeight + height) }
        }
        .onChange(of: picked) { _, items in
            guard !items.isEmpty else { return }
            picked = []
            Task { await addPhotos(items) }
        }
    }

    private func measure(_ pane: Pane, _ height: CGFloat) {
        withAnimation(heights[pane] == nil ? nil : animation) { heights[pane] = height }
    }

    private func show(_ pane: Pane) {
        UIApplication.shared.endEditing()
        withAnimation(animation) { self.pane = pane }
    }

    private func leave(_ action: () -> Void) {
        UIApplication.shared.endEditing()
        action()
    }

    // MARK: - Header

    private var header: some View {
        HStack(spacing: 8) {
            Button { if pane == .dates { leave(onClose) } else { show(.dates) } } label: {
                Image(systemName: pane == .dates ? "xmark" : "chevron.left")
                    .font(.system(size: 16, weight: .semibold))
                    .contentTransition(.symbolEffect(.replace))
                    .frame(width: 44, height: 44)
                    .background(CountriesDock.subtleFill, in: Circle())
            }
            .accessibilityLabel(pane == .dates ? "Close" : "Back")

            ZStack {
                if pane == .dates {
                    VisitQuestion(country: draft.country)
                        .transition(.opacity)
                } else {
                    Text(VisitDate.period(from: draft.dates.from, to: draft.dates.to))
                        .font(.voyageText(16, weight: .semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .transition(.opacity)
                }
            }
            .frame(maxWidth: .infinity)
            .accessibilityAddTraits(.isHeader)

            Button { leave(onSave) } label: {
                Image(systemName: "checkmark")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 44, height: 44)
                    .background(AppColors.buttonColor.gradient, in: Circle())
            }
            .disabled(isAddingPhotos)
            .opacity(isAddingPhotos ? 0.45 : 1)
            .accessibilityLabel(VisitStrings.save)
        }
        .foregroundStyle(.primary)
        .buttonStyle(.pressable)
        .padding(.horizontal, Self.inset)
        .padding(.top, Self.inset)
        .frame(height: Self.headerHeight)
    }

    // MARK: - Dates

    private var dates: some View {
        VStack(spacing: 12) {
            VisitDateReadouts(dates: $draft.dates)
                .padding(.horizontal, 4)
            VisitDial(dates: $draft.dates)
                .padding(.horizontal, -Self.inset)
            VisitPrecisionPicker(dates: $draft.dates)
            wideButton(hasMemories ? VisitStrings.memories : VisitStrings.addMemories) { show(.memories) }
            if let onDelete {
                Button(VisitStrings.delete, role: .destructive, action: onDelete)
                    .font(.voyageText(16, weight: .medium))
                    .foregroundStyle(AppColors.challengeWrong)
                    .frame(maxWidth: .infinity, minHeight: 44)
            }
        }
        .padding(.horizontal, Self.inset)
        .padding(.top, 14)
        .padding(.bottom, Self.inset)
    }

    private var hasMemories: Bool { !(draft.title.isEmpty && draft.note.isEmpty && draft.photos.isEmpty) }

    private func wideButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.voyageText(16, weight: .semibold))
                .foregroundStyle(.primary)
                .frame(maxWidth: .infinity, minHeight: 50)
                .background(CountriesDock.subtleFill, in: Capsule())
        }
        .buttonStyle(.pressable)
    }

    // MARK: - Photos and words

    private var memories: some View {
        VStack(alignment: .leading, spacing: 0) {
            photos
                .animation(.easeOut(duration: 0.2), value: draft.photos)
            if photoFailed {
                Text(VisitStrings.photoFailed)
                    .font(.voyageText(13))
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, 6)
                    .padding(.top, 8)
            }
            TextField(VisitStrings.title, text: $draft.title)
                .font(.voyageDisplay(30))
                .padding(.horizontal, 6)
                .padding(.top, 14)
            TextField(VisitStrings.note, text: $draft.note, axis: .vertical)
                .font(.voyageText(16))
                .lineLimit(1...5)
                .padding(.horizontal, 6)
                .padding(.top, 8)
        }
        .foregroundStyle(.primary)
        .padding(.horizontal, Self.inset)
        .padding(.top, 14)
        .padding(.bottom, 24)
    }

    private var photos: some View {
        GeometryReader { proxy in
            HStack(spacing: 8) {
                tile(0, corners: .init(topLeading: 28, bottomLeading: 28, bottomTrailing: 20, topTrailing: 20))
                    .frame(width: max(0, (proxy.size.width - 8) * 2 / 3))
                VStack(spacing: 8) {
                    tile(1)
                    tile(2)
                }
            }
        }
        .frame(height: 226)
    }

    @ViewBuilder
    private func tile(_ index: Int, corners: RectangleCornerRadii = .init(topLeading: 20, bottomLeading: 20, bottomTrailing: 20, topTrailing: 20)) -> some View {
        let shape = UnevenRoundedRectangle(cornerRadii: corners, style: .continuous)
        if index < draft.photos.count {
            photoTile(draft.photos[index], isCover: index == 0, shape: shape)
                .id(draft.photos[index])
                .transition(.opacity)
        } else {
            addTile(isNext: index == draft.photos.count, shape: shape)
        }
    }

    private func photoTile(_ name: String, isCover: Bool, shape: UnevenRoundedRectangle) -> some View {
        Button { draft.makeCover(name) } label: {
            VisitPhoto(name: name)
                .overlay(alignment: .bottomLeading) {
                    if isCover {
                        Text(VisitStrings.cover)
                            .font(.voyageText(12, weight: .semibold))
                            .foregroundStyle(AppColors.journeyChipContent)
                            .padding(.horizontal, 10)
                            .frame(height: 24)
                            .background(Capsule().fill(AppColors.postcardShade.opacity(0.55)))
                            .padding(12)
                    }
                }
                .clipShape(shape)
                .contentShape(shape)
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(isCover ? VisitStrings.coverPhoto : VisitStrings.makeCover)
        .overlay(alignment: .topTrailing) { removeButton(name) }
    }

    private func removeButton(_ name: String) -> some View {
        Button { draft.removePhoto(name) } label: {
            Image(systemName: "xmark")
                .font(.system(size: 10, weight: .bold))
                .foregroundStyle(AppColors.journeyChipContent)
                .frame(width: 26, height: 26)
                .background(Circle().fill(AppColors.postcardShade.opacity(0.55)))
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(VisitStrings.removePhoto)
    }

    private func addTile(isNext: Bool, shape: UnevenRoundedRectangle) -> some View {
        PhotosPicker(selection: $picked, maxSelectionCount: draft.photosLeft, matching: .images) {
            shape
                .fill(CountriesDock.subtleFill)
                .overlay {
                    if isAddingPhotos && isNext {
                        ProgressView()
                    } else {
                        Image(systemName: "plus")
                            .font(.system(size: 22, weight: .medium))
                            .foregroundStyle(AppColors.buttonColor)
                    }
                }
                .contentShape(shape)
        }
        .buttonStyle(.pressable)
        // The keyboard would come back after the picker.
        .simultaneousGesture(TapGesture().onEnded { UIApplication.shared.endEditing() })
        .disabled(isAddingPhotos)
        .accessibilityLabel(VisitStrings.addPhotos)
        // One way in is enough to hear about.
        .accessibilityHidden(!isNext)
    }

    private func addPhotos(_ items: [PhotosPickerItem]) async {
        isAddingPhotos = true
        photoFailed = false
        var names: [String] = []
        for item in items {
            guard let data = try? await item.loadTransferable(type: Data.self),
                  let name = await Task.detached(operation: { VisitPhotos.shared.add(data) }).value else {
                photoFailed = true
                continue
            }
            names.append(name)
        }
        draft.addPhotos(names)
        isAddingPhotos = false
    }
}

private extension View {
    /// Both panes stay, so the dial keeps its place; only one is there to see and touch.
    func visitPane(isShown: Bool, onHeight: @escaping (CGFloat) -> Void) -> some View {
        fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { onHeight($0) }
            .blur(radius: isShown ? 0 : 6)
            .opacity(isShown ? 1 : 0)
            .allowsHitTesting(isShown)
            .disabled(!isShown)
            .accessibilityHidden(!isShown)
    }
}

/// From and To in large type; the one the dial turns is the largest.
private struct VisitDateReadouts: View {
    @Binding var dates: VisitDates

    private static let smallScale: CGFloat = 0.46

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { proxy in
            let wide = proxy.size.width * 2.1 / 3.1
            HStack(spacing: 0) {
                readout(.from, width: dates.end == .from ? wide : proxy.size.width - wide)
                readout(.to, width: dates.end == .to ? wide : proxy.size.width - wide)
                    .overlay(alignment: .topLeading) {
                        if dates.end == .to { clearButton.transition(.opacity) }
                    }
            }
        }
        .frame(height: 104)
        .animation(CountriesDock.morph(opening: true, reduceMotion: reduceMotion), value: dates.end)
    }

    private func readout(_ end: VisitDates.End, width: CGFloat) -> some View {
        let date = end == .from ? dates.from : dates.to
        let isActive = dates.end == end
        let scale = isActive ? 1 : Self.smallScale
        return Button { dates.focus(end) } label: {
            VStack(alignment: .leading, spacing: 0) {
                Text(end == .from ? VisitStrings.from : VisitStrings.to)
                    .font(.voyageText(14, weight: .semibold))
                    .foregroundStyle(isActive ? AnyShapeStyle(AppColors.postcardAccent(isDarkMode: colorScheme == .dark))
                                              : AnyShapeStyle(.secondary))
                    .frame(height: 20)
                tightened(date?.shortLabel() ?? VisitStrings.promptAction)
                    .font(.voyageText(58, weight: .bold))
                    .monospacedDigit()
                    .lineLimit(1)
                    .minimumScaleFactor(0.5)
                    .frame(width: max(0, width - 6) / scale, height: 58, alignment: .bottomLeading)
                    .scaleEffect(scale, anchor: .bottomLeading)
                    .frame(width: max(0, width - 6), height: 58, alignment: .bottomLeading)
                    .opacity(isActive ? 1 : 0.75)
                Text(caption(end, date))
                    .font(.voyageText(15, weight: .medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                    .frame(height: 22)
            }
            .frame(width: width, height: 104, alignment: .bottomLeading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(end == .from ? VisitStrings.from : VisitStrings.to)
        .accessibilityValue(date?.label(longMonth: true) ?? VisitStrings.optional)
        .accessibilityAddTraits(isActive ? [.isButton, .isSelected] : .isButton)
    }

    /// Tracking after the last letter would cut it off.
    private func tightened(_ text: String) -> Text {
        Text(text.dropLast()).tracking(-2.6) + Text(text.suffix(1))
    }

    private func caption(_ end: VisitDates.End, _ date: VisitDate?) -> String {
        guard let date else { return VisitStrings.optional }
        if date.precision > 1 { return String(date.year) }
        return end == .from && dates.to == nil ? VisitStrings.yearIsEnough : " "
    }

    private var clearButton: some View {
        Button { dates.clearEnd() } label: {
            Image(systemName: "xmark")
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .offset(x: 24, y: -8)
        .accessibilityLabel(VisitStrings.removeEnd)
    }
}

/// How exact the dates are, which is how far the dial is zoomed in.
private struct VisitPrecisionPicker: View {
    @Binding var dates: VisitDates
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(VisitStrings.precisions.enumerated()), id: \.offset) { index, name in
                Button { dates.zoom(to: index + 1) } label: {
                    Text(name)
                        .font(.voyageText(15, weight: .semibold))
                        .foregroundStyle(.primary)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(dates.precision == index + 1 ? .isSelected : [])
            }
        }
        .background {
            GeometryReader { proxy in
                Capsule()
                    .fill(.white.opacity(0.24))
                    .shadow(color: .black.opacity(0.14), radius: 4, y: 2)
                    .overlay(Capsule().strokeBorder(.white.opacity(0.35), lineWidth: 0.8))
                    .frame(width: proxy.size.width / 3)
                    .offset(x: proxy.size.width / 3 * CGFloat(dates.precision - 1))
            }
        }
        .padding(3)
        .frame(height: 44)
        .background(CountriesDock.subtleFill, in: Capsule())
        .animation(CountriesDock.morph(opening: true, reduceMotion: reduceMotion), value: dates.precision)
        .sensoryFeedback(.selection, trigger: dates.precision)
    }
}

extension UIApplication {
    /// Puts the keyboard away, whichever field has it.
    func endEditing() {
        sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}
