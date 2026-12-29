package com.anmol.voyage.state

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors iOS's `VisitTests`. */
class VisitTest {

    private fun stateOver(store: StateStore = InMemoryStateStore()) =
        VoyageState(store, CoroutineScope(Dispatchers.Unconfined))

    private fun draft(country: String = "Japan", from: String = "2024-05-03") =
        VisitDraft.new(country, VisitDates.of(VisitDate.parse(from), null, VisitDate(2026, 12, 29)))

    @Test
    fun `the prompt shows only for visited countries without visits`() {
        val state = stateOver()
        assertFalse(state.asksForVisit("Japan"))
        state.addVisit("Japan")
        assertTrue(state.asksForVisit("Japan"))

        val draft = draft()
        state.saveVisit(draft)
        assertFalse(state.asksForVisit("Japan"))

        state.deleteVisit(draft.id)
        assertTrue(state.asksForVisit("Japan"))
    }

    @Test
    fun `saving a visit marks the country visited`() {
        val state = stateOver()
        state.saveVisit(draft())
        assertTrue(state.isVisited("Japan"))
    }

    @Test
    fun `visits survive unmarking the country`() {
        val state = stateOver()
        state.saveVisit(draft())
        state.removeVisit("Japan")
        assertEquals(1, state.visitsIn("Japan").size)
        state.addVisit("Japan")
        assertFalse(state.asksForVisit("Japan"))
    }

    @Test
    fun `visits are listed newest first per country`() {
        val state = stateOver()
        state.saveVisit(draft(from = "2019-01-01"))
        state.saveVisit(draft(from = "2024-05-03"))
        state.saveVisit(draft(country = "Peru", from = "2022-01-01"))
        assertEquals(listOf("2024-05-03", "2019-01-01"), state.visitsIn("Japan").map { it.from })
    }

    @Test
    fun `editing replaces the visit`() {
        val state = stateOver()
        state.saveVisit(draft())
        val edited = VisitDraft.of(state.visitsIn("Japan").single()).withTitle("  Cherry blossom \n")
        state.saveVisit(edited)
        assertEquals(listOf("Cherry blossom"), state.visitsIn("Japan").map { it.title })
    }

    @Test
    fun `resetting clears visits`() {
        val state = stateOver()
        state.saveVisit(draft())
        state.resetAllData()
        assertTrue(state.visitsIn("Japan").isEmpty())
    }

    @Test
    fun `a visit needs a year and may have no end`() {
        val state = stateOver()
        state.saveVisit(VisitDraft.new("Japan"))
        assertTrue(state.visitsIn("Japan").isEmpty())
        state.saveVisit(draft(from = "2024"))
        assertEquals(listOf("2024"), state.visitsIn("Japan").map { it.to })
    }

    @Test
    fun `a draft keeps to its limits`() {
        val draft = draft()
            .withTitle("a".repeat(200))
            .withNote("a".repeat(2000))
            .withPhotos(listOf("1", "2"))
            .withPhotos(listOf("3", "4"))
        assertEquals(80, draft.title.length)
        assertEquals(1000, draft.note.length)
        assertEquals(listOf("1", "2", "3"), draft.photos)
        assertEquals(1, draft.withoutPhoto("2").photosLeft)
        assertEquals(listOf("3", "1", "2"), draft.withCover("3").photos)
    }

    @Test
    fun `visits are saved, and follow a renamed country`() {
        val store = InMemoryStateStore()
        stateOver(store).saveVisit(draft(country = "Turkey"))
        val decoded = PersistedStateCodec.decode(PersistedStateCodec.encode(store.state))
        assertEquals(store.state.visits.map { it.copy(country = "Türkiye") }, decoded.visits)
    }

    @Test
    fun `unused photos are cleaned up, recent ones only when asked`() = runBlocking {
        val directory = Files.createTempDirectory("visit-photos").toFile()
        try {
            val photos = VisitPhotos(directory)
            listOf("kept.jpg", "unused.jpg").forEach { File(directory, it).writeText("photo") }

            photos.deleteAllExcept(setOf("kept.jpg"), minAgeMillis = MILLIS_PER_DAY)
            assertTrue(photos.exists("unused.jpg"))

            photos.deleteAllExcept(setOf("kept.jpg"))
            assertTrue(photos.exists("kept.jpg"))
            assertFalse(photos.exists("unused.jpg"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
