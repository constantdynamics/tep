package nl.constantdynamics.geschiedenis.model

import nl.constantdynamics.geschiedenis.ui.placeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The world map that ships with the apps (made by tools/tijdlijn-map.mjs from Natural Earth). */
class WorldTest {
    private val world = File("src/main/assets/geschiedenis/world.bin").inputStream().use { World.read(it) }

    @Test fun `the countries are read`() {
        assertTrue("countries: ${world.countries.size}", world.countries.size > 150)
        assertTrue(world.countries.all { it.rings.isNotEmpty() })
    }

    @Test fun `places fall in the right country`() {
        assertEquals("Frankrijk", world.countryAt(2.35, 48.85)?.name)
        assertEquals("Italië", world.countryAt(11.25, 43.77)?.name)
        assertEquals("Japan", world.countryAt(139.7, 35.7)?.name)
        // The sea is no country.
        assertEquals(null, world.countryAt(-30.0, 40.0))
    }

    @Test fun `Russia is Europe west of the Urals and Asia east of them`() {
        val russia = world.countryAt(37.6, 55.75)
        assertNotNull(russia)
        assertTrue(russia!!.lit(Region.EUROPA, east = false))
        assertFalse(russia.lit(Region.EUROPA, east = true))
        assertTrue(russia.lit(Region.AZIE, east = true))
        assertFalse(russia.lit(Region.AZIE, east = false))
    }

    @Test fun `both views have a grid of dots with land and sea`() {
        for (v in MapView.entries) {
            val g = world.grid(v)
            var land = 0
            var sea = 0
            for (r in 0 until g.rows) for (c in 0 until g.cols) if (g.country(c, r) >= 0) land++ else sea++
            assertTrue("$v land $land", land > 100)
            assertTrue("$v sea $sea", sea > 100)
        }
    }

    @Test fun `a place reads as city and country`() {
        assertEquals("Florence, Italië", placeLabel(Place("Florence", 43.77, 11.25, Precision.CITY), world))
        assertEquals("43°46′ N · 11°15′ O", Place("Florence", 43.77, 11.25, Precision.CITY).coordinates)
    }
}
