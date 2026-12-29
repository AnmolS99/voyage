package com.anmol.voyage.store

import com.anmol.voyage.data.SharedFiles
import com.anmol.voyage.state.GlobeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** iOS `StyleStoreTests` pins the same rules. */
class StyleStoreTest {

    @Test
    fun `only Antique costs money`() {
        assertEquals(listOf(GlobeStyle.Antique), GlobeStyle.entries.filter { it.productId != null })
        assertEquals("com.anmol.voyage.style.antique", GlobeStyle.Antique.productId)
    }

    @Test
    fun `both apps sell the same product`() {
        val sold = SharedFiles.open("ios/voyage/TipJar.storekit").use { it.readBytes().decodeToString() }
        assertTrue("\"${GlobeStyle.Antique.productId}\"" in sold)
    }

    @Test
    fun `an owned or free style stays`() {
        assertEquals(GlobeStyle.Antique, usableStyle(GlobeStyle.Antique, setOf(GlobeStyle.Antique)))
        assertEquals(GlobeStyle.Natural, usableStyle(GlobeStyle.Natural, emptySet()))
    }

    @Test
    fun `a paid style stays until Google Play has answered`() {
        assertEquals(GlobeStyle.Antique, usableStyle(GlobeStyle.Antique, owned = null))
    }

    @Test
    fun `a refunded style gives way to the default`() {
        assertEquals(GlobeStyle.Realistic, usableStyle(GlobeStyle.Antique, emptySet()))
    }
}
