package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `shared/fixtures/daily/streaks.json`, which iOS's `DailyStreakTests` reads too. */
class DailyStreakTest {
    @Serializable
    private data class Vector(val name: String, val today: String, val days: Map<String, Boolean>, val current: Int, val best: Int)

    @Serializable
    private data class Fixture(val vectors: List<Vector>)

    @Test
    fun `streaks match the shared vectors`() {
        val vectors = json
            .decodeFromString<Fixture>(SharedFiles.file("shared/fixtures/daily/streaks.json").readText()).vectors
        assertTrue(vectors.isNotEmpty())
        vectors.forEach {
            assertEquals(it.name, DailyStreak(it.current, it.best), DailyStreak.of(it.days, it.today))
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
