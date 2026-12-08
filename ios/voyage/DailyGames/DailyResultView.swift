import SwiftUI

/// Every daily game ends here: the player's result, then how the world did, shown
/// only once the stats arrive (never an error), and a spoiler-free share.
struct DailyResultView: View {
    let session: DailyGameSession
    let shareText: String?
    let isDarkMode: Bool
    let onDone: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 24) {
                    header
                    if case .loaded(let stats) = session.stats, let outcome = session.outcome {
                        WorldStatsView(stats: stats, outcome: outcome, labels: session.game.bucketLabels(floors: stats.bucketFloors), isDarkMode: isDarkMode)
                    } else if session.stats == .loading {
                        ProgressView()
                            .padding(.vertical, 24)
                    }
                    if let shareText {
                        ShareLink(item: shareText) {
                            Label(DailyStrings.share, systemImage: "square.and.arrow.up")
                                .font(.voyageText(17, weight: .semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(AppColors.buttonColor, in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                }
                .padding(24)
            }
            .background(AppColors.pageBackground(isDarkMode: isDarkMode))
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(DailyStrings.done, action: onDone)
                        .font(.voyageText(17, weight: .semibold))
                }
            }
        }
    }

    private var header: some View {
        VStack(spacing: 10) {
            DailyGameBadge(game: session.id)
            Text(DailyStrings.name(of: session.id))
                .font(.voyageDisplay(28))
                .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
            if let outcome = session.outcome {
                Text(session.game.scoreText(for: outcome))
                    .font(.voyageText(22, weight: .bold))
                    .foregroundStyle(AppColors.buttonColor)
                if let detail = session.game.detail(for: session.progress) {
                    Text(detail)
                        .font(.voyageText(15))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
                if let answer = session.game.answer(in: session.puzzle) {
                    Text(answer)
                        .font(.voyageDisplay(24))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                        .multilineTextAlignment(.center)
                }
                if let source = session.game.readMore(in: session.puzzle) {
                    Link(destination: source) {
                        Label(DailyStrings.readMore, systemImage: "arrow.up.right")
                            .font(.voyageText(15, weight: .semibold))
                            .foregroundStyle(AppColors.buttonColor)
                    }
                }
            }
        }
    }
}

/// The day's histogram with the player's bar highlighted, the percentile line, and
/// players with the solve rate.
private struct WorldStatsView: View {
    let stats: DailyWorldStats
    let outcome: DailyOutcome
    let labels: [String]
    let isDarkMode: Bool

    private var bucket: Int { DailyStats.bucket(for: outcome, floors: stats.bucketFloors) }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            histogram
            if let percent = DailyStats.percentile(histogram: stats.histogram, bucket: bucket) {
                Text(DailyStrings.percentile(percent))
                    .font(.voyageText(15, weight: .medium))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
            }
            if let rate = DailyStats.solveRate(players: stats.players, solved: stats.solved) {
                Text(DailyStrings.players(stats.players.formatted(), solvedPercent: rate))
                    .font(.voyageText(13))
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(AppColors.cardBackground(isDarkMode: isDarkMode), in: RoundedRectangle(cornerRadius: 16))
    }

    private var histogram: some View {
        let largest = max(stats.histogram.max() ?? 0, 1)
        return VStack(spacing: 6) {
            ForEach(Array(zip(labels, stats.histogram).enumerated()), id: \.offset) { index, entry in
                let isMine = index == bucket
                HStack(spacing: 10) {
                    Text(entry.0)
                        .font(.voyageText(13, weight: .medium))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                        .frame(width: 56, alignment: .trailing)
                    GeometryReader { proxy in
                        RoundedRectangle(cornerRadius: 4)
                            .fill(isMine ? AppColors.buttonColor : AppColors.track(isDarkMode: isDarkMode))
                            .frame(width: max(proxy.size.width * CGFloat(entry.1) / CGFloat(largest), 4))
                    }
                    .frame(height: 18)
                    Text(entry.1.formatted())
                        .font(.voyageText(12, weight: isMine ? .bold : .regular))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                        .frame(minWidth: 36, alignment: .trailing)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}
