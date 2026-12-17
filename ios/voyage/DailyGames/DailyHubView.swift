import SwiftUI

extension DailyGame {
    var symbol: String {
        switch self {
        case .shortestRoute: "point.topleft.down.to.point.bottomright.curvepath"
        case .trivia: "lightbulb"
        case .hotOrCold: "flame"
        }
    }

    var badgeColor: Color {
        switch self {
        case .shortestRoute: AppColors.shortestRouteBadge
        case .trivia: AppColors.triviaBadge
        case .hotOrCold: AppColors.hotOrColdBadge
        }
    }

    var symbolColor: Color {
        switch self {
        case .shortestRoute: AppColors.shortestRouteSymbol
        case .trivia: AppColors.triviaSymbol
        case .hotOrCold: AppColors.hotOrColdSymbol
        }
    }
}

/// A game's symbol on its colored disc.
struct DailyGameBadge: View {
    let game: DailyGame
    var size: CGFloat = 58

    var body: some View {
        Image(systemName: game.symbol)
            .font(.system(size: size * 0.41, weight: .semibold))
            .foregroundStyle(game.symbolColor)
            .frame(width: size, height: size)
            .background(game.badgeColor, in: Circle())
    }
}

/// The Daily tab. Until the new daily starts it shows the old one; then today's
/// three games, behind the account setup screen until the player has an account.
struct DailyHubView: View {
    let globeState: GlobeState
    @Bindable var hub: DailyHub
    @Environment(UserAccount.self) private var account
    @State private var setupDismissed = false

    private struct Request: Equatable {
        let game: DailyGame?
        let hasAccount: Bool
    }

    private var isDarkMode: Bool { globeState.isDarkMode }

    var body: some View {
        Group {
            if !hub.isLive {
                ChallengeCalendarView(globeState: globeState)
            } else if hub.isLocked && !setupDismissed {
                AccountSetupView(isDarkMode: isDarkMode) { setupDismissed = true }
            } else {
                NavigationStack {
                    cards
                        .background(AppColors.pageBackground(isDarkMode: isDarkMode))
                        .navigationTitle(DailyStrings.title)
                        .navigationBarTitleDisplayMode(.inline)
                }
            }
        }
        .task(id: Request(game: hub.requestedGame, hasAccount: account.hasAccount)) {
            if hub.requestedGame != nil && !hub.isLocked {
                await hub.openRequestedGame()
            } else if hub.presented == nil {
                await hub.refresh()
            }
        }
        .task {
            while !Task.isCancelled {
                let now = Date().timeIntervalSince1970
                try? await Task.sleep(for: .seconds(60 - now.truncatingRemainder(dividingBy: 60)))
                await hub.tick()
            }
        }
        .fullScreenCover(item: $hub.presented) { session in
            DailyGameScreen(session: session, hub: hub, globeState: globeState)
        }
    }

    private var cards: some View {
        ScrollView {
            VStack(spacing: 12) {
                if hub.isLocked {
                    lockedBanner
                }

                if !hub.isLocked {
                    DailyPostcardButton(hub: hub, day: hub.today, isDarkMode: isDarkMode)
                }

                ForEach(DailyGame.allCases, id: \.self) { game in
                    let state = hub.cardState(of: game)
                    Button { hub.open(game) } label: {
                        DailyGameCard(
                            game: game,
                            state: state,
                            scoreText: { hub.scoreText(for: $0, of: game) },
                            streak: hub.streak(of: game),
                            isDarkMode: isDarkMode
                        )
                    }
                    .buttonStyle(.pressable)
                    .disabled(hub.isLocked || state == .unavailable)
                    .opacity(hub.isLocked ? 0.5 : 1)
                }

                TimelineView(.everyMinute) { _ in
                    Label(DailyStrings.countdown(secondsLeft: hub.secondsUntilNewPuzzles()), systemImage: "clock")
                        .font(.voyageText(14, weight: .medium))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
                .padding(.top, 8)
            }
            .padding(20)
        }
    }

    private var lockedBanner: some View {
        VStack(spacing: 12) {
            Text(DailyStrings.locked)
                .font(.voyageText(15))
                .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                .multilineTextAlignment(.center)
            Button { setupDismissed = false } label: {
                Text(AccountStrings.setUp)
                    .font(.voyageText(16, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(AppColors.buttonColor, in: RoundedRectangle(cornerRadius: 14))
            }
        }
        .padding(16)
        .background(AppColors.cardBackground(isDarkMode: isDarkMode), in: RoundedRectangle(cornerRadius: 16))
    }
}

/// One of today's games on the hub: where it stands, the score once done, and its
/// current streak. Started, solved and failed games are outlined (`DailyCardMark`).
struct DailyGameCard: View {
    let game: DailyGame
    let state: DailyCardState
    let scoreText: (DailyOutcome) -> String?
    let streak: DailyStreak
    let isDarkMode: Bool

    var body: some View {
        HStack(spacing: 16) {
            DailyGameBadge(game: game, size: 52)

            VStack(alignment: .leading, spacing: 4) {
                Text(DailyStrings.name(of: game))
                    .font(.voyageDisplay(20))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                Text(status)
                    .font(.voyageText(14, weight: .medium))
                    .foregroundStyle(accent ?? AppColors.textSecondary(isDarkMode: isDarkMode))
                Text(DailyStrings.streak(streak.current))
                    .font(.voyageText(12, weight: .medium))
                    .foregroundStyle(AppColors.textTertiary(isDarkMode: isDarkMode))
            }

            Spacer()

            trailingIcon
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(AppColors.cardBackground(isDarkMode: isDarkMode))
                .shadow(color: .black.opacity(isDarkMode ? 0.2 : 0.06), radius: 8, y: 2)
        )
        .overlay {
            if let accent {
                RoundedRectangle(cornerRadius: 16).strokeBorder(accent, lineWidth: 2)
            }
        }
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var trailingIcon: some View {
        if let symbol = markSymbol, let accent {
            Image(systemName: symbol)
                .font(.system(size: 22))
                .foregroundStyle(accent)
        } else if state != .unavailable {
            Image(systemName: "chevron.right")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(AppColors.textMuted(isDarkMode: isDarkMode))
        }
    }

    private var markSymbol: String? {
        switch state.mark {
        case .unmarked: nil
        case .inProgress: "play.circle.fill"
        case .solved: "checkmark.circle.fill"
        case .failed: "xmark.circle.fill"
        }
    }

    private var status: String {
        switch state {
        case .unavailable: DailyStrings.unavailable
        case .notStarted: DailyStrings.notStarted
        case .inProgress: DailyStrings.inProgress
        case .done(let outcome): scoreText(outcome) ?? ""
        }
    }

    /// The outline, status and icon color, or nil for an unmarked card.
    private var accent: Color? {
        switch state.mark {
        case .unmarked: nil
        case .inProgress: AppColors.dailyInProgress
        case .solved: AppColors.dailySolved(isDarkMode: isDarkMode)
        case .failed: AppColors.dailyFailed
        }
    }
}

/// A game opened from the hub, full screen: the game itself, then its result.
private struct DailyGameScreen: View {
    let session: DailyGameSession
    let hub: DailyHub
    let globeState: GlobeState

    var body: some View {
        if session.outcome == nil {
            session.game.playView(puzzle: session.puzzle, session: session, globe: globeState)
        } else {
            DailyResultView(hub: hub, session: session, shareText: hub.shareText(for: session), isDarkMode: globeState.isDarkMode) {
                hub.presented = nil
            }
        }
    }
}
