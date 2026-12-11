import SwiftUI
import UIKit

/// Trivia on the daily hub.
struct TriviaDailyGame: PlayableDailyGame {
    let game = DailyGame.trivia

    func scoreText(for outcome: DailyOutcome) -> String {
        TriviaGame.scoreText(for: outcome)
    }

    func shareSummary(for outcome: DailyOutcome, puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String {
        guard let trivia = TriviaGame.Puzzle(puzzle) else { return scoreText(for: outcome) }
        return TriviaGame.shareSummary(for: outcome, answer: trivia.answer, guesses: progress.guesses, hintsUsed: progress.hintsUsed)
    }

    /// "France 🇫🇷", or for a capital "La Paz, Bolivia 🇧🇴".
    func answer(in puzzle: DailyPuzzle, progress: DailyGamesStore.Progress) -> String? {
        guard let trivia = TriviaGame.Puzzle(puzzle),
              let country = CountryDataCache.shared.countryWithIsoCode(trivia.country)?.name else { return nil }
        let flag = flagEmojiFromCode(trivia.country)
        return trivia.answerType == .capital ? "\(trivia.answer), \(country) \(flag)" : "\(country) \(flag)"
    }

    func headline(in puzzle: DailyPuzzle) -> String? {
        TriviaGame.Puzzle(puzzle)?.question
    }

    func detail(for progress: DailyGamesStore.Progress) -> String? {
        progress.hintsUsed > 0 ? DailyStrings.Trivia.hintUsed : nil
    }

    func readMore(in puzzle: DailyPuzzle) -> URL? {
        TriviaGame.Puzzle(puzzle)?.source
    }

    func playView(puzzle: DailyPuzzle, session: DailyGameSession, globe: GlobeState) -> AnyView {
        guard let trivia = TriviaGame.Puzzle(puzzle) else { return AnyView(EmptyView()) }
        return AnyView(TriviaGameView(puzzle: trivia, session: session, isDarkMode: globe.isDarkMode))
    }
}

/// Answer the day's question by typing a country or a capital, on a page like
/// the old daily challenge's: the question, a dot per guess, the hint, and the
/// guesses so far. Android `TriviaGameScreen`.
struct TriviaGameView: View {
    let session: DailyGameSession

    @State private var game: TriviaGame
    @State private var searchText = ""
    @State private var rejection: String?
    @Environment(\.dismiss) private var dismiss

    private let isDarkMode: Bool
    private let cache = CountryDataCache.shared
    private let suggestions: CountrySearchIndex<String>
    private let capitals: Set<String>

    /// How long the last guess shows before the result.
    private static let endSeconds = 1.2

    init(puzzle: TriviaGame.Puzzle, session: DailyGameSession, isDarkMode: Bool) {
        self.session = session
        self.isDarkMode = isDarkMode
        capitals = Set(CountryDataCache.shared.countries.flatMap(\.capitalNames))
        suggestions = puzzle.answerType == .capital ? .plain(Array(capitals)) : .countryNames()
        _game = State(initialValue: TriviaGame(puzzle: puzzle, guesses: session.progress.guesses, hintsUsed: session.progress.hintsUsed))
    }

    private var isCapital: Bool { game.puzzle.answerType == .capital }

    var body: some View {
        NavigationStack {
            ZStack {
                AppColors.pageBackground(isDarkMode: isDarkMode)
                    .ignoresSafeArea()

                GuessSearchPage(
                    searchText: $searchText,
                    suggestions: suggestions,
                    guessedItems: Set(game.guesses.map(label(of:))),
                    isDarkMode: isDarkMode,
                    prompt: isCapital ? DailyStrings.Trivia.capitalPlaceholder : DailyStrings.Trivia.countryPlaceholder,
                    onSubmit: submit
                ) {
                    VStack(spacing: 24) {
                        header
                        questionCard
                        attemptIndicators
                        if let rejection {
                            Text(rejection)
                                .font(.voyageText(14, weight: .semibold))
                                .foregroundStyle(AppColors.challengeWrong)
                                .transition(.opacity)
                        }
                        hint
                        if game.canGiveUp {
                            RevealAnswerButton(isDarkMode: isDarkMode, onReveal: reveal)
                        }
                        if !game.guesses.isEmpty {
                            guessList
                        }
                    }
                    .animation(.easeOut(duration: 0.2), value: rejection)
                    .animation(.easeOut(duration: 0.2), value: game.hintShown)
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                CloseToolbarItem(isDarkMode: isDarkMode) { dismiss() }
            }
        }
        .preferredColorScheme(isDarkMode ? .dark : .light)
    }

    // MARK: - Playing

    private func submit(_ typed: String) {
        let entered = typed.trimmingCharacters(in: .whitespaces)
        let guess: String
        if isCapital {
            guard capitals.contains(typed) else {
                reject(DailyStrings.Trivia.unknownCapital(entered))
                return
            }
            guess = typed
        } else {
            guard let code = cache.countryNamed(typed)?.flagCode else {
                reject(DailyStrings.unknownCountry(entered))
                return
            }
            guess = code
        }

        switch game.guess(guess) {
        case .alreadyGuessed:
            reject(DailyStrings.alreadyGuessed(label(of: guess)))
        case .gameOver:
            break
        case .wrong:
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            rejection = nil
            save()
        case .solved, .outOfGuesses:
            rejection = nil
            end()
        }
    }

    private func useHint() {
        guard game.useHint() else { return }
        UISelectionFeedbackGenerator().selectionChanged()
        save()
    }

    private func save() {
        session.save(guesses: game.guesses, hintsUsed: game.hintsUsed)
    }

    /// Lets the last guess show, then hands over to the result.
    private func end() {
        guard let outcome = game.outcome else { return }
        UINotificationFeedbackGenerator().notificationOccurred(outcome.solved ? .success : .error)
        let game = game
        Task {
            try? await Task.sleep(for: .seconds(Self.endSeconds))
            finish(game, outcome)
        }
    }

    /// Straight to the result, which shows the answer.
    private func reveal() {
        if let outcome = game.giveUp() { finish(game, outcome) }
    }

    private func finish(_ game: TriviaGame, _ outcome: DailyOutcome) {
        session.finish(guesses: game.guesses, hintsUsed: game.hintsUsed, outcome: outcome)
    }

    /// Refused without costing a guess.
    private func reject(_ text: String) {
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
        rejection = text
    }

    /// How a guess reads: a country's name, or the capital itself.
    private func label(of guess: String) -> String {
        isCapital ? guess : cache.countryWithIsoCode(guess)?.name ?? guess
    }

    // MARK: - Page

    private var header: some View {
        VStack(spacing: 6) {
            DailyGameBadge(game: .trivia, size: 48)
            Text(DailyStrings.name(of: .trivia))
                .font(.voyageDisplay(22))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
        }
    }

    private var questionCard: some View {
        Text(game.puzzle.question)
            .font(.voyageDisplay(24))
            .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 20)
            .padding(.vertical, 28)
            .background(
                RoundedRectangle(cornerRadius: 20)
                    .fill(AppColors.cardBackground(isDarkMode: isDarkMode))
                    .shadow(color: .black.opacity(isDarkMode ? 0.3 : 0.08), radius: 12, y: 4)
            )
            .padding(.horizontal, 20)
    }

    /// A dot per guess allowed: red for a wrong one, green for the answer.
    private var attemptIndicators: some View {
        HStack(spacing: 8) {
            ForEach(0..<TriviaGame.maxGuesses, id: \.self) { index in
                Circle()
                    .fill(attemptColor(at: index))
                    .frame(width: 16, height: 16)
            }
        }
    }

    private func attemptColor(at index: Int) -> Color {
        guard index < game.guesses.count else { return AppColors.track(isDarkMode: isDarkMode) }
        return game.guesses[index] == game.puzzle.answer ? AppColors.challengeCorrect : AppColors.challengeWrong
    }

    /// The hint once shown; before that its button, open after
    /// `TriviaGame.hintAfterWrongGuesses` wrong guesses.
    @ViewBuilder
    private var hint: some View {
        if game.hintShown {
            Label {
                Text(game.puzzle.hint)
                    .font(.voyageText(15))
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                    .fixedSize(horizontal: false, vertical: true)
            } icon: {
                Image(systemName: "lightbulb.fill")
                    .foregroundStyle(AppColors.buttonColor)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 12).fill(AppColors.cardBackground(isDarkMode: isDarkMode)))
            .padding(.horizontal, 20)
        } else if game.outcome == nil {
            let open = game.canUseHint
            Button(action: useHint) {
                Label(
                    open ? DailyStrings.Trivia.showHint : DailyStrings.Trivia.hintLocked,
                    systemImage: open ? "lightbulb" : "lock.fill"
                )
                .font(.voyageText(15, weight: .semibold))
                .foregroundStyle(open ? AppColors.buttonColor : AppColors.textTertiary(isDarkMode: isDarkMode))
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Capsule().strokeBorder(open ? AppColors.buttonColor : AppColors.track(isDarkMode: isDarkMode), lineWidth: 1.5))
            }
            .buttonStyle(.pressable)
            .disabled(!open)
        }
    }

    private var guessList: some View {
        VStack(spacing: 8) {
            ForEach(game.guesses, id: \.self) { guess in
                let right = guess == game.puzzle.answer
                HStack(spacing: 12) {
                    Image(systemName: right ? "checkmark.circle.fill" : "xmark.circle.fill")
                        .foregroundStyle(right ? AppColors.challengeCorrect : AppColors.challengeWrong)
                    Text(label(of: guess))
                        .font(.voyageDisplay(16))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                    Spacer()
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(AppColors.cardBackground(isDarkMode: isDarkMode)))
            }
        }
        .padding(.horizontal, 20)
    }
}
