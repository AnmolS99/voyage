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
    private data class Percentile(val name: String, val histogram: List<Int>, val bucket: Int, val percentile: Int?)

    @Serializable
    private data class SolveRate(val players: Int, val solved: Int, val percent: Int?)

    @Serializable
    private data class Fixture(
        val buckets: List<Bucket>,
        val labels: List<Labels>,
        val percentile: List<Percentile>,
        val solveRate: List<SolveRate>,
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
    fun percentiles() = fixture.percentile.forEach {
        assertEquals(it.name, it.percentile, DailyStats.percentile(it.histogram, it.bucket))
    }

    @Test
    fun `solve rates`() = fixture.solveRate.forEach {
        assertEquals("$it", it.percent, DailyStats.solveRate(it.players, it.solved))
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
