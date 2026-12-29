import SwiftUI

/// Home's bottom chrome: a compact progress dock (count · bar · % · +) that
/// morphs into the selected country's card.
///
/// It is one glass surface, not two views swapping: the surface persists and
/// its padding, width and corner radius animate, so it grows upward from a
/// fixed bottom edge. The progress row persists too, shrinking into the
/// card's slim bottom row and growing back into the dock.
struct CountriesDock: View {
    let globeState: GlobeState
    let onAddCountry: () -> Void
    /// Tapping the progress opens the country list on the visited countries.
    let onShowVisited: () -> Void
    let onExplore: () -> Void
    /// The visit being filled in, in place of the card.
    @Binding var newVisit: VisitDraft?
    let availableHeight: CGFloat
    /// The home indicator's room, or the keyboard's.
    let bottomInset: CGFloat

    @Environment(\.verticalSizeClass) private var verticalSizeClass
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @GestureState(resetTransaction: Transaction(animation: .spring(response: 0.3, dampingFraction: 0.8)))
    private var dragOffset: CGFloat = 0

    /// The form floats this far from the screen's edges, over the home indicator.
    private static let formMargin: CGFloat = 10

    private var formBottomGap: CGFloat { bottomInset > 40 ? Self.formMargin : Self.formMargin - bottomInset }

    private var country: String? { globeState.selectedCountry }
    /// The last selected country, kept so the card's content is still there
    /// to fold away while the card closes.
    @State private var lastCountry: String?
    /// A country un-visited from this card. Its +1 preview stays hidden until
    /// another country is picked: right after un-visiting, the preview would
    /// fill exactly the gap the shrinking bar left and look like leftover fill.
    @State private var justUnvisited: String?
    /// The visit just saved from this card.
    @State private var savedVisit: String?
    /// What the form and the row above the card still show while they fold away.
    @State private var lastDraft: VisitDraft?
    @State private var lastSaved: Visit?
    /// Counts the times the form is opened: each starts on its first page.
    @State private var formOpenings = 0
    private var isOpen: Bool { country != nil }
    private var isLandscape: Bool { verticalSizeClass == .compact }
    private var metrics: Metrics { isLandscape ? .landscape : .portrait }

    private var visitedCount: Int { globeState.visitedUNCountries.count }
    private var total: Int { globeState.totalUNCountries }
    private var percent: Int { Int((Double(visitedCount) / Double(total) * 100).rounded()) }

    var body: some View {
        let m = metrics
        surface(m)
            .frame(maxWidth: isOpen ? m.cardMaxWidth : m.dockMaxWidth)
            .offset(y: dragOffset)
            .padding(.horizontal, visiting == .form ? Self.formMargin : 21)
            .padding(.bottom, visiting == .form ? formBottomGap : m.bottomGap)
        // Keyed on the country, not just open/closed: switching between
        // countries whose header takes one line vs two (Chad → Central
        // African Republic) resizes the card with the same spring.
        .animation(morphAnimation, value: country)
        .animation(morphAnimation, value: visiting)
        .onChange(of: country) { _, new in
            if let new { lastCountry = new }
            justUnvisited = nil
            savedVisit = nil
            if newVisit?.country != new { newVisit = nil }
        }
        .onChange(of: newVisit, initial: true) { old, new in
            if let new { lastDraft = new } else if old != nil { UIApplication.shared.endEditing() }
        }
        .onChange(of: visiting, initial: true) { _, new in
            switch new {
            case .ask: lastSaved = nil
            case .saved(let visit): lastSaved = visit
            case .none, .form: break
            }
        }
        .sensoryFeedback(.selection, trigger: country) { _, new in new != nil }
        // Keyed on every visit, not `visitedCount`: that counts UN states only,
        // so visiting a territory (Greenland) would never fire it.
        .sensoryFeedback(.success, trigger: globeState.visitedCountries) { old, new in new.count > old.count }
        .sensoryFeedback(.success, trigger: savedVisit) { _, new in new != nil }
        .sensoryFeedback(.impact(weight: .light), trigger: globeState.wishlistCountries)
    }

    private enum Visiting: Equatable { case none, ask, form, saved(Visit) }

    private var visiting: Visiting {
        guard let country, globeState.isVisited(country) else { return .none }
        if newVisit?.country == country { return .form }
        if let visit = globeState.visits(in: country).first(where: { $0.id == savedVisit }) { return .saved(visit) }
        return globeState.asksForVisit(country) ? .ask : .none
    }

    private func edit(_ draft: VisitDraft) {
        formOpenings += 1
        newVisit = draft
    }

    private func surface(_ m: Metrics) -> some View {
        VStack(spacing: 0) {
            form
                .folded(visiting != .form)
            VStack(alignment: .leading, spacing: 0) {
                // Pinned on top of the progress row: the content stays in place
                // while this container's height animates, so it unfolds upward out
                // of the progress row's top edge and folds back down into it.
                VStack(spacing: 0) {
                    if let shown = country ?? lastCountry {
                        visitPrompt(shown)
                            .padding(.bottom, m.cardRowSpacing)
                            .folded(visiting == .none || visiting == .form, alignment: .bottom)
                            .animation(visiting == .ask ? morphAnimation.delay(0.09) : morphAnimation, value: visiting)
                        cardContent(shown, m)
                            .padding(.bottom, m.cardRowSpacing)
                    }
                }
                .folded(!isOpen, alignment: .bottom)

                HStack(spacing: 12) {
                    progress
                    if !isOpen {
                        addButton(m)
                            .transition(.scale(scale: 0.6).combined(with: .opacity))
                    }
                }
            }
            .padding(isOpen ? m.cardPadding : m.dockPadding)
            .folded(visiting == .form, alignment: .bottom)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .floatingGlass(in: surfaceShape)
        // The whole surface owns its touches: gaps between rows must neither
        // pan the globe nor select the country beneath, and must start a swipe.
        .contentShape(surfaceShape)
        .gesture(swipeDownToClose, isEnabled: isOpen && visiting != .form)
    }

    private func visitPrompt(_ country: String) -> some View {
        var saved: Visit? { if case .saved(let visit) = visiting { visit } else { visiting == .ask ? nil : lastSaved } }
        return VisitPrompt(
            country: country,
            saved: saved,
            onAdd: { edit(VisitDraft(country: country)) },
            onEdit: { edit(VisitDraft($0)) }
        )
    }

    @ViewBuilder
    private var form: some View {
        if let current = newVisit ?? lastDraft {
            VisitForm(
                // Photos can arrive after the form is closed; they must not open it again.
                draft: Binding(get: { newVisit ?? current }, set: { if newVisit?.id == $0.id { newVisit = $0 } }),
                maxHeight: max(0, availableHeight - Self.formMargin - formBottomGap),
                onClose: { newVisit = nil },
                onSave: {
                    guard let draft = newVisit else { return }
                    globeState.saveVisit(draft)
                    savedVisit = draft.id
                    newVisit = nil
                }
            )
            .id(formOpenings)
        }
    }

    private var cornerRadius: CGFloat {
        guard isOpen else { return metrics.dockHeight / 2 }
        return switch visiting {
        case .form: 44
        case .ask, .saved: metrics.cardRadius + 6
        case .none: metrics.cardRadius
        }
    }

    private var surfaceShape: RoundedRectangle {
        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
    }

    // MARK: - Animation

    private var morphAnimation: Animation {
        Self.morph(opening: isOpen, reduceMotion: reduceMotion)
    }

    static func morph(opening: Bool, reduceMotion: Bool) -> Animation {
        if reduceMotion { return .easeInOut(duration: 0.25) }
        return .spring(response: opening ? 0.42 : 0.36, dampingFraction: 0.82)
    }

    private var swipeDownToClose: some Gesture {
        DragGesture(minimumDistance: 12)
            .updating($dragOffset) { value, state, _ in
                state = max(0, value.translation.height) * 0.6
            }
            .onEnded { value in
                if value.translation.height > 50 || value.predictedEndTranslation.height > 140 {
                    globeState.deselectCountry()
                }
            }
    }

    // MARK: - Progress (dock row ↔ card bottom row)

    /// One persistent row in both states: it slides to the card's bottom edge
    /// as the card grows above it, while its font sizes, bar height and
    /// spacing interpolate — so it shrinks and grows rather than crossfading
    /// between a large and a small copy.
    private var progress: some View {
        HStack(spacing: isOpen ? 9 : 12) {
            // Only the count opens the visited list. Its touch area reaches
            // past the text — the dock's full height, a little either side —
            // without moving anything, since "24/195" alone is a small target.
            Button(action: onShowVisited) {
                (Text("\(visitedCount)")
                    .fontWeight(.semibold)
                    .foregroundColor(.primary)
                 + Text("/\(total)")
                    .foregroundColor(.secondary))
                    .animatableFont(size: isOpen ? 12 : 15)
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(visitedCount)))
                    .fixedSize()
                    .padding(.horizontal, 6)
                    .padding(.vertical, 14)
                    .contentShape(Rectangle())
                    .padding(.horizontal, -6)
                    .padding(.vertical, -14)
            }
            .buttonStyle(.pressable)

            DockProgressBar(
                fraction: Double(visitedCount) / Double(total),
                ghostFraction: showsGhost ? 1 / Double(total) : 0,
                height: isOpen ? 4 : 6
            )

            Text("\(percent)%")
                .animatableFont(size: isOpen ? 12 : 14, weight: .bold)
                .foregroundColor(AppColors.buttonColor)
                .monospacedDigit()
                .contentTransition(.numericText(value: Double(percent)))
                .fixedSize()
        }
        // One element for VoiceOver, which can still open the list from it.
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(visitedCount) of \(total) countries visited, \(percent) percent")
        .accessibilityAddTraits(.isButton)
        .accessibilityHint("Shows the countries you've visited")
        .accessibilityAction { onShowVisited() }
    }

    /// The card previews what Visit would add: a +1 ghost segment after the fill.
    private var showsGhost: Bool {
        guard let country else { return false }
        return !globeState.isVisited(country) && globeState.countsTowardProgress(country)
            && country != justUnvisited
    }

    private func addButton(_ m: Metrics) -> some View {
        Button(action: onAddCountry) {
            Image(systemName: "plus")
                .font(.system(size: m.plusSize * 0.42, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: m.plusSize, height: m.plusSize)
                .background(Circle().fill(AppColors.buttonColor))
        }
        .accessibilityLabel("Add country")
    }

    // MARK: - Card

    @ViewBuilder
    private func cardContent(_ country: String, _ m: Metrics) -> some View {
        if isLandscape {
            HStack(spacing: 9) {
                countryHeader(country)
                actionButtons(country, m)
                closeButton
            }
        } else {
            VStack(spacing: m.cardRowSpacing) {
                HStack(spacing: 9) {
                    countryHeader(country)
                    closeButton
                }
                actionButtons(country, m)
            }
        }
    }

    /// Flag, name and capital. When another country is picked while the card
    /// is open, the old header fades out before the new one fades in, so the
    /// two never overlap.
    private func countryHeader(_ country: String) -> some View {
        ZStack(alignment: .leading) {
            HStack(spacing: 9) {
                Text(globeState.flagForCountry(country))
                    .font(.system(size: 24))
                    // Never squeezed out by a long name
                    .fixedSize()
                NameAndCapitalLayout {
                    countryName(country)
                        // Names too long even for their own line
                        // ("Democratic Republic of the Congo") shrink
                        // rather than truncate
                        .minimumScaleFactor(0.5)
                        .centredOnDisplayCapitals()
                    capitalName(country)
                }
            }
            .id(country)
            .transition(headerSwapTransition)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    /// Out first, then in: the insertion waits for the removal to finish.
    private var headerSwapTransition: AnyTransition {
        let fadeOut = 0.1
        if reduceMotion {
            return .asymmetric(
                insertion: .opacity.animation(.easeOut(duration: 0.15).delay(fadeOut)),
                removal: .opacity.animation(.easeOut(duration: fadeOut))
            )
        }
        return .asymmetric(
            insertion: .opacity.combined(with: .offset(y: -4))
                .animation(.easeOut(duration: 0.2).delay(fadeOut)),
            removal: .opacity.animation(.easeOut(duration: fadeOut))
        )
    }

    private func countryName(_ country: String) -> some View {
        Text(country)
            .font(.voyageDisplay(18))
            .foregroundStyle(.primary)
            .lineLimit(1)
    }

    @ViewBuilder
    private func capitalName(_ country: String) -> some View {
        if let capitals = globeState.capitalsForCountry(country) {
            Text(capitals)
                .font(.voyageText(15))
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
    }

    private var closeButton: some View {
        Button {
            globeState.deselectCountry()
        } label: {
            Image(systemName: "xmark")
                .font(.system(size: 12, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 30, height: 30)
                .background(Circle().fill(Self.subtleFill))
        }
        .accessibilityLabel("Close")
    }

    private func actionButtons(_ country: String, _ m: Metrics) -> some View {
        let isVisited = globeState.isVisited(country)
        let isWished = globeState.isInWishlist(country)
        return HStack(spacing: m.buttonSpacing) {
            // Visit and Wish are solid orange; once toggled they take the
            // country's globe color — visited yellow, wishlist purple.
            CardActionButton(
                title: isVisited ? "Visited" : "Visit",
                symbol: isVisited ? "checkmark.circle.fill" : "plus.circle",
                tint: isVisited ? AppColors.visited : AppColors.buttonColor,
                // Dark text keeps contrast on the bright yellow
                onTint: isVisited ? .black : .white,
                metrics: m
            ) {
                withAnimation(.spring(response: 0.4, dampingFraction: 0.8)) {
                    if isVisited {
                        justUnvisited = country
                        globeState.removeVisit(country)
                    } else {
                        globeState.addVisit(country)
                    }
                }
            }

            CardActionButton(
                title: isWished ? "Wished" : "Wish",
                symbol: isWished ? "heart.fill" : "heart",
                tint: isWished ? AppColors.wishlist : AppColors.buttonColor,
                bounceTrigger: isWished,
                metrics: m
            ) {
                withAnimation(.easeInOut(duration: 0.2)) {
                    if isWished { globeState.removeFromWishlist(country) } else { globeState.addToWishlist(country) }
                }
            }

            CardActionButton(title: "Explore", symbol: "binoculars", metrics: m, action: onExplore)
        }
        // In the landscape row the buttons keep their natural width ("Visited"
        // and "Wished" are wider than "Visit" and "Wish"); the name and
        // capital beside them give up the space instead.
        .fixedSize(horizontal: !m.buttonsFillWidth, vertical: false)
    }

    /// Fill for the card's secondary buttons and close button.
    static let subtleFill = Color.primary.opacity(0.1)

    // MARK: - Metrics

    fileprivate struct Metrics {
        let dockHeight: CGFloat
        let plusSize: CGFloat
        let dockMaxWidth: CGFloat
        let cardMaxWidth: CGFloat
        let cardRadius: CGFloat
        let cardPadding: EdgeInsets
        let cardRowSpacing: CGFloat
        let buttonHeight: CGFloat
        let buttonFontSize: CGFloat
        let buttonSpacing: CGFloat
        /// Equal-width buttons in portrait; sized to fit in the landscape row.
        let buttonsFillWidth: Bool
        let bottomGap: CGFloat

        /// The + button sits this far from the dock's top, bottom and trailing edges.
        var dockPadding: EdgeInsets {
            let inset = (dockHeight - plusSize) / 2
            return EdgeInsets(top: inset, leading: 18, bottom: inset, trailing: inset)
        }

        static let portrait = Metrics(
            dockHeight: 56, plusSize: 42, dockMaxWidth: 480, cardMaxWidth: 480,
            cardRadius: 26, cardPadding: EdgeInsets(top: 11, leading: 16, bottom: 13, trailing: 11),
            cardRowSpacing: 11, buttonHeight: 36, buttonFontSize: 14, buttonSpacing: 7,
            buttonsFillWidth: true, bottomGap: 10
        )

        static let landscape = Metrics(
            dockHeight: 46, plusSize: 36, dockMaxWidth: 514, cardMaxWidth: 640,
            cardRadius: 24, cardPadding: EdgeInsets(top: 9, leading: 16, bottom: 11, trailing: 9),
            cardRowSpacing: 9, buttonHeight: 34, buttonFontSize: 13.5, buttonSpacing: 6,
            buttonsFillWidth: false, bottomGap: 8
        )
    }
}

/// Visit / Wish / Explore. With a `tint` the button is a solid capsule of
/// that color; without one it is a subtle fill with an accent symbol.
private struct CardActionButton: View {
    let title: String
    let symbol: String
    var tint: Color? = nil
    /// Symbol and text color on a solid `tint`
    var onTint: Color = .white
    var bounceTrigger = false
    let metrics: CountriesDock.Metrics
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: symbol)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(tint == nil ? AppColors.buttonColor : onTint)
                    .symbolEffect(.bounce, value: bounceTrigger)
                Text(title)
                    .font(.voyageText(metrics.buttonFontSize, weight: .semibold))
                    .foregroundStyle(tint == nil ? Color.primary : onTint)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
            // Equal-width portrait buttons get just enough inset to fit "Explore"
            .padding(.horizontal, metrics.buttonsFillWidth ? 6 : 14)
            .frame(maxWidth: metrics.buttonsFillWidth ? .infinity : nil)
            .frame(height: metrics.buttonHeight)
            .background(
                Capsule().fill(tint ?? CountriesDock.subtleFill)
            )
            .contentShape(Capsule())
        }
        .buttonStyle(.pressable)
    }
}

/// Name and capital on one line when both fit at full size; otherwise the
/// capital drops below the name, and the name may shrink to fit its line.
private struct NameAndCapitalLayout: Layout {
    var spacing: CGFloat = 9
    var lineSpacing: CGFloat = 1

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        frames(in: proposal.width ?? .infinity, subviews).reduce(CGRect.null) { $0.union($1) }.size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        // Decide from the same width sizeThatFits saw: bounds are the size it
        // returned, which pixel rounding can make a hair too narrow for one line.
        let width = max(bounds.width, proposal.width ?? bounds.width)
        for (subview, frame) in zip(subviews, frames(in: width, subviews)) {
            subview.place(
                at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY),
                proposal: ProposedViewSize(frame.size)
            )
        }
    }

    /// The flag beside the layout lines up with the name's capitals, wherever
    /// the name sits in it.
    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal: ProposedViewSize,
                           subviews: Subviews, cache: inout ()) -> CGFloat? {
        guard guide == .center, let name = subviews.first else { return nil }
        let width = max(bounds.width, proposal.width ?? bounds.width)
        let frame = frames(in: width, subviews)[0]
        return bounds.minY + frame.minY + name.dimensions(in: ProposedViewSize(frame.size))[VerticalAlignment.center]
    }

    /// Frames for [name, capital?] relative to the layout's origin.
    private func frames(in width: CGFloat, _ subviews: Subviews) -> [CGRect] {
        guard let name = subviews.first else { return [] }
        let nameIdeal = name.sizeThatFits(.unspecified)
        guard subviews.count > 1 else {
            let size = name.sizeThatFits(ProposedViewSize(width: min(width, nameIdeal.width), height: nil))
            return [CGRect(origin: .zero, size: size)]
        }
        let capital = subviews[1]
        let capitalIdeal = capital.sizeThatFits(.unspecified)

        if nameIdeal.width + spacing + capitalIdeal.width <= width + 0.5 {
            // One line, on a shared baseline: the two fonts' line boxes differ,
            // so centring the boxes would leave the capital sitting low.
            let nameBaseline = name.dimensions(in: .unspecified)[.firstTextBaseline]
            let capitalBaseline = capital.dimensions(in: .unspecified)[.firstTextBaseline]
            let baseline = max(nameBaseline, capitalBaseline)
            return [
                CGRect(x: 0, y: baseline - nameBaseline, width: nameIdeal.width, height: nameIdeal.height),
                CGRect(x: nameIdeal.width + spacing, y: baseline - capitalBaseline,
                       width: capitalIdeal.width, height: capitalIdeal.height),
            ]
        }
        let nameSize = name.sizeThatFits(ProposedViewSize(width: min(width, nameIdeal.width), height: nil))
        let capitalSize = capital.sizeThatFits(ProposedViewSize(width: min(width, capitalIdeal.width), height: nil))
        return [
            CGRect(origin: .zero, size: nameSize),
            CGRect(origin: CGPoint(x: 0, y: nameSize.height + lineSpacing), size: capitalSize),
        ]
    }
}

/// Capsule progress bar with an optional ghost segment previewing a +1 visit.
private struct DockProgressBar: View {
    let fraction: Double
    let ghostFraction: Double
    let height: CGFloat

    var body: some View {
        GeometryReader { geometry in
            let width = geometry.size.width
            // Never narrower than the bar is tall, so 0 visits still shows a dot.
            let fillWidth = max(height, width * fraction)
            ZStack(alignment: .leading) {
                Capsule().fill(Color.primary.opacity(0.15))
                // Always present: with no ghost it sits hidden under the fill,
                // so it grows out of and shrinks back into the fill's end
                // instead of being inserted and faded in on its own.
                Capsule()
                    .fill(AppColors.buttonColor.opacity(0.4))
                    .frame(width: min(width, fillWidth + width * ghostFraction))
                Capsule()
                    .fill(AppColors.buttonColor)
                    .frame(width: fillWidth)
            }
        }
        .frame(height: height)
    }
}

extension View {
    /// Liquid Glass on iOS 26, a regular material before it.
    @ViewBuilder
    func floatingGlass<S: Shape>(in shape: S, isInteractive: Bool = false) -> some View {
        if #available(iOS 26, *) {
            glassEffect(.regular.interactive(isInteractive), in: shape)
        } else {
            background(.regularMaterial, in: shape)
        }
    }
}

private extension View {
    /// A system font whose size animates frame by frame. A plain `.font`
    /// change snaps to the new size.
    func animatableFont(size: CGFloat, weight: Font.Weight = .regular) -> some View {
        modifier(AnimatableFont(size: size, weight: weight))
    }
}

private struct AnimatableFont: ViewModifier, Animatable {
    var size: CGFloat
    let weight: Font.Weight

    var animatableData: CGFloat {
        get { size }
        set { size = newValue }
    }

    func body(content: Content) -> some View {
        content.font(.voyageText(size, weight: weight))
    }
}
