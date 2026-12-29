import SwiftUI

/// The row on top of the country's card: it asks when you were there, and then
/// says the visit is saved. Android `VisitPrompt`.
struct VisitPrompt: View {
    let country: String
    /// The visit just saved, if there is one.
    let saved: Visit?
    let onAdd: () -> Void
    let onEdit: (Visit) -> Void

    var body: some View {
        HStack(spacing: 10) {
            ZStack(alignment: .leading) {
                if let saved {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(VisitStrings.saved)
                            .font(.voyageDisplay(19))
                        Text(saved.period)
                            .font(.voyageText(14, weight: .medium))
                            .foregroundStyle(.secondary)
                    }
                    .transition(.opacity)
                    .accessibilityElement(children: .combine)
                } else {
                    VisitQuestion(country: country)
                        .transition(.opacity)
                }
            }
            .lineLimit(1)
            .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                if let saved { onEdit(saved) } else { onAdd() }
            } label: {
                Text(saved == nil ? VisitStrings.promptAction : VisitStrings.editAction)
                    .font(.voyageText(15, weight: .semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 16)
                    .frame(height: 36)
                    .background(AppColors.buttonColor.gradient, in: Capsule())
                    .padding(.vertical, 4)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.pressable)
            .accessibilityLabel(saved == nil ? VisitStrings.add : VisitStrings.edit)
        }
        .frame(minHeight: 44)
    }
}

/// The question with the country in it, or without for a name too long for the line.
struct VisitQuestion: View {
    let country: String

    var body: some View {
        ViewThatFits(in: .horizontal) {
            ForEach(VisitStrings.prompts(for: country), id: \.self) { Text($0) }
        }
        .font(.voyageDisplay(19))
        .lineLimit(1)
    }
}
