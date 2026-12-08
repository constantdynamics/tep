package nl.constantdynamics.geschiedenis.logic

import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.model.formatYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The events that ship with the apps (made by tools/tijdlijn-data.mjs from the web app). */
class CatalogTest {
    private val catalog = Catalog.parse(File("src/main/assets/geschiedenis/events.json").readText())

    @Test fun `all events of the web app are read`() {
        assertTrue("events: ${catalog.events.size}", catalog.events.size >= 1400)
        assertEquals(catalog.events.size, catalog.meta.count)
        assertEquals(catalog.events.size, catalog.byId.size)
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
}
