import PhotosUI
import SwiftUI

/// Everything a visit is made of, in the dock's strip and in `VisitEditorView`.
/// Android `VisitForm`.
struct VisitForm: View {
    @Binding var draft: VisitDraft
    let onSave: () -> Void

    static let inset: CGFloat = 16
    private static let tileSize: CGFloat = 76

    @State private var picked: [PhotosPickerItem] = []
    @State private var isAddingPhotos = false
    @State private var photoFailed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            VisitDatePicker(dates: $draft.dates)
            words
                .padding(.top, 10)
                .folded(draft.dates.step == .days)
            photos
                .padding(.top, 12)
            saveButton
                .padding(.top, 14)
        }
        .padding(.horizontal, Self.inset)
        .padding(.top, 2)
        .padding(.bottom, 14)
        .animation(CountriesDock.morph(opening: true, reduceMotion: reduceMotion), value: draft.dates)
        .animation(.easeOut(duration: 0.2), value: draft.photos)
        .onChange(of: picked) { _, items in
            guard !items.isEmpty else { return }
            picked = []
            Task { await addPhotos(items) }
        }
    }

    private var words: some View {
        VStack(spacing: 10) {
            TextField(VisitStrings.title, text: $draft.title)
                .visitField(.voyageDisplay(19))
            TextField(VisitStrings.note, text: $draft.note, axis: .vertical)
                .lineLimit(2...6)
                .visitField()
        }
    }

    // MARK: - Photos

    private var photos: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                ForEach(draft.photos, id: \.self) { photoTile($0) }
                if draft.photosLeft > 0 { addTile }
            }
            if photoFailed {
                Text(VisitStrings.photoFailed)
                    .font(.voyageText(13))
                    .foregroundStyle(.secondary)
            }
        }
    }

    private func photoTile(_ name: String) -> some View {
        let isCover = name == draft.photos.first
        return Button { draft.makeCover(name) } label: {
            VisitPhoto(name: name)
                .frame(width: Self.tileSize, height: Self.tileSize)
                .overlay(alignment: .bottomLeading) {
                    if isCover {
                        Text(VisitStrings.cover)
                            .font(.voyageText(11, weight: .semibold))
                            .foregroundStyle(AppColors.journeyChipContent)
                            .padding(.horizontal, 7)
                            .frame(height: 20)
                            .background(Capsule().fill(AppColors.postcardShade.opacity(0.55)))
                            .padding(5)
                            .transition(.opacity)
                    }
                }
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(isCover ? VisitStrings.coverPhoto : VisitStrings.makeCover)
        .overlay(alignment: .topTrailing) { removeButton(name) }
    }

    private func removeButton(_ name: String) -> some View {
        Button { draft.removePhoto(name) } label: {
            Image(systemName: "xmark")
                .font(.system(size: 9, weight: .bold))
                .foregroundStyle(AppColors.journeyChipContent)
                .frame(width: 22, height: 22)
                .background(Circle().fill(AppColors.postcardShade.opacity(0.55)))
                .padding(5)
                .contentShape(Rectangle())
        }
        .accessibilityLabel(VisitStrings.removePhoto)
    }

    private var addTile: some View {
        PhotosPicker(selection: $picked, maxSelectionCount: draft.photosLeft, matching: .images) {
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(CountriesDock.subtleFill)
                .frame(width: Self.tileSize, height: Self.tileSize)
                .overlay {
                    if isAddingPhotos {
                        ProgressView()
                    } else {
                        Image(systemName: "photo.badge.plus")
                            .font(.system(size: 20))
                            .foregroundStyle(AppColors.buttonColor)
                    }
                }
        }
        .buttonStyle(.pressable)
        .disabled(isAddingPhotos)
        .accessibilityLabel(VisitStrings.addPhotos)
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

    private var saveButton: some View {
        let canSave = draft.dates.from != nil && !isAddingPhotos
        return Button(action: onSave) {
            Text(VisitStrings.save)
                .font(.voyageText(16, weight: .semibold))
                .foregroundStyle(AppColors.textPrimaryLight)
                .frame(maxWidth: .infinity, minHeight: 48)
                .background(AppColors.buttonColor, in: Capsule())
        }
        .buttonStyle(.pressable)
        .disabled(!canSave)
        .opacity(canSave ? 1 : 0.45)
    }
}

private extension View {
    func visitField(_ font: Font = .voyageText(15, weight: .medium)) -> some View {
        self.font(font)
            .foregroundStyle(.primary)
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(CountriesDock.subtleFill, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}
