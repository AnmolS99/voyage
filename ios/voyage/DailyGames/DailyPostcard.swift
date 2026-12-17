import SwiftUI
import UniformTypeIdentifiers

struct DailyPostcard: Equatable {
    struct Row: Equatable {
        let name: String
        let score: String
        let streak: String
    }

    let day: String
    let date: String
    let code: String
    let country: String
    let place: String
    let rows: [Row]

    var text: String {
        (["Voyage Daily · \(date)", "\(place), \(country)"]
            + rows.map { "\($0.name) · \($0.score) · \($0.streak)" }
            + [DailyStrings.shareLink]).joined(separator: "\n")
    }

    // Same ISO order and calendar stride as web/src/scripts/journey.ts.
    static func destination(day: String, codes: [String]) -> String? {
        guard let number = DailyDate.dayNumber(day), !codes.isEmpty else { return nil }
        let step = codes.count.isMultiple(of: 79) ? 1 : 79
        return codes[((number * step) % codes.count + codes.count) % codes.count]
    }

    @MainActor
    static func earned(on day: String, hub: DailyHub) -> DailyPostcard? {
        var rows: [Row] = []
        for game in [DailyGame.shortestRoute, .trivia, .hotOrCold] {
            guard let outcome = hub.store.outcome(of: game, on: day),
                  let score = hub.scoreText(for: outcome, of: game) else { return nil }
            let count = hub.store.streak(of: game, today: day).current
            rows.append(Row(name: DailyStrings.name(of: game), score: score,
                            streak: count > 0 ? "\(count)-day streak" : "No streak"))
        }
        guard let code = destination(day: day, codes: JourneyArt.codes),
              let place = JourneyArt.place(for: code),
              let country = CountryDataCache.shared.countryWithIsoCode(code)?.name,
              let number = DailyDate.dayNumber(day) else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_GB")
        formatter.timeZone = TimeZone(secondsFromGMT: 0)
        formatter.dateFormat = "d MMMM yyyy"
        let date = formatter.string(from: Date(timeIntervalSince1970: Double(number) * 86400))
        return DailyPostcard(day: day, date: date, code: code, country: country, place: place, rows: rows)
    }
}

struct DailyPostcardButton: View {
    let hub: DailyHub
    let day: String
    let isDarkMode: Bool
    @State private var showing = false

    var body: some View {
        if let card = DailyPostcard.earned(on: day, hub: hub) {
            let art = JourneyArt.image(for: card.code, isDarkMode: false)
                ?? JourneyArt.image(for: card.code, isDarkMode: true)
            Button { showing = true } label: {
                HStack(spacing: 14) {
                    if let art {
                        Image(uiImage: art).resizable().scaledToFill().frame(width: 58, height: 44)
                            .clipped().border(.white, width: 3).rotationEffect(.degrees(-6))
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Postcard earned").font(.voyageText(13, weight: .semibold))
                            .foregroundStyle(AppColors.postcardAccent)
                        Text("Preview your postcard").font(.voyageText(16, weight: .semibold))
                    }
                    Spacer(minLength: 0)
                    Image(systemName: "arrow.right")
                }
                .foregroundStyle(AppColors.textPrimaryLight)
                .multilineTextAlignment(.leading)
                .padding(16)
                .background(AppColors.backgroundLightBottom, in: RoundedRectangle(cornerRadius: 18))
            }
            .buttonStyle(.pressable)
            .sheet(isPresented: $showing) {
                PostcardPreview(card: card, art: art, isDarkMode: isDarkMode)
            }
        }
    }
}

private struct PostcardPNG: FileDocument, Transferable {
    let data: Data
    static let readableContentTypes: [UTType] = [.png]
    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { (image: PostcardPNG) in image.data }
    }
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents else { throw CocoaError(.fileReadCorruptFile) }
        self.data = data
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

private struct PostcardPreview: View {
    let card: DailyPostcard
    let art: UIImage?
    let isDarkMode: Bool
    @Environment(\.dismiss) private var dismiss
    @State private var square = false
    @State private var image: UIImage?
    @State private var png: PostcardPNG?
    @State private var exporting = false
    @State private var failed = false
    @State private var copied = false
    @State private var rendering = true

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if let art {
                        Picker("Image shape", selection: $square) {
                            Text("Portrait").tag(false)
                            Text("Square").tag(true)
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: square, initial: true) {
                            let renderer = ImageRenderer(content: PostcardArtwork(card: card, art: art, square: square)
                                .environment(\.layoutDirection, .leftToRight))
                            renderer.scale = 1
                            image = renderer.uiImage
                            png = image?.pngData().map(PostcardPNG.init(data:))
                            rendering = false
                        }
                    }
                    if let image, let png {
                        let preview = Image(uiImage: image)
                        preview.resizable().scaledToFit().clipShape(RoundedRectangle(cornerRadius: 12))
                            .accessibilityLabel(card.text)
                        HStack(spacing: 10) {
                            ShareLink(item: png, preview: SharePreview("Voyage Daily", image: preview)) {
                                Label("Share", systemImage: "square.and.arrow.up")
                            }
                            Button { exporting = true } label: { Label("Save PNG", systemImage: "arrow.down.to.line") }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(AppColors.buttonColor)
                        .controlSize(.regular)
                        .frame(minHeight: 44)
                        .font(.voyageText(15, weight: .semibold))
                    } else if art != nil && rendering {
                        ProgressView()
                    } else {
                        Text(card.text).font(.voyageText(16)).textSelection(.enabled)
                        ShareLink(item: card.text) { Text("Share text") }
                    }
                    Button(copied ? "Copied" : "Copy text") {
                        UIPasteboard.general.string = card.text
                        copied = true
                    }
                    .font(.voyageText(16, weight: .semibold))
                    .frame(minHeight: 44)
                    Text("Only the destination, date, scores and streaks are shared.")
                        .font(.voyageText(14)).multilineTextAlignment(.center)
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
                .frame(maxWidth: 440)
                .padding(20)
                .frame(maxWidth: .infinity)
            }
            .background(AppColors.pageBackground(isDarkMode: isDarkMode))
            .navigationTitle("Your daily postcard")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { CloseToolbarItem(isDarkMode: isDarkMode, placement: .topBarTrailing) { dismiss() } }
            .fileExporter(isPresented: $exporting, document: png, contentType: .png,
                          defaultFilename: "voyage-\(card.day)-\(square ? "square" : "portrait")") { result in
                if case .failure = result { failed = true }
            }
            .alert("Couldn’t save postcard", isPresented: $failed) { Button("OK") {} }
        }
    }
}

struct PostcardArtwork: View {
    let card: DailyPostcard
    let art: UIImage
    let square: Bool

    var body: some View {
        let height: CGFloat = square ? 1080 : 1350
        VStack(spacing: 0) {
            Image(uiImage: art).resizable().scaledToFill()
                .frame(width: 1080, height: height - 580).clipped()
                .overlay(alignment: .bottomLeading) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(card.country).font(.voyageDisplay(98, weight: .medium))
                        Text(card.place).font(.voyageText(36, weight: .semibold))
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 58).padding(.bottom, 38)
                    .frame(width: 1080, height: 330, alignment: .bottomLeading)
                    .background(LinearGradient(colors: [.clear, AppColors.postcardShade.opacity(0.88)],
                                               startPoint: .top, endPoint: .bottom))
                }
            HStack {
                Text("DAILY  /  3 OF 3").foregroundStyle(AppColors.postcardAccent)
                Spacer()
                Text(card.date)
            }
            .font(.voyageText(32, weight: .semibold))
            .padding(.horizontal, 58).frame(height: 108)
            ForEach(card.rows, id: \.name) { row in
                HStack {
                    VStack(alignment: .leading, spacing: 5) {
                        Text(row.name).font(.voyageText(38, weight: .semibold)).foregroundStyle(AppColors.textPrimaryLight)
                        Text(row.score).font(.voyageText(33))
                    }
                    Spacer(minLength: 20)
                    Text(row.streak).font(.voyageText(30, weight: .semibold))
                        .foregroundStyle(row.streak == "No streak" ? AppColors.textSecondaryLight : AppColors.postcardAccent)
                }
                .frame(height: 120)
                .overlay(alignment: .top) { AppColors.trackLight.frame(height: 2) }
                .padding(.horizontal, 58)
            }
            HStack {
                if let mark = UIImage(named: "voyage-wordmark") {
                    Image(uiImage: mark.withTintColor(UIColor(AppColors.textPrimaryLight), renderingMode: .alwaysOriginal))
                        .resizable().frame(width: 204, height: 66)
                }
                Spacer()
                Text("myvoyage.app/daily").font(.voyageText(32, weight: .semibold))
            }
            .padding(.horizontal, 58).frame(height: 112).background(AppColors.backgroundLightBottom)
        }
        .lineLimit(1).minimumScaleFactor(0.25)
        .foregroundStyle(AppColors.textSecondaryLight)
        .frame(width: 1080, height: height)
        .background(AppColors.backgroundLightTop)
    }
}
