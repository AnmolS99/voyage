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
            if let headline = session.game.headline(in: session.puzzle) {
                Text(headline)
                    .font(.voyageDisplay(19))
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                Text(DailyStrings.name(of: session.id))
                    .font(.voyageDisplay(28))
                    .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
            }
            if let outcome = session.outcome {
                let score = session.game.scoreText(for: outcome)
                let answer = session.game.answer(in: session.puzzle)
                if session.game.leadsWithAnswer, let answer {
                    VStack(spacing: 2) {
                        Text(answer)
                            .font(.voyageDisplay(34))
                            .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                            .multilineTextAlignment(.center)
                        readMore
                    }
                    .padding(.top, 18)
                    HStack(spacing: 6) {
                        Text(score)
                            .foregroundStyle(AppColors.buttonColor)
                        if let detail = session.game.detail(for: session.progress) {
                            Text("·\u{00A0}\(detail)")
                                .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                        }
                    }
                    .font(.voyageText(17, weight: .semibold))
                } else {
                    Text(score)
                        .font(.voyageText(22, weight: .bold))
                        .foregroundStyle(AppColors.buttonColor)
                    detail
                    if let answer {
                        Text(answer)
                            .font(.voyageDisplay(24))
                            .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                            .multilineTextAlignment(.center)
                    }
                    readMore
                }
            }
        }
    }

    @ViewBuilder
    private var readMore: some View {
        if let source = session.game.readMore(in: session.puzzle) {
            Link(destination: source) {
                Text(DailyStrings.readMore)
                    .font(.voyageText(12))
                    .underline()
                    .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
            }
        }
    }

    @ViewBuilder
    private var detail: some View {
        if let detail = session.game.detail(for: session.progress) {
            Text(detail)
                .font(.voyageText(15))
                .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
        }
    }
}

/// The day's histogram, the player's rank, and players with the solve rate. The
/// bars grow in, then the player's turns the accent colour (`HistogramMotion`).
private struct WorldStatsView: View {
    let stats: DailyWorldStats
    let outcome: DailyOutcome
    let labels: [String]
    let isDarkMode: Bool

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var grown = false
    @State private var highlighted = false

    private typealias Motion = DailyStats.HistogramMotion

    private var bucket: Int { DailyStats.bucket(for: outcome, floors: stats.bucketFloors) }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            histogram
            if let percent = DailyStats.betterThan(histogram: stats.histogram, bucket: bucket) {
                Text(DailyStrings.betterThan(percent))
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
        .task {
            guard !grown else { return }
            grown = true
            if !reduceMotion {
                let delay = Motion.highlightDelay(bars: stats.histogram.count)
                try? await Task.sleep(for: .seconds(delay))
            }
            highlighted = true
        }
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
                        let full = max(proxy.size.width * CGFloat(entry.1) / CGFloat(largest), 4)
                        RoundedRectangle(cornerRadius: 4)
                            .fill(isMine && highlighted ? AppColors.buttonColor : AppColors.track(isDarkMode: isDarkMode))
                            .animation(reduceMotion ? nil : .easeInOut(duration: Motion.highlight), value: highlighted)
                            .frame(width: grown ? full : 0)
                            .animation(
                                reduceMotion ? nil : .easeOut(duration: Motion.grow).delay(Motion.stagger * Double(index)),
                                value: grown
                            )
                    }
                    .frame(height: 18)
                    Text(entry.1.formatted())
                        .font(.voyageText(12, weight: isMine && highlighted ? .bold : .regular))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                        .frame(minWidth: 36, alignment: .trailing)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}
