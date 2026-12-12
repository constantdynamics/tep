package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.racer.CircuitCarKind
import nl.constantdynamics.tep.racer.CircuitRelation
import nl.constantdynamics.tep.racer.CircuitTexts
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.racer.SectorColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** The HabitRacer 2.5 circuit and the Habit Battle v4 numbers that Tep works out from the synced docs. */
class AppLooksTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-08")

    private fun ts(date: LocalDate, h: Int, m: Int) = date.atTime(h, m).toInstant(zone).toEpochMilli()

    private fun racer(vararg entries: Triple<String, LocalDate, Pair<Int, Int>>) = docs(
        "habits" to listOf(
            doc("a", "name" to "Mediteren", "type" to "BOOLEAN", "isArchived" to false, "createdAt" to ts(today.minusDays(20), 8, 0), "sortOrder" to 1),
            doc("b", "name" to "Lezen", "type" to "BOOLEAN", "isArchived" to false, "createdAt" to ts(today.minusDays(20), 8, 0), "sortOrder" to 2),
            doc("c", "name" to "Oud", "isArchived" to true),
        ),
        "entries" to entries.mapIndexed { i, (h, d, t) ->
            doc("e$i", "habitId" to h, "date" to d.toString(), "completed" to true, "timestamp" to ts(d, t.first, t.second))
        },
    )

    @Test
    fun `circuit day view ranks you against your own past at the same time of day`() {
        val y = today.minusDays(1)
        val d = racer(
            Triple("a", today, 7 to 0),
            Triple("a", y, 6 to 0), Triple("b", y, 9 to 0),
            Triple("a", today.minusDays(7), 12 to 0),
        )
        val view = RacerCircuit.day(d, today.atTime(10, 0), zone)
        assertEquals(2, view.total)
        assertEquals(1, view.doneSectors)
        // Done first; yesterday at 06:00 was earlier, so today's 07:00 is yellow.
        assertEquals(listOf("a", "b"), view.sectors.map { it.habitId })
        assertEquals(SectorColor.YELLOW, view.sectors[0].color)
        val yesterday = view.cars.first { it.kind == CircuitCarKind.YESTERDAY }
        assertEquals(2.0, yesterday.progress, 0.0)
        assertEquals(CircuitRelation.AHEAD, yesterday.relation)
        // Last week had nothing by 10:00: level with nobody, behind you.
        val lastWeek = view.cars.first { it.kind == CircuitCarKind.LAST_WEEK }
        assertEquals(0.0, lastWeek.progress, 0.0)
        assertEquals(CircuitRelation.BEHIND, lastWeek.relation)
        assertEquals("P3 / 5", CircuitTexts.position(view))
        assertEquals("+1 sector", CircuitTexts.gap(yesterday, view))
    }

    @Test
    fun `an earliest-ever check-in is a purple sector`() {
        val d = racer(Triple("a", today, 5 to 30), Triple("a", today.minusDays(1), 6 to 0), Triple("a", today.minusDays(2), 6 to 30))
        val view = RacerCircuit.day(d, today.atTime(8, 0), zone)
        assertEquals(SectorColor.PURPLE, view.sectors.first().color)
    }

    @Test
    fun `week view counts laps from Monday`() {
        // Tuesday: Monday both done (a full lap), today one of two by now.
        val monday = today.minusDays(1)
        val d = racer(Triple("a", monday, 7 to 0), Triple("b", monday, 8 to 0), Triple("a", today, 7 to 0))
        val view = RacerCircuit.week(d, today.atTime(9, 0), zone)
        assertEquals(2, view.lap)
        assertEquals(1.5, view.you.progress, 1e-9)
        assertEquals("Ronde 2 van 7", CircuitTexts.lap(view))
    }

    @Test
    fun `x keer per week rests once the target is met, stopwatch habits without their attempts stay out of the circuit`() {
        // Tuesday. "Zwemmen" 1x per week was done on Monday, so it rests; "Fietsen" 2x per week is still due.
        val monday = today.minusDays(1)
        fun habit(id: String, name: String, order: Int, vararg f: Pair<String, Any?>) = doc(
            id, "name" to name, "isArchived" to false, "createdAt" to ts(today.minusDays(20), 8, 0), "sortOrder" to order, *f,
        )
        val d = docs(
            "meta" to listOf(doc("app", "app" to "habitracer", "format" to 1)),
            "habits" to listOf(
                habit("w", "Zwemmen", 1, "type" to "BOOLEAN", "frequency" to "WEEKLY", "timesPerWeek" to 1),
                habit("v", "Fietsen", 2, "type" to "BOOLEAN", "frequency" to "WEEKLY", "timesPerWeek" to 2, "colorArgb" to 0xFFFF3D7F),
                habit("s", "Niet roken", 3, "type" to "STOPWATCH", "runningSince" to ts(today.minusDays(2), 21, 0)),
            ),
            "entries" to listOf(
                doc("e1", "habitId" to "w", "date" to monday.toString(), "completed" to true, "timestamp" to ts(monday, 7, 0)),
                doc("e2", "habitId" to "v", "date" to monday.toString(), "completed" to true, "timestamp" to ts(monday, 8, 0)),
            ),
        )
        val view = RacerCircuit.day(d, today.atTime(10, 0), zone)
        assertEquals(listOf("v"), view.sectors.map { it.habitId })
        assertEquals(0, view.doneSectors)
        assertEquals(0xFFFF3D7F, view.sectors[0].habitColor)
        // Yesterday by 10:00 Fietsen was done at 08:00.
        assertEquals(1.0, view.cars.first { it.kind == CircuitCarKind.YESTERDAY }.progress, 0.0)
        // The week: Monday's lap (Zwemmen and Fietsen) in full, today none of one so far.
        val week = RacerCircuit.week(d, today.atTime(10, 0), zone)
        assertEquals(1.0, week.you.progress, 1e-9)
        // Only stopwatch habits of an app before 2.10 (no endedAttempts): nothing to race with, so Tep skips the screen.
        assertTrue(RacerCircuit.hasHabits(d))
        assertFalse(RacerCircuit.hasHabits(docs("habits" to listOf(habit("s", "Niet roken", 1, "type" to "STOPWATCH")))))
        assertTrue(RacerCircuit.hasHabits(docs("habits" to listOf(habit("s", "Niet roken", 1, "type" to "STOPWATCH", "endedAttempts" to emptyList<Any>())))))
    }

    @Test
    fun `battle ratio colour runs pink, amber, mint like the app`() {
        assertEquals(0xFFFF3D7F, Battle.ratioColor(0.0))
        assertEquals(0xFFFFB020, Battle.ratioColor(0.5))
        assertEquals(0xFF00FFA3, Battle.ratioColor(1.0))
    }

    @Test
    fun `battle habits get their own icon and colour, the week duel compares with last week`() {
        val d = docs(
            "habits" to listOf(
                doc("a", "name" to "Water drinken", "question" to "Water gedronken?", "createdAt" to 1, "archived" to false),
                doc("b", "name" to "Rechtop", "question" to "?", "icon" to "accessibility_new", "color" to "cyan", "createdAt" to 2, "archived" to false),
            ),
            "checks" to listOf(
                doc("2026-12-07@600", "date" to "2026-12-07", "time" to 600, "answers" to mapOf("a" to "yes", "b" to "yes")),
                doc("2026-12-01@600", "date" to "2026-12-01", "time" to 600, "answers" to mapOf("a" to "yes", "b" to "no")),
            ),
        )
        val t = Battle.today(d, LocalDateTime.parse("2026-12-08T12:00"))
        assertEquals("water_drop", t.habits[0].icon)
        assertEquals(0xFF8B5CFF, t.habits[0].color)
        assertEquals("accessibility_new", t.habits[1].icon)
        assertEquals(0xFF00E5FF, t.habits[1].color)
        assertEquals(100, t.duel.thisWeek)
        assertEquals(50, t.duel.lastWeek)
        assertEquals(50, t.duel.delta)
        assertNull(t.score)
        assertTrue(t.slots.isEmpty())
    }
}
