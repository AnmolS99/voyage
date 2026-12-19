package com.anmol.voyage

import com.anmol.voyage.data.SharedFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    @Serializable
    private data class Example(val seen: String?, val release: String, val installed: String, val show: Boolean)

    @Test
    fun announcements() {
        val cases = SharedFiles.file("shared/fixtures/whats-new.json").readText()
        Json.decodeFromString<List<Example>>(cases).forEach {
            assertEquals(it.show, WhatsNew.shouldShow(it.seen, it.release, it.installed))
        }
        val folder = SharedFiles.file("shared/data/whats-new")
        val news = Json.decodeFromString<WhatsNew>(folder.resolve("release.json").readText())
        assertTrue((news.features + news.fixes).any { it.applies })
        news.media?.let { assertTrue(folder.resolve(it.poster).isFile) }
    }
}
