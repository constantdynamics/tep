package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.data.Demo
import nl.constantdynamics.tep.sync.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Orbit's own example day at Tuesday 8 December, 10:40: the numbers Orbit 2.1 shows on its Vandaag screen. */
class OrbitDayTest {
    private val at = LocalDateTime.of(2026, 12, 8, 10, 40)
    private val docs = Demo.at(SourceId.ORBIT, at)

    @Test
    fun `je dag lists moments, prep steps and the day plan in Orbit's order`() {
        val day = OrbitDay.day(docs, at)
        assertEquals(
            listOf(
                "Ochtendroutine", "Diepe focus", "Pasje meenemen", "Tandarts", "Belastingaangifte controleren", "Lunch",
                "Bellen met Sanne", "Offerte afronden voor Van Dijk", "Pauze", "Presentatie kwartaalcijfers", "Planten water geven",
                "Mail aan Sanne over planning", "Sporten",
            ),
            day.items.map { it.title },
        )
        val focus = day.items[1]
        assertEquals("09:00–11:00", focus.time)
        assertEquals("Vast", focus.meta)
        assertTrue(focus.current)
        val prep = day.items[2]
        assertEquals("10:50", prep.time)
        assertEquals("Voorbereiding tandarts", prep.meta)
        assertEquals("bell-ringing", prep.icon)
        assertTrue("a step inside an agenda block is indented under it", prep.nested)
        assertEquals("Afspraak · voorbereiding 0/1", day.items[3].meta)
        assertEquals("Taak · Privé", day.items[4].meta)
        assertEquals("house", day.items[4].icon)
        assertEquals("Pauze", day.items[8].meta)
        assertEquals("accepted", day.planStatus)
    }

    @Test
    fun `wat nu is the running block, with the free time until the appointment`() {
        val day = OrbitDay.day(docs, at)
        val next = OrbitDay.next(docs, at, day)
        val top = next.top!!
        assertEquals("Diepe focus", top.title)
        assertEquals("Nu bezig · tot 11:00", top.reason)
        assertEquals(20, top.minutes)
        assertEquals(25, next.freeMin)
        assertEquals("25 min vrij", next.situation)
        assertEquals("high", next.energy)
        assertEquals("occ:mo6@2026-12-08", OrbitDay.nextItemKey(day.items, top))
    }

    @Test
    fun `wat nu points at the prep step once the block is over`() {
        val t = at.plusMinutes(22) // 11:02, the dentist at 11:05, card not taken yet
        val day = OrbitDay.day(docs, t)
        val top = OrbitDay.next(docs, t, day).top!!
        assertEquals("Pasje meenemen", top.title)
        assertEquals("Voor Tandarts om 11:05 · over 3 min", top.reason)
    }

    @Test
    fun `the day clock lets a one-off win over a routine and splits it`() {
        val items = listOf(
            OrbitDay.DayItem("occ:r", "moment", 540, 660, "", "Focus", "", null, 1L, routine = true),
            OrbitDay.DayItem("occ:o", "moment", 600, 630, "", "Tandarts", "", null, 2L),
            OrbitDay.DayItem("prep:o:p", "prep", 585, null, "", "Pasje", "", null, 2L),
        )
        val dial = OrbitDay.dial(items, "23:00", "07:00", nextKey = "prep:o:p")
        assertEquals(
            listOf("occ:r" to (540 to 600), "occ:o" to (600 to 630), "occ:r#1" to (630 to 660), "sleep" to (1380 to 1440)),
            dial.arcs.map { it.key to (it.from to it.to) },
        )
        assertTrue(dial.dots.single().accent2)
        assertTrue(dial.dots.single().next)
    }

    @Test
    fun `week summary matches Orbit's chips`() {
        val week = OrbitDay.week(docs, at.toLocalDate())
        assertEquals(50, week.number)
        assertEquals(LocalDate.of(2026, 12, 7), week.days.first())
        assertEquals(listOf("Werk 11 u", "Privé 9 u", "Sport 7 u"), week.chips.map { it.label })
        assertEquals(2, week.once)
        assertEquals(5, week.blocks.count { it.title == "Diepe focus" })
    }

    @Test
    fun `list planets count open and done tasks like Taken`() {
        val p = OrbitDay.planets(docs, at.toLocalDate()).associateBy { it.name }
        assertEquals(7, p.getValue("Vandaag").open)
        assertEquals(1, p.getValue("Vandaag").done)
        assertEquals(1, p.getValue("Vandaag").overdue)
        assertEquals(0, p.getValue("Binnenkort").open)
        assertEquals(3, p.getValue("Werk").open)
        assertEquals(1, p.getValue("Werk").done)
        assertEquals(3, p.getValue("Privé").open)
        assertEquals(1, p.getValue("Boodschappen").open)
        assertTrue(p.getValue("Ooit").ring)
        assertFalse(p.getValue("Werk").ring)
    }

    @Test
    fun `labels are Orbit's`() {
        assertEquals("Dinsdag 8 december", OrbitDay.eyebrow(LocalDate.of(2026, 12, 8)))
        assertEquals("Goedemorgen", OrbitDay.greeting(10))
        assertEquals("1 u 5 min", OrbitDay.durationLabel(65))
        assertEquals("1 uur", OrbitDay.durationLabel(60))
        assertEquals("Nu bezet", OrbitDay.freeLabel(0))
        assertEquals("sinds gisteren", OrbitDay.overdueLabel(1))
        assertNull(OrbitDay.overdueLabel(0))
    }
}
