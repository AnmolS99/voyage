import SwiftUI
import UIKit

/// Shortest Route on the daily hub.
struct ShortestRouteDailyGame: PlayableDailyGame {
    let game = DailyGame.shortestRoute
    let answerIsLong = true

    private var graph: CountryGraph { CountryDataCache.shared.countryGraph }

    func scoreText(for outcome: DailyOutcome) -> String {
        ShortestRouteGame.scoreText(for: outcome)
    }

    /// Every solved score has a bar of its own: Perfect, +0, …, +5.
    func bucketLabels(floors: [Int]) -> [String] {
        floors.map { scoreText(for: DailyOutcome(score: $0, solved: true)) } + [DailyStats.failureLabel]
    }

    func shareSummary(for outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String {
        guard let route = ShortestRouteGame.Puzzle(puzzle) else { return scoreText(for: outcome) }
        return ShortestRouteGame.shareSummary(for: outcome, puzzle: route, guesses: progress.guesses, hintsUsed: progress.hintsUsed, graph: graph)
    }

    /// The player's route, start to end: "Portugal → Spain → France → Germany → Poland".
    /// Without one, a shortest route through the most of their guesses.
    func answer(in puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String? {
        guard let route = ShortestRouteGame.Puzzle(puzzle) else { return nil }
        let game = ShortestRouteGame(puzzle: route, guesses: progress.guesses, graph: graph)
        return game.revealRoute
            .map { CountryDataCache.shared.countryWithIsoCode($0)?.name ?? $0 }
            .joined(separator: " → ")
    }

    func resultLine(for outcome: DailyOutcome, progress: DailyGamesStore.Progress) -> String {
        let hints = progress.guesses.isEmpty ? nil : ShortestRouteGame.hintCount(progress.hintsUsed)
        return DailyStrings.ShortestRoute.resultLine(ShortestRouteGame.resultLine(for: outcome, hints: hints))
    }

    func playView(puzzle: DailyPuzzle, session: DailyGameSession, globe: GlobeState) -> AnyView {
        guard let route = ShortestRouteGame.Puzzle(puzzle) else { return AnyView(EmptyView()) }
        return AnyView(ShortestRouteGameView(puzzle: route, session: session, mainState: globe))
    }
}

/// Get from the start to the end by naming the countries in between. Only the
/// start, the end and the guesses are outlined, each guess filled by how far it
/// is from a shortest route. Runs on its own in-memory `GlobeState`. Android
/// `ShortestRouteGameScreen`.
struct ShortestRouteGameView: View {
    let session: DailyGameSession

    @State private var game: ShortestRouteGame
    @State private var gameGlobe: GlobeState
    @State private var searchText = ""
    @State private var banner: Banner?
    @State private var aspect: CGFloat?
    @State private var isSearchFocused = false
    @Environment(\.dismiss) private var dismiss

    private let isDarkMode: Bool
    private let cache = CountryDataCache.shared
    private let suggestions = CountrySearchIndex<String>.countryNames()

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var stopLabel: String?
    @State private var revealTask: Task<Void, Never>?

    /// The suggestion list's cap, lower than other games' so the keyboard,
    /// list and top bar leave some globe in view. Android
    /// `SUGGESTIONS_MAX_HEIGHT` in `ShortestRouteGameScreen`.
    private static let suggestionsMaxHeight: CGFloat = 140

    private struct Banner: Equatable {
        let text: String
        let color: Color
    }

    init(puzzle: ShortestRouteGame.Puzzle, session: DailyGameSession, mainState: GlobeState) {
        self.session = session
        isDarkMode = mainState.isDarkMode
        _game = State(initialValue: ShortestRouteGame(
            puzzle: puzzle,
            guesses: session.progress.guesses,
            hintsUsed: session.progress.hintsUsed,
            revealed: session.progress.revealed,
            graph: CountryDataCache.shared.countryGraph
        ))
        let globe = GlobeState.forGame(matching: mainState)
        globe.hidesEarth = true
        globe.outlinedCountries = []
        _gameGlobe = State(initialValue: globe)
    }

    var body: some View {
        ZStack {
            GlobeBackdrop(isDarkMode: isDarkMode)

            GlobeView(globeState: gameGlobe, onCountryTapped: { _ in })
                .ignoresSafeArea(.container)
                .simultaneousGesture(TapGesture().onEnded {
                    if isSearchFocused {
                        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                    }
                })

            VStack(spacing: 10) {
                topBar
                if game.outcome == nil && game.hasUsed(.initials) {
                    initialsPill
                }
                Spacer()
                if let banner {
                    SweepFeedbackBanner(text: banner.text, color: banner.color) {
                        self.banner = nil
                    }
                }
                if game.outcome == nil && showsGuessCard {
                    guessCard
                }
                if game.outcome == nil {
                    // Hidden while typing, to give the globe back the room.
                    if !isSearchFocused {
                        hintRow
                            .riseFromBottomTransition()
                    }
                    ChallengeSearchField(
                        searchText: $searchText,
                        suggestions: suggestions,
                        guessedItems: Set(game.guesses.map(name(of:))),
                        isDarkMode: isDarkMode,
                        usesGlass: true,
                        onFocusChange: { focused in
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                                isSearchFocused = focused
                            }
                        },
                        placeholder: DailyStrings.ShortestRoute.placeholder,
                        suggestionsMaxHeight: Self.suggestionsMaxHeight,
                        onSubmit: { text in
                            submit(text)
                            searchText = ""
                        }
                    )
                    .submitLabel(.send)
                    .onSubmit {
                        guard !searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
                        submit(searchText)
                        searchText = ""
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 24)
            .animation(.spring(response: 0.3, dampingFraction: 0.8), value: banner)
        }
        .onGeometryChange(for: CGSize.self, of: \.size) { size in
            guard aspect == nil, size.width > 0, size.height > 0 else { return }
            aspect = size.width / size.height
            frame([game.puzzle.start, game.puzzle.end])
        }
        .onAppear(perform: paintGlobe)
        .onDisappear {
            revealTask?.cancel()
            if let outcome = game.outcome { finish(outcome) }
        }
        .preferredColorScheme(isDarkMode ? .dark : .light)
    }

    // MARK: - Playing

    private func submit(_ text: String) {
        let typed = suggestions.guessToSubmit(for: text)
        guard let code = cache.countryNamed(typed)?.flagCode else {
            reject(DailyStrings.unknownCountry(text.trimmingCharacters(in: .whitespaces)))
            return
        }
        switch game.guess(code) {
        case .rejected(.unknown):
            reject(DailyStrings.unknownCountry(typed))
        case .rejected(.alreadyGuessed):
            reject(DailyStrings.alreadyGuessed(typed))
        case .rejected(.startOrEnd):
            reject(DailyStrings.ShortestRoute.startOrEnd(typed))
        case .rejected(.gameOver):
            break
        case .guessed:
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            banner = nil
            paintGlobe()
            fly(to: code)
            save()
        case .solved, .outOfGuesses:
            if let outcome = game.outcome { end(outcome) }
        }
    }

    private func use(_ hint: ShortestRouteGame.Hint) {
        guard game.use(hint) else { return }
        UISelectionFeedbackGenerator().selectionChanged()
        paintGlobe()
        if hint == .nextCountry, let revealed = game.revealed {
            fly(to: revealed)
        }
        save()
    }

    private func save() {
        session.save(guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed)
    }

    private func end(_ outcome: DailyOutcome) {
        if outcome.solved { UINotificationFeedbackGenerator().notificationOccurred(.success) }
        banner = nil
        let stops = game.revealRoute
        gameGlobe.outlinedCountries = game.hasUsed(.allOutlines) ? nil : []
        gameGlobe.deselectCountry(resumeAutoRotation: false)
        gameGlobe.countryHighlightColors = [:]
        frame(stops)
        revealTask = Task {
            do {
                if !reduceMotion { try await Task.sleep(for: .milliseconds(650)) }
                for (index, code) in stops.enumerated() {
                    if !reduceMotion {
                        stopLabel = "\(index + 1) / \(stops.count) · \(name(of: code))"
                        show(code, in: AppColors.routeUI[1])
                        try await Task.sleep(for: .milliseconds(min(460, 4500 / stops.count)))
                    }
                    show(code, in: routeColor(code))
                }
                stopLabel = nil
                banner = Banner(text: ShortestRouteGame.scoreText(for: outcome), color: outcome.solved ? AppColors.route[0] : AppColors.challengeWrong)
                try await Task.sleep(for: .milliseconds(1200))
                finish(outcome)
            } catch { return }
        }
    }

    private func show(_ code: String, in color: UIColor) {
        gameGlobe.countryHighlightColors[name(of: code)] = color
        gameGlobe.outlinedCountries?.insert(name(of: code))
    }

    private func routeColor(_ code: String) -> UIColor {
        code == game.puzzle.start || code == game.puzzle.end ? AppColors.routeEndsUI : AppColors.routeUI[0]
    }

    private func finish(_ outcome: DailyOutcome) {
        session.finish(guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed,
                       graphVersion: cache.countryGraph.version, outcome: outcome)
    }

    /// Refused without costing a guess.
    private func reject(_ text: String) {
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
        banner = Banner(text: text, color: AppColors.challengeWrong)
    }

    // MARK: - Globe

    private func paintGlobe() {
        let puzzle = game.puzzle
        var colors = [name(of: puzzle.start): AppColors.routeEndsUI, name(of: puzzle.end): AppColors.routeEndsUI]
        for code in game.guesses {
            colors[name(of: code)] = AppColors.routeUI[game.detour(of: code)]
        }
        if let hinted = game.hinted {
            colors[name(of: hinted)] = AppColors.routeEndsUI
            gameGlobe.selectCountry(name(of: hinted))
        } else {
            gameGlobe.deselectCountry(resumeAutoRotation: false)
        }
        gameGlobe.countryHighlightColors = colors
        gameGlobe.outlinedCountries = game.hasUsed(.allOutlines) ? nil : Set(colors.keys)
    }

    /// Fits the camera to all of `codes`.
    private func frame(_ codes: [String]) {
        guard let aspect else { return }
        let foci = codes.compactMap { CountryHitTester.shared.focus(of: name(of: $0)) }
        guard let first = foci.first else { return }
        let all = foci.dropFirst().reduce(first, CountryFocus.enclosing)
        let distance = GlobeCamera.distanceToFit(radiusDegrees: all.radiusDegrees, latitude: all.lat, aspect: Double(aspect))
        gameGlobe.flyTo(.init(lat: all.lat, lon: all.lon, distance: distance))
    }

    /// Follows the guesses at the current zoom.
    private func fly(to code: String) {
        guard let center = CountryHitTester.shared.center(of: name(of: code)) else { return }
        gameGlobe.flyTo(.init(lat: center.lat, lon: center.lon, distance: nil))
    }

    private func name(of code: String) -> String {
        cache.countryWithIsoCode(code)?.name ?? code
    }

    // MARK: - HUD

    private var prompt: String {
        DailyStrings.ShortestRoute.prompt(from: name(of: game.puzzle.start), to: name(of: game.puzzle.end))
    }

    private var flagPrompt: String {
        DailyStrings.ShortestRoute.flagPrompt(from: flagEmojiFromCode(game.puzzle.start), to: flagEmojiFromCode(game.puzzle.end))
    }

    /// The field goes away with the game, so it may never report losing focus.
    private var showsFlags: Bool { isSearchFocused && game.outcome == nil }

    private var topBar: some View {
        HStack(spacing: 12) {
            SweepHUDButton(icon: "xmark", isDarkMode: isDarkMode, size: ChallengeSearchField.fieldHeight) {
                dismiss()
            }
            GlassPill(isDarkMode: isDarkMode) {
                VStack(spacing: 2) {
                    Text(showsFlags ? flagPrompt : prompt)
                        .font(.voyageDisplay(showsFlags ? 22 : 17))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .accessibilityLabel(prompt)
                    Text(stopLabel ?? game.outcome.map(ShortestRouteGame.scoreText(for:)) ?? DailyStrings.guessesLeft(game.guessesLeft))
                        .font(.voyageText(13, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(AppColors.buttonColor)
                }
                .padding(.horizontal, 18)
                .frame(maxWidth: showsFlags ? nil : .infinity)
                .frame(height: ChallengeSearchField.fieldHeight + 8)
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
        }
    }

    /// The initials of the route's countries, start's side first: "S · F · G".
    private var initialsPill: some View {
        GlassPill(isDarkMode: isDarkMode) {
            Text(game.route.map { ShortestRouteGame.initials(of: name(of: $0)) }.joined(separator: " · "))
                .font(.voyageText(15, weight: .semibold))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
        }
        .transition(.opacity)
    }

    private var showsReveal: Bool { game.canGiveUp && !isSearchFocused }
    private var showsGuessCard: Bool { !game.guesses.isEmpty || showsReveal }

    /// The guesses, and Reveal answer, which like the hints hides while typing.
    private var guessCard: some View {
        VStack(spacing: 0) {
            if !game.guesses.isEmpty {
                guessStrip
            }
            if showsReveal {
                RevealAnswerButton(isDarkMode: isDarkMode) {
                    if let outcome = game.giveUp() { end(outcome) }
                }
                .padding(.vertical, game.guesses.isEmpty ? 4 : 0)
                .padding(.bottom, 6)
            }
        }
        .modifier(GlassCard(isDarkMode: isDarkMode))
    }

    /// Every guess so far, oldest first, scrolled to the newest.
    private var guessStrip: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(game.guesses, id: \.self) { code in
                        HStack(spacing: 6) {
                            Circle()
                                .fill(AppColors.route[game.detour(of: code)])
                                .frame(width: 10, height: 10)
                            Text(name(of: code))
                                .font(.voyageDisplay(15))
                                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                                .lineLimit(1)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .id(code)
                    }
                }
                .padding(6)
            }
            .onAppear { proxy.scrollTo(game.guesses.last, anchor: .trailing) }
            .onChange(of: game.guesses) { _, guesses in
                withAnimation { proxy.scrollTo(guesses.last, anchor: .trailing) }
            }
        }
    }

    private var hintRow: some View {
        HStack(spacing: 8) {
            hintButton(.nextCountry, icon: "scope", label: DailyStrings.ShortestRoute.nextCountry)
            hintButton(.allOutlines, icon: "map", label: DailyStrings.ShortestRoute.allOutlines)
            hintButton(.initials, icon: "textformat", label: DailyStrings.ShortestRoute.initials)
        }
    }

    private func hintButton(_ hint: ShortestRouteGame.Hint, icon: String, label: String) -> some View {
        let used = game.hasUsed(hint)
        return Button { use(hint) } label: {
            GlassPill(isDarkMode: isDarkMode) {
                HStack(spacing: 5) {
                    Image(systemName: used ? "checkmark" : icon)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(AppColors.buttonColor)
                    Text(label)
                        .font(.voyageText(13, weight: .semibold))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity)
            }
            .opacity(used ? 0.5 : 1)
        }
        .buttonStyle(.pressable)
        .disabled(used)
    }
}
