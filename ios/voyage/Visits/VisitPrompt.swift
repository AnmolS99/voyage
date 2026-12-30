import SwiftUI

/// The row under the card's buttons: it asks when you were there, and then says the
/// visit is saved. Android `VisitPrompt`.
struct VisitPrompt: View {
    let country: String
    /// The visit just saved, if there is one.
    let saved: Visit?
    let onAdd: () -> Void
    let onEdit: (Visit) -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Button {
            if let saved { onEdit(saved) } else { onAdd() }
        } label: {
            HStack(spacing: 10) {
                ZStack(alignment: .leading) {
                    if let saved {
                        VStack(alignment: .leading, spacing: 1) {
                            Text(VisitStrings.saved)
                                .font(.voyageDisplay(17))
                            Text(saved.period)
                                .font(.voyageText(14, weight: .medium))
                                .foregroundStyle(.secondary)
                        }
                        .transition(.opacity)
                    } else {
                        VisitQuestion(country: country, size: 17)
                            .transition(.opacity)
                    }
                }
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
                action
            }
            .foregroundStyle(.primary)
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityElement(children: .combine)
        .accessibilityHint(saved == nil ? VisitStrings.add : VisitStrings.edit)
    }

    /// Quieter than the solid buttons above it.
    private var action: some View {
        ZStack {
            if saved == nil {
                Image(systemName: "plus")
                    .font(.system(size: 16, weight: .bold))
                    .accessibilityHidden(true)
            } else {
                Text(VisitStrings.editAction)
                    .font(.voyageText(15, weight: .semibold))
                    .padding(.horizontal, 14)
            }
        }
        .foregroundStyle(AppColors.postcardAccent(isDarkMode: colorScheme == .dark))
        .frame(minWidth: 36, minHeight: 36)
        .background(AppColors.buttonColor.opacity(0.2), in: Capsule())
    }
}

/// The question with the country in it, or without for a name too long for the line.
struct VisitQuestion: View {
    let country: String
    var size: CGFloat = 19

    var body: some View {
        ViewThatFits(in: .horizontal) {
            ForEach(VisitStrings.prompts(for: country), id: \.self) { Text($0) }
        }
        .font(.voyageDisplay(size))
        .lineLimit(1)
    }
}
