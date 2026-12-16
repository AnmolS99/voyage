package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** `shared/fixtures/daily/links.json`, which iOS's `DailyLinkTests` reads too. */
class DailyLinkTest {
    @Serializable
    private data class Fixture(val opensDaily: List<String>, val ignored: List<String>, val games: Map<String, DailyGame>)

    @Test
    fun `only the shared link opens Daily`() {
        val fixture = Json.decodeFromString<Fixture>(SharedFiles.file("shared/fixtures/daily/links.json").readText())
        fixture.opensDaily.forEach { assertNull(it, requireNotNull(DailyLink.parse(it)).game) }
        fixture.games.forEach { (url, game) -> assertEquals(url, game, DailyLink.parse(url)?.game) }
        fixture.ignored.forEach { assertNull(it, DailyLink.parse(it)) }
        assertNull(DailyLink.parse(null))
        assertNull(DailyLink.parse("not a link"))
    }
}
