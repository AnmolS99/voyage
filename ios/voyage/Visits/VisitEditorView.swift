import SwiftUI

/// The sheet that adds or edits a visit from Explore. Android `VisitEditor`.
struct VisitEditorView: View {
    let globeState: GlobeState
    private let original: VisitDraft
    @State private var draft: VisitDraft
    @State private var confirmingDelete = false
    @State private var height: CGFloat = 480
    @Environment(\.dismiss) private var dismiss

    init(globeState: GlobeState, draft: VisitDraft) {
        self.globeState = globeState
        original = draft
        _draft = State(initialValue: draft)
    }

    var body: some View {
        VisitForm(
            draft: $draft,
            onClose: { dismiss() },
            onSave: {
                globeState.saveVisit(draft)
                dismiss()
            },
            onDelete: draft.isNew ? nil : { confirmingDelete = true },
            onHeight: { height = $0 }
        )
        .frame(maxWidth: 560)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .presentationDetents([.height(height)])
        .presentationDragIndicator(.hidden)
        .visitSheetBackground()
        .tint(AppColors.buttonColor)
        .interactiveDismissDisabled(draft != original)
        .preferredColorScheme(globeState.colorScheme)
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

private extension View {
    /// Below full height, a sheet is Liquid Glass by itself on iOS 26.
    @ViewBuilder
    func visitSheetBackground() -> some View {
        if #available(iOS 26, *) { self } else { presentationBackground(.regularMaterial) }
    }
}
