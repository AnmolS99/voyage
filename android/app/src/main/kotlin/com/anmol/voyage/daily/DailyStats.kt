package com.anmol.voyage.daily

/**
 * How the world did on one day's game (`get_daily_stats`), with the game's
 * histogram buckets (`daily_games.bucket_floors`) — iOS's `DailyWorldStats`.
 */
data class DailyWorldStats(
    val players: Int,
    val solved: Int,
    val histogram: List<Int>,
    val bucketFloors: List<Int>,
)

/**
 * The result screen's maths — iOS's `DailyStats`, pinned by
 * `shared/fixtures/daily/percentile.json`. Buckets run best to worst, and the
 * last one holds the failures.
 */
object DailyStats {

    /** The last bucket whose floor a solved score reaches, or the failures' bucket after them. */
    fun bucket(outcome: DailyOutcome, floors: List<Int>): Int {
        if (!outcome.solved) return floors.size
        return maxOf(floors.count { it <= outcome.score } - 1, 0)
    }

    const val FAILURE_LABEL = "✗"

    /** "1", "2", "3–4", …, "13+", then [FAILURE_LABEL]. */
    fun bucketLabels(floors: List<Int>): List<String> = floors.mapIndexed { index, floor ->
        val next = floors.getOrNull(index + 1) ?: return@mapIndexed "$floor+"
        if (next - 1 > floor) "$floor–${next - 1}" else "$floor"
    } + FAILURE_LABEL

    /**
     * Where this result ranks today, as "the top N%": the players who did better,
     * plus the player, over everyone who played. Ties count in the player's favour,
     * and it rounds up, so the best of 1,000 is in the top 1%, never 0%. Null for a
     * failure or when nobody else has played. The histogram may already count the
     * player, so one of their bucket's entries is taken to be them.
     */
    fun topPercent(histogram: List<Int>, bucket: Int): Int? {
        if (bucket !in histogram.indices || bucket >= histogram.size - 1) return null
        val others = histogram.sum() - minOf(histogram[bucket], 1)
        if (others <= 0) return null
        val everyone = others + 1
        val ahead = histogram.take(bucket).sum() + 1
        return (ahead * 100 + everyone - 1) / everyone
    }

    /**
     * How the result screen's histogram comes in — iOS's `DailyStats.HistogramMotion`,
     * pinned by `histogramMotion` in the fixture: the bars grow from nothing,
     * [STAGGER_MILLIS] apart, then the player's bar turns the accent colour once the
     * last one is full.
     */
    object HistogramMotion {
        const val GROW_MILLIS = 700
        const val STAGGER_MILLIS = 60
        const val HIGHLIGHT_MILLIS = 300

        /** When the player's bar starts turning the accent colour. */
        fun highlightDelayMillis(bars: Int): Int = STAGGER_MILLIS * maxOf(bars - 1, 0) + GROW_MILLIS
    }

    /** Solved players as a whole percentage, rounded half up. */
    fun solveRate(players: Int, solved: Int): Int? =
        if (players > 0) (solved * 200 + players) / (2 * players) else null
}
