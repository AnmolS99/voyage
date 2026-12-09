package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** `shared/fixtures/daily/percentile.json`, which iOS's `DailyStatsTests` reads too. */
class DailyStatsTest {
    @Serializable
    private data class Bucket(val floors: List<Int>, val score: Int, val solved: Boolean, val bucket: Int)

    @Serializable
    private data class Labels(val floors: List<Int>, val labels: List<String>)

    @Serializable
    private data class TopPercent(val name: String, val histogram: List<Int>, val bucket: Int, val topPercent: Int?)

    @Serializable
    private data class Delay(val bars: Int, val millis: Int)

    @Serializable
    private data class Motion(val growMillis: Int, val staggerMillis: Int, val highlightMillis: Int, val highlightDelay: List<Delay>)

    @Serializable
    private data class SolveRate(val players: Int, val solved: Int, val percent: Int?)

    @Serializable
    private data class Fixture(
        val buckets: List<Bucket>,
        val labels: List<Labels>,
        val topPercent: List<TopPercent>,
        val solveRate: List<SolveRate>,
        val histogramMotion: Motion,
    )

    private val fixture = json
        .decodeFromString<Fixture>(SharedFiles.file("shared/fixtures/daily/percentile.json").readText())

    @Test
    fun buckets() = fixture.buckets.forEach {
        assertEquals("$it", it.bucket, DailyStats.bucket(DailyOutcome(it.score, it.solved), it.floors))
    }

    @Test
    fun `bucket labels`() = fixture.labels.forEach {
        assertEquals(it.labels, DailyStats.bucketLabels(it.floors))
    }

    @Test
    fun `top percents`() = fixture.topPercent.forEach {
        assertEquals(it.name, it.topPercent, DailyStats.topPercent(it.histogram, it.bucket))
    }

    @Test
    fun `histogram motion`() {
        val motion = fixture.histogramMotion
        assertEquals(motion.growMillis, DailyStats.HistogramMotion.GROW_MILLIS)
        assertEquals(motion.staggerMillis, DailyStats.HistogramMotion.STAGGER_MILLIS)
        assertEquals(motion.highlightMillis, DailyStats.HistogramMotion.HIGHLIGHT_MILLIS)
        motion.highlightDelay.forEach {
            assertEquals("${it.bars} bars", it.millis, DailyStats.HistogramMotion.highlightDelayMillis(it.bars))
        }
    }

    @Test
    fun `solve rates`() = fixture.solveRate.forEach {
        assertEquals("$it", it.percent, DailyStats.solveRate(it.players, it.solved))
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
