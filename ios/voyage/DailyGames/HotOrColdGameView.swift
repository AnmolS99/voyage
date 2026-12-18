import SwiftUI
import UIKit

/// Hot or Cold on the daily hub.
struct HotOrColdDailyGame: PlayableDailyGame {
    let game = DailyGame.hotOrCold

    func scoreText(for outcome: DailyOutcome) -> String {
        HotOrColdGame.scoreText(for: outcome)
    }

    func shareSummary(for outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String {
        guard let answer = HotOrColdGame.answer(in: puzzle) else { return scoreText(for: outcome) }
        return HotOrColdGame.shareSummary(for: outcome, answer: answer, guesses: progress.guesses, distanceKm: CountryDataCache.shared.borderDistanceKm)
    }

    func answer(in puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String? {
        guard let code = HotOrColdGame.answer(in: puzzle),
              let name = CountryDataCache.shared.countryWithIsoCode(code)?.name else { return nil }
        return "\(name) \(flagEmojiFromCode(code))"
    }

    func playView(puzzle: DailyPuzzle, session: DailyGameSession, globe: GlobeState) -> AnyView {
        AnyView(HotOrColdGameView(puzzle: puzzle, session: session, mainState: globe))
    }
}

/// Find today's country on the globe: each guess is filled by how close it is,
/// and listed with its distance. Runs on its own in-memory `GlobeState`, like
/// Click the Country. Android `HotOrColdGameScreen`.
struct HotOrColdGameView: View {
    let session: DailyGameSession

    @State private var game: HotOrColdGame
    @State private var gameGlobe: GlobeState
    @State private var banner: String?
    @Environment(\.dismiss) private var dismiss

    private let isDarkMode: Bool
    private let cache = CountryDataCache.shared

    /// Long enough for the flight to the answer (`GlobeView`'s 0.8 s) to land.
    private static let flightSeconds = 0.9
    /// How long the found answer stays on the globe before the result.
    private static let revealSeconds = 1.8

    init(puzzle: DailyPuzzle, session: DailyGameSession, mainState: GlobeState) {
        self.session = session
        isDarkMode = mainState.isDarkMode
        _game = State(initialValue: HotOrColdGame(
            answer: HotOrColdGame.answer(in: puzzle) ?? "",
            guesses: session.progress.guesses,
            distanceKm: CountryDataCache.shared.borderDistanceKm
        ))
        let globe = GlobeState.forGame(matching: mainState)
        globe.hidesEarth = true
        globe.gameLandColor = AppColors.gameLand
        _gameGlobe = State(initialValue: globe)
    }

    var body: some View {
        ZStack {
            GlobeBackdrop(isDarkMode: isDarkMode)

            GlobeView(globeState: gameGlobe, onCountryTapped: handleTap)
                .ignoresSafeArea()

            VStack(spacing: 12) {
                topBar
                Spacer()
                if let banner {
                    SweepFeedbackBanner(text: banner, color: game.outcome?.solved == true ? AppColors.hotOrColdAnswer : AppColors.challengeWrong) {
                        self.banner = nil
                    }
                } else if game.pendingGuess != nil {
                    confirmHint
                }
                guessCard
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 24)
            .animation(.spring(response: 0.3, dampingFraction: 0.8), value: banner)
            .animation(.spring(response: 0.3, dampingFraction: 0.8), value: game.pendingGuess)
        }
        .onAppear {
            for guess in game.guesses {
                gameGlobe.setCountryHighlight(AppColors.heatUI[guess.step], for: name(of: guess.code))
            }
        }
        .preferredColorScheme(isDarkMode ? .dark : .light)
    }

    // MARK: - Playing

    private func handleTap(on country: String) {
        guard let code = cache.countryNamed(country)?.flagCode else { return }
        switch game.tap(code) {
        case .marked:
            // Only outline it: flying to the tap would move the country out
            // from under the finger before the confirming tap.
            UISelectionFeedbackGenerator().selectionChanged()
            gameGlobe.selectCountry(country, center: nil)
        case .guessed(let guess):
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            gameGlobe.deselectCountry(resumeAutoRotation: false)
            gameGlobe.setCountryHighlight(AppColors.heatUI[guess.step], for: country)
            session.save(guesses: game.codes)
        case .solved:
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            if let outcome = game.outcome { reveal(outcome) }
        case .ignored:
            break
        }
    }

    /// Shows the answer, flies to it, and hands over to the result.
    private func reveal(_ outcome: DailyOutcome) {
        let answer = name(of: game.answer)
        gameGlobe.setCountryHighlight(AppColors.hotOrColdAnswerUI, for: answer)
        gameGlobe.selectCountry(answer, center: CountryHitTester.shared.center(of: answer))
        banner = outcome.solved ? HotOrColdGame.scoreText(for: outcome) : DailyStrings.itWas(answer)
        let codes = game.codes
        Task {
            try? await Task.sleep(for: .seconds(Self.flightSeconds))
            gameGlobe.deselectCountry(resumeAutoRotation: false)
            try? await Task.sleep(for: .seconds(Self.revealSeconds))
            session.finish(guesses: codes, outcome: outcome)
        }
    }

    private func name(of code: String) -> String {
        cache.countryWithIsoCode(code)?.name ?? code
    }

    // MARK: - HUD

    private var topBar: some View {
        HStack(spacing: 12) {
            SweepHUDButton(icon: "xmark", isDarkMode: isDarkMode, size: ChallengeSearchField.fieldHeight) {
                dismiss()
            }
            Spacer()
            GlassPill(isDarkMode: isDarkMode) {
                HStack(spacing: 10) {
                    Text(DailyStrings.HotOrCold.prompt)
                        .font(.voyageDisplay(17))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                    if !game.guesses.isEmpty {
                        Text("\(game.guesses.count)")
                            .font(.voyageText(15, weight: .semibold))
                            .monospacedDigit()
                            .foregroundStyle(AppColors.buttonColor)
                    }
                }
                .padding(.horizontal, 18)
                .frame(height: ChallengeSearchField.fieldHeight)
            }
        }
    }

    private var confirmHint: some View {
        GlassPill(isDarkMode: isDarkMode) {
            HStack(spacing: 6) {
                Image(systemName: "hand.tap.fill")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(AppColors.buttonColor)
                Text(DailyStrings.HotOrCold.confirm)
                    .font(.voyageText(14, weight: .semibold))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
        }
        .riseFromBottomTransition()
    }

    /// The closest guesses and the newest (`HotOrColdGame.listed`), and Reveal answer:
    /// only as tall as what it shows, so the globe keeps the screen.
    private var guessCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            if game.guesses.isEmpty {
                Text(DailyStrings.HotOrCold.start)
                    .font(.voyageText(14))
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                    .frame(maxWidth: .infinity)
            } else {
                VStack(spacing: 4) {
                    ForEach(game.listed, id: \.code) { guess in
                        guessRow(guess, isNewest: guess.code == game.guesses.last?.code)
                    }
                }

            }

            if game.canGiveUp {
                RevealAnswerButton(isDarkMode: isDarkMode) {
                    if let outcome = game.giveUp() { reveal(outcome) }
                }
            }
        }
        .padding(12)
        .modifier(GlassCard(isDarkMode: isDarkMode))
    }

    private func guessRow(_ guess: HotOrColdGame.Guess, isNewest: Bool) -> some View {
        let isAnswer = guess.code == game.answer
        return HStack(spacing: 10) {
            Circle()
                .fill(isAnswer ? AppColors.hotOrColdAnswer : AppColors.heat[guess.step])
                .frame(width: 12, height: 12)
            Text(name(of: guess.code))
                .font(.voyageDisplay(16))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                .lineLimit(1)
            Spacer()
            Text(guess.km == 0 ? DailyStrings.HotOrCold.neighbour : DailyStrings.HotOrCold.km(guess.km))
                .font(.voyageText(14, weight: isNewest ? .semibold : .regular))
                .monospacedDigit()
                .foregroundStyle(isNewest ? AppColors.textPrimary(isDarkMode: isDarkMode) : AppColors.textSecondary(isDarkMode: isDarkMode))
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .background(isNewest ? AppColors.buttonColor.opacity(0.12) : .clear, in: RoundedRectangle(cornerRadius: 10))
    }
}

/// Ends a daily game unsolved, once the player confirms it. Android `RevealAnswerButton`.
struct RevealAnswerButton: View {
    let isDarkMode: Bool
    let onReveal: () -> Void

    @State private var isConfirming = false

    var body: some View {
        Button { isConfirming = true } label: {
            Text(DailyStrings.revealAnswer)
                .font(.voyageText(14, weight: .semibold))
                .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .confirmationDialog(DailyStrings.revealTitle, isPresented: $isConfirming, titleVisibility: .visible) {
            Button(DailyStrings.revealAnswer, role: .destructive, action: onReveal)
            Button(DailyStrings.keepPlaying, role: .cancel) {}
        } message: {
            Text(DailyStrings.revealMessage)
        }
    }
}

/// `GlassPill`'s look for a rounded card, for the daily games' HUDs.
struct GlassCard: ViewModifier {
    let isDarkMode: Bool

    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.glassEffect(in: RoundedRectangle(cornerRadius: 20))
        } else {
            content.background(RoundedRectangle(cornerRadius: 20).fill(AppColors.cardBackground(isDarkMode: isDarkMode).opacity(0.9)))
        }
    }
}
