import SwiftUI

/// The strip behind the dock's card: it asks when you were there, grows into the
/// form, and folds back to say the visit is saved. Android `VisitLedge`.
struct VisitLedge: View {
    enum Mode: Equatable { case hidden, ask, form, saved(cover: String?) }

    let mode: Mode
    let country: String
    @Binding var draft: VisitDraft?
    /// How far the strip reaches in behind the card, which is also its own corner radius.
    let tuck: CGFloat
    let cardRadius: CGFloat
    let showsHeader: Bool
    let maxFormHeight: CGFloat
    let onAdd: () -> Void
    let onSave: (VisitDraft) -> Void
    let onSee: () -> Void

    static let headerHeight: CGFloat = 46

    /// What is still drawn while the strip or the form folds away.
    @State private var lastMode = Mode.ask
    @State private var lastDraft: VisitDraft?
    @State private var formHeight: CGFloat = 0
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var shown: Mode { mode == .hidden ? lastMode : mode }
    private var isSaved: Bool { if case .saved = shown { true } else { false } }
    private var accent: Color { AppColors.postcardAccent(isDarkMode: colorScheme == .dark) }

    var body: some View {
        VStack(spacing: 0) {
            header
                .frame(height: showsHeader ? Self.headerHeight : 0, alignment: .top)
                .clipped()
                .opacity(showsHeader ? 1 : 0)
                .allowsHitTesting(showsHeader)
                .accessibilityHidden(!showsHeader)
            form
        }
        .padding(.bottom, tuck)
        .frame(height: mode == .hidden ? tuck : nil, alignment: .top)
        .background(AppColors.dockLedge(isDarkMode: colorScheme == .dark))
        .clipShape(LedgeShape(tuck: tuck, cardRadius: cardRadius))
        .contentShape(Rectangle())
        .allowsHitTesting(mode != .hidden)
        .accessibilityHidden(mode == .hidden)
        .onChange(of: mode, initial: true) { old, new in
            if new != .hidden { lastMode = new }
            if old == .form, new != .form { UIApplication.shared.endEditing() }
        }
        .onChange(of: draft, initial: true) { _, new in if let new { lastDraft = new } }
    }

    private var header: some View {
        ZStack(alignment: .trailing) {
            Button(action: isSaved ? onSee : onAdd) {
                HStack(spacing: 9) {
                    icon
                    ZStack(alignment: .leading) {
                        ViewThatFits(in: .horizontal) {
                            ForEach(isSaved ? [VisitStrings.saved] : VisitStrings.prompts(for: country), id: \.self) { Text($0) }
                        }
                        .font(.voyageDisplay(17))
                        .id(isSaved)
                        .transition(.opacity)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    HStack(spacing: 4) {
                        Text(isSaved ? VisitStrings.see : VisitStrings.promptAction)
                            .fontWeight(.semibold)
                        Image(systemName: "chevron.right")
                            .font(.system(size: 11, weight: .bold))
                    }
                    .foregroundStyle(accent)
                    .opacity(shown == .form ? 0 : 1)
                }
                .font(.voyageText(15, weight: .medium))
                .foregroundStyle(.primary)
                .lineLimit(1)
                .padding(.leading, 16)
                .padding(.trailing, 14)
                .frame(height: Self.headerHeight)
                .contentShape(Rectangle())
            }
            .buttonStyle(.pressable)
            .allowsHitTesting(shown != .form)

            closeButton
                .opacity(shown == .form ? 1 : 0)
                .allowsHitTesting(shown == .form)
                .accessibilityHidden(shown != .form)
        }
    }

    private var icon: some View {
        ZStack {
            if case .saved(let cover?) = shown {
                VisitPhoto(name: cover)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    .transition(.opacity)
            } else {
                Image(systemName: isSaved ? "checkmark.circle.fill" : "calendar")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(accent)
                    .transition(.opacity)
            }
        }
        .frame(width: 26, height: 26)
    }

    private var closeButton: some View {
        Button { draft = nil } label: {
            Image(systemName: "xmark")
                .font(.system(size: 12, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 30, height: 30)
                .background(Circle().fill(CountriesDock.subtleFill))
                .frame(width: 44, height: Self.headerHeight)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .padding(.trailing, 5)
        .accessibilityLabel("Close")
    }

    private var form: some View {
        let isOpen = mode == .form
        return ScrollView {
            if let current = draft ?? lastDraft {
                VisitForm(draft: editing(current)) { if let draft { onSave(draft) } }
                    .id(current.id)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height in
                        withAnimation(CountriesDock.morph(opening: true, reduceMotion: reduceMotion)) { formHeight = height }
                    }
            }
        }
        .scrollBounceBehavior(.basedOnSize)
        .scrollDismissesKeyboard(.interactively)
        .frame(height: isOpen ? min(formHeight, maxFormHeight) : 0, alignment: .top)
        .clipped()
        .opacity(isOpen ? 1 : 0)
        .allowsHitTesting(isOpen)
        .accessibilityHidden(!isOpen)
    }

    /// Photos can arrive after the form is closed; they must not open it again.
    private func editing(_ current: VisitDraft) -> Binding<VisitDraft> {
        Binding(get: { draft ?? current }, set: { if draft?.id == $0.id { draft = $0 } })
    }
}

/// The strip less the card in front of it, which is glass and would show the strip through.
private struct LedgeShape: Shape {
    let tuck: CGFloat
    var cardRadius: CGFloat

    var animatableData: CGFloat {
        get { cardRadius }
        set { cardRadius = newValue }
    }

    func path(in rect: CGRect) -> Path {
        let below = rect.maxY + 2 * tuck
        let cardTop = rect.maxY - tuck
        let strip = CGRect(x: rect.minX, y: rect.minY, width: rect.width, height: below - rect.minY)
        let card = CGRect(x: rect.minX, y: cardTop, width: rect.width, height: below + tuck - cardTop)
        return Path(roundedRect: strip, cornerRadius: tuck, style: .continuous)
            .subtracting(Path(roundedRect: card, cornerRadius: cardRadius, style: .continuous))
    }
}

extension UIApplication {
    /// Puts the keyboard away, whichever field has it.
    func endEditing() {
        sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}
