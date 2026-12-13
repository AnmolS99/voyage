package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `shared/fixtures/daily/links.json`, which iOS's `DailyLinkTests` reads too. */
class DailyLinkTest {
    @Serializable
    private data class Fixture(val opensDaily: List<String>, val ignored: List<String>)

    @Test
    fun `only the shared link opens Daily`() {
        val fixture = Json.decodeFromString<Fixture>(SharedFiles.file("shared/fixtures/daily/links.json").readText())
        fixture.opensDaily.forEach { assertTrue(it, DailyLink.opensDaily(it)) }
        fixture.ignored.forEach { assertFalse(it, DailyLink.opensDaily(it)) }
        assertFalse(DailyLink.opensDaily(null))
        assertFalse(DailyLink.opensDaily("not a link"))
    }
}
