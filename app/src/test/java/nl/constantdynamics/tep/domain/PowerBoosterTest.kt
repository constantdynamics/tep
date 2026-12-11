package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.lan.TabletAction
import nl.constantdynamics.tep.sync.lan.TabletChoice
import nl.constantdynamics.tep.sync.lan.TabletCount
import nl.constantdynamics.tep.sync.lan.TabletDay
import nl.constantdynamics.tep.sync.lan.TabletMoment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class PowerBoosterTest {
    private val day = TabletDay(
        date = "2026-12-08", title = "Dinsdag 8 december", dayType = "Thuisdag", wake = "2026-12-08T07:00", bed = "2026-12-08T23:00",
        lead = 5, grace = 20, checkedIn = true,
        moments = listOf(
            TabletMoment("water-wake", "water", "drop", "Glas water", "300 ml", time = "2026-12-08T07:05", status = "done"),
            TabletMoment("coffee-1", "coffee", "coffee", "Koffie 1", time = "2026-12-08T08:30", status = "open",
                choices = listOf(TabletChoice("rooibos", "Rooibos", "", "plant"))),
            TabletMoment("water-2", "water", "drop", "Glas water", "250 ml", time = "2026-12-08T09:30", status = "open"),
            TabletMoment("move-1", "movement", "person-simple-run", "Schouders los", time = "2026-12-08T10:30", status = "open",
                film = "https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/schouders-rollen.webp"),
        ),
        progress = listOf(TabletCount("coffee", "Koffie", 0, 2), TabletCount("water", "Water", 300, 2000, "ml")),
    )

    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 8, h, m)
    private fun ms(t: LocalDateTime) = t.toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun docs(vararg actions: TabletAction) = SourceDocs(
        mapOf(
            PowerBooster.DAY to mapOf("today" to PowerBooster.dayDoc(day, 1)),
            PowerBooster.ACTIONS to actions.associate { it.id to PowerBooster.actionDoc(it) },
        ),
    )

    @Test
    fun `the moment comes forward a few minutes before and stays until it is ticked off`() {
        val v = PowerBooster.view(docs(), ZoneOffset.UTC)!!
        assertNull(v.atHand(at(8, 20)))
        assertEquals("coffee-1", v.focus(at(8, 20))?.id) // still the next one
        assertEquals("coffee-1", v.atHand(at(8, 25))?.id)
        assertEquals("coffee-1", v.atHand(at(8, 55))?.id) // late, not yet ticked off
        assertEquals(listOf("water-2", "move-1"), v.rest(at(8, 25), v.focus(at(8, 25))).map { it.id })
        assertTrue(v.current(at(12, 0)))
        assertFalse(v.current(LocalDateTime.of(2026, 12, 9, 12, 0)))
    }

    @Test
    fun `the film of an exercise comes along, kept with the day`() {
        val v = PowerBooster.view(docs(), ZoneOffset.UTC)!!
        assertEquals(
            "https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/schouders-rollen.webp",
            v.moments.first { it.id == "move-1" }.film,
        )
        assertNull(v.moments.first { it.id == "coffee-1" }.film)
    }

    @Test
    fun `a new wake-up time shows at once and moves the open moments along`() {
        val v = PowerBooster.view(
            docs(TabletAction("w", "wake", "wake", "2026-12-08", at = ms(at(8, 40)), time = "08:00")),
            ZoneOffset.UTC,
        )!!
        assertEquals(at(8, 0), v.wake)
        assertTrue(v.wakePending)
        val byId = v.moments.associateBy { it.id }
        assertEquals(at(7, 5), byId.getValue("water-wake").time) // done: stays
        assertEquals(at(9, 30), byId.getValue("coffee-1").time)
        assertTrue(byId.getValue("coffee-1").pending)
        // Without a wake tap nothing is pending, and the picker never offers a time in the future.
        assertFalse(PowerBooster.view(docs(), ZoneOffset.UTC)!!.wakePending)
        val options = nl.constantdynamics.tep.ui.screens.wakeOptions(at(7, 0), at(8, 10))
        assertEquals(at(5, 30), options.first())
        assertEquals(at(8, 0), options.last())
        assertTrue(at(7, 0) in options)
        assertTrue(nl.constantdynamics.tep.ui.screens.wakeOptions(at(7, 10), at(12, 0)).contains(at(7, 10)))
    }

    @Test
    fun `taps show at once until the phone confirms them`() {
        val v = PowerBooster.view(
            docs(
                TabletAction("a", "done", "coffee-1", "2026-12-08", at = ms(at(8, 31))),
                TabletAction("b", "later", "water-2", "2026-12-08", minutes = 30, at = ms(at(9, 31))),
                TabletAction("c", "choose", "move-1", "2026-12-08", choiceId = "nope", at = ms(at(9, 32))),
                TabletAction("d", "done", "water-wake", "2026-12-07", at = ms(at(9, 33))), // another day: ignored
            ),
            ZoneOffset.UTC,
        )!!
        val byId = v.moments.associateBy { it.id }
        assertTrue(byId.getValue("coffee-1").done && byId.getValue("coffee-1").pending)
        assertEquals(at(10, 1), byId.getValue("water-2").time)
        assertTrue(byId.getValue("move-1").done)
        assertEquals(1, v.progress.first { it.kind == "coffee" }.done)
        assertNull(v.atHand(at(8, 35)))
        // Undo after the tick: open again.
        val u = PowerBooster.view(
            docs(
                TabletAction("a", "done", "coffee-1", "2026-12-08", at = ms(at(8, 31))),
                TabletAction("z", "undo", "coffee-1", "2026-12-08", at = ms(at(8, 32))),
            ),
            ZoneOffset.UTC,
        )!!
        assertTrue(u.moments.first { it.id == "coffee-1" }.open)
        assertEquals(0, u.progress.first { it.kind == "coffee" }.done)
    }

    @Test
    fun `a choice takes its own title and water counts in ml`() {
        val v = PowerBooster.view(
            docs(
                TabletAction("a", "choose", "coffee-1", "2026-12-08", choiceId = "rooibos", at = 1),
                TabletAction("b", "done", "water-2", "2026-12-08", at = 2),
            ),
            ZoneOffset.UTC,
        )!!
        assertEquals("Rooibos", v.moments.first { it.id == "coffee-1" }.title)
        assertEquals(550, v.progress.first { it.kind == "water" }.done)
    }
}
