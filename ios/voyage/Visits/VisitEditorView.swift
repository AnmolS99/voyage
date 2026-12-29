import SwiftUI

/// The sheet that adds or edits a visit from Explore. Android `VisitEditor`.
struct VisitEditorView: View {
    let globeState: GlobeState
    private let original: VisitDraft
    @State private var draft: VisitDraft
    @State private var confirmingDelete = false
    @Environment(\.dismiss) private var dismiss

    init(globeState: GlobeState, draft: VisitDraft) {
        self.globeState = globeState
        original = draft
        _draft = State(initialValue: draft)
    }

    private var isDark: Bool { globeState.isDarkMode }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("\(globeState.flagForCountry(draft.country)) \(draft.country)")
                        .font(.voyageDisplay(26))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDark))
                        .padding(.horizontal, VisitForm.inset)
                    VisitForm(draft: $draft) {
                        globeState.saveVisit(draft)
                        dismiss()
                    }
                    if !draft.isNew { deleteButton }
                }
                .padding(.vertical, 12)
                .frame(maxWidth: 560)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(AppColors.pageBackground(isDarkMode: isDark))
            .navigationTitle(draft.isNew ? VisitStrings.add : VisitStrings.edit)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                CloseToolbarItem(isDarkMode: isDark, placement: .topBarTrailing) { dismiss() }
            }
        }
        .tint(AppColors.buttonColor)
        .interactiveDismissDisabled(draft != original)
        .preferredColorScheme(globeState.colorScheme)
    }

    private var deleteButton: some View {
        Button(VisitStrings.delete, role: .destructive) { confirmingDelete = true }
            .font(.voyageText(16))
            .foregroundStyle(AppColors.challengeWrong)
            .frame(maxWidth: .infinity, minHeight: 44)
            .alert(VisitStrings.deleteTitle, isPresented: $confirmingDelete) {
                Button(VisitStrings.deleteConfirm, role: .destructive) {
                    globeState.deleteVisit(draft.id)
                    dismiss()
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text(VisitStrings.deleteMessage)
            }
    }
}
