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
     * The share of today's other players this result beat outright, as a percent.
     * Ties aren't beaten, and it rounds down, so 100% means everyone else did worse.
     * Null for a failure or when nobody else has played. The histogram may already
     * count the player, so one of their bucket's entries is taken to be them.
     */
    fun betterThan(histogram: List<Int>, bucket: Int): Int? {
        if (bucket !in histogram.indices || bucket >= histogram.size - 1) return null
        val others = histogram.sum() - minOf(histogram[bucket], 1)
        if (others <= 0) return null
        val worse = histogram.drop(bucket + 1).sum()
        return worse * 100 / others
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
