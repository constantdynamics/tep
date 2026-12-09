package nl.constantdynamics.geschiedenis.logic

import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.DICE_ICON
import androidx.compose.ui.graphics.vector.addPathNodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The events that ship with the apps (made by tools/tijdlijn-data.mjs from the web app). */
class CatalogTest {
    private val catalog = Catalog.parse(
        File("src/main/assets/geschiedenis/events.json").readText(), File("src/main/assets/geschiedenis/places.json").readText(),
        File("src/main/assets/geschiedenis/icons.json").readText(),
    )

    @Test fun `all events of the web app are read`() {
        assertTrue("events: ${catalog.events.size}", catalog.events.size >= 1000)
        // Copies are hidden, but their ids still lead to the event that stays.
        assertEquals(catalog.meta.count, catalog.events.size + catalog.aliases.size)
        assertEquals(catalog.events.size + catalog.aliases.size, catalog.byId.size)
        for ((hidden, kept) in catalog.aliases) assertEquals(hidden, kept, catalog[hidden]?.id)
    }

    @Test fun `every event has a place on the map`() {
        val placed = catalog.events.mapNotNull { it.place }
        assertEquals(catalog.events.size, placed.size)
        for (p in placed) {
            assertTrue(p.name, p.lat in -90.0..90.0 && p.lon in -180.0..180.0)
            assertTrue(p.name, p.name.isNotBlank())
        }
        // Most are a city or a spot; only a few are a whole region.
        assertTrue(placed.count { it.precise } > placed.size * 9 / 10)
    }

    @Test fun `every event is complete and its links lead somewhere`() {
        for (e in catalog.events) {
            assertTrue(e.id, e.name.isNotBlank())
            assertTrue(e.id, e.start <= e.end)
            assertTrue(e.id, e.funFacts.isNotEmpty())
            assertTrue(e.id, e.popularity in 0..100)
            for (r in e.related + e.causes + e.effects) assertNotNull("${e.id} → $r", catalog[r])
        }
    }

    @Test fun `every theme and region is in use`() {
        assertEquals(Category.entries.toSet(), catalog.events.flatMap { it.categories }.toSet())
        assertTrue(catalog.events.map { it.region }.toSet().containsAll(listOf(Region.EUROPA, Region.AZIE, Region.AFRIKA)))
    }

    @Test fun `years read as in the web app`() {
        assertEquals("500 v.Chr.", formatYear(-500))
        assertEquals("1492", formatYear(1492))
    }

    @Test fun `the story line follows effects and links`() {
        val start = catalog.events.first { e -> (e.effects + e.related).any { catalog[it] != null } }
        val chain = catalog.storyChain(start.id)
        assertEquals(start, chain.first())
        assertTrue(chain.size in 2..8)
        assertEquals(chain.size, chain.map { it.id }.toSet().size)
    }

    @Test fun `contemporaneous events overlap in time`() {
        val e = catalog.events.maxBy { it.popularity }
        val same = catalog.contemporaneous(e)
        assertTrue(same.isNotEmpty())
        assertTrue(same.all { it.start <= e.end && it.end >= e.start && it.id != e.id })
    }

    @Test fun `every event has a drawing of its own, and no emoji`() {
        for (e in catalog.events) assertTrue(e.id, e.icon in catalog.icons)
        for (c in Category.entries) assertTrue(c.id, c.icon in catalog.icons)
        assertTrue(DICE_ICON in catalog.icons)
        // Chosen per event: many different drawings, few events left with their theme's.
        val drawings = catalog.events.map { it.icon }.toSet()
        assertTrue("drawings: ${drawings.size}", drawings.size >= 400)
        // Every drawing is path data Compose can read, in game-icons.net's 512 × 512 box.
        for ((key, d) in catalog.icons) assertTrue(key, addPathNodes(d).size > 2)
    }
}
