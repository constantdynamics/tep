package nl.constantdynamics.geschiedenis.logic

import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.ui.tablet.niceStep
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class LogicTest {
    private fun ev(id: String, start: Int, end: Int = start, cat: Category = Category.KUNST, region: Region = Region.EUROPA, pop: Int = 50, name: String = id) =
        Event(id = id, name = name, start = start, end = end, category = cat, region = region, popularity = pop, description = "over $name")

    private val events = listOf(
        ev("a", 1500, 1510, Category.KUNST, Region.EUROPA, 90, "Renaissance"),
        ev("b", 1505, 1600, Category.OORLOGEN, Region.AZIE, 40, "Oorlog in Azië"),
        ev("c", 1520, 1520, Category.KUNST, Region.AFRIKA, 70, "Beeld"),
        ev("d", 1550, 1560, Category.KUNST, Region.EUROPA, 20, "Schilderij"),
        ev("e", -500, -400, Category.FILOSOFIE, Region.EUROPA, 80, "Grieken"),
    )

    @Test fun `filters keep what matches every chosen kind`() {
        assertEquals(events, events.filtered(Filters()))
        assertEquals(listOf("a", "c", "d"), events.filtered(Filters(categories = setOf(Category.KUNST))).map { it.id })
        assertEquals(listOf("a", "d"), events.filtered(Filters(categories = setOf(Category.KUNST), regions = setOf(Region.EUROPA))).map { it.id })
        assertEquals(listOf("b", "d"), events.filtered(Filters(from = 1540, to = 1700)).map { it.id })
        assertEquals(listOf("b"), events.filtered(Filters(query = "AZIË")).map { it.id })
    }

    @Test fun `toggling twice is no change, and clearing keeps the colour mode`() {
        val f = Filters(colorMode = ColorMode.GEO).toggle(Category.KUNST).toggle(Region.AZIE)
        assertEquals(2, f.count)
        assertTrue(f.active)
        assertEquals(Filters(colorMode = ColorMode.GEO), f.toggle(Category.KUNST).toggle(Region.AZIE))
        assertEquals(Filters(colorMode = ColorMode.GEO), f.cleared())
        assertFalse(f.cleared().active)
    }

    @Test fun `search puts name matches first, the best known first`() {
        val list = listOf(ev("x", 1, name = "Kerk", pop = 10), ev("y", 2, name = "Toren", pop = 99).copy(description = "naast de kerk"), ev("z", 3, name = "Kerkhof", pop = 60))
        assertEquals(listOf("z", "x", "y"), list.search("kerk").map { it.id })
        assertTrue(list.search("  ").isEmpty())
    }

    @Test fun `lanes never overlap`() {
        val sorted = events.sortedBy { it.start }
        val lanes = Lanes.assign(sorted, minWidthYears = 5.0, gapYears = 1.0)
        // Grieken alone; a and b overlap; c fits after a; d after c.
        assertArrayEquals(intArrayOf(0, 0, 1, 0, 0), lanes)
        for (i in sorted.indices) for (j in i + 1 until sorted.size) if (lanes[i] == lanes[j]) {
            assertTrue(maxOf(sorted[i].barEnd, sorted[i].start + 5) <= sorted[j].start - 1)
        }
    }

    @Test fun `the scrubber scale goes both ways and gives recent times more room`() {
        for (y in listOf(-3000.0, 0.0, 1500.0, 1900.0, 2020.0)) assertEquals(y, Scrub.year(Scrub.fraction(y)), 0.01)
        assertEquals(0f, Scrub.fraction(-4000.0), 1e-4f)
        assertTrue(Scrub.fraction(2000.0) - Scrub.fraction(1900.0) > Scrub.fraction(-1900.0) - Scrub.fraction(-2000.0))
    }

    @Test fun `zoom stays within its bounds and fits a span`() {
        assertEquals(Zoom.MAX, Zoom.clamp(100.0), 0.0)
        assertEquals(Zoom.MIN, Zoom.clamp(0.0), 0.0)
        val ypp = Zoom.fit(1500.0, 1600.0, 1000.0)
        assertTrue(abs(ypp * 1000 - 100 * 1.16) < 1.0)
        assertTrue(Zoom.tick(1.0) >= 70)
    }

    @Test fun `pieces alternate between a moment and a theme`() {
        val r = Random(7)
        val around = Pieces.pick(events, 0, r)
        assertNotNull(around)
        assertEquals(Piece.Kind.AROUND, around!!.kind)
        assertTrue(around.from <= around.focus.start && around.to >= around.focus.start)
        val theme = Pieces.pick(events, 1, r)
        assertEquals(Piece.Kind.THEME, theme!!.kind)
        assertEquals(Category.KUNST, theme.theme)
        assertEquals("in de 16e eeuw", theme.subtitle)
    }

    @Test fun `a theme needs three events, else a moment`() {
        val few = events.filter { it.category != Category.KUNST }
        assertEquals(Piece.Kind.AROUND, Pieces.pick(few, 1, Random(1))!!.kind)
    }

    @Test fun `recent focus events are skipped while there is something else`() {
        val recent = events.map { it.id } - "d"
        repeat(20) { assertEquals("d", Pieces.around(events, Random(it), recent)!!.focus.id) }
    }

    @Test fun `periods read naturally`() {
        assertEquals("in de 19e eeuw", Pieces.period(1850).label)
        assertEquals("in de 1e eeuw", Pieces.period(30).label)
        assertEquals("in de vijf eeuwen voor Christus", Pieces.period(-200).label)
        assertEquals("tussen 2000 en 1500 v.Chr.", Pieces.period(-1800).label)
    }

    @Test fun `the step buttons use round numbers`() {
        assertEquals(25, niceStep(30.0))
        assertEquals(100, niceStep(180.0))
        assertEquals(1, niceStep(0.3))
        assertEquals(1000, niceStep(9000.0))
    }
}
