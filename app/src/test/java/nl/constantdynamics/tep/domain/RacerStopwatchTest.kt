package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.racer.RacerStopwatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** HabitRacer 2.6's running stopwatch attempts, with the app's counted time, milestones and copy. */
class RacerStopwatchTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.parse("2026-12-08T10:40").toInstant(zone)

    private fun at(s: String) = LocalDateTime.parse(s).toInstant(zone).toEpochMilli()

    private fun habit(id: String, order: Int, vararg f: Pair<String, Any?>) =
        doc(id, "name" to "Gewoonte $id", "type" to "STOPWATCH", "isArchived" to false, "createdAt" to 1, "sortOrder" to order, *f)

    @Test
    fun `only stopwatch habits with a running attempt, in the app's order`() {
        val d = docs(
            "habits" to listOf(
                habit("b", 2, "runningSince" to at("2026-12-08T08:00")),
                habit("a", 1, "runningSince" to at("2026-12-07T08:00")),
                habit("c", 3, "runningSince" to null),
                doc("x", "name" to "Lezen", "type" to "BOOLEAN", "isArchived" to false),
            ),
        )
        assertEquals(listOf("a", "b"), RacerStopwatch.running(d).map { it.id })
    }

    @Test
    fun `count-up fills the ring towards the next milestone with ticks at those passed`() {
        // Wo 25 nov 08:15 to di 8 dec 10:40 is 13 d 2 u 25 min: past 1 week, on the way to 2 weken.
        val d = docs("habits" to listOf(habit("a", 1, "name" to "Niet roken", "runningSince" to at("2026-11-25T08:15"))))
        val v = RacerStopwatch.view(RacerStopwatch.running(d).single(), now, zone)
        assertEquals("13 d 2 u", v.time)
        assertEquals("Gestart wo 25 nov, 08:15", v.started)
        assertEquals("Volgende mijlpaal:", v.goalLabel)
        assertEquals("2 weken", v.goalValue)
        assertEquals("nog 21 u 35 min", v.goalNote)
        assertEquals(listOf(1f / 14, 3f / 14, 7f / 14), v.ticks)
        assertTrue(v.ring > 0.93f && v.ring < 0.94f)
        assertNull(v.quietNote)
    }

    @Test
    fun `count-down shows the target, then the time beyond it`() {
        val sw = mapOf("mode" to "COUNT_DOWN", "targetMinutes" to 960, "quietHours" to null)
        val before = docs("habits" to listOf(habit("a", 1, "stopwatch" to sw, "runningSince" to at("2026-12-07T20:00"))))
        val v1 = RacerStopwatch.view(RacerStopwatch.running(before).single(), now, zone)
        assertEquals("14 u 40 min", v1.time)
        assertEquals("Doel:", v1.goalLabel)
        assertEquals("16 uur", v1.goalValue)
        assertEquals("nog 1 u 20 min", v1.goalNote)
        val after = docs("habits" to listOf(habit("a", 1, "stopwatch" to sw, "runningSince" to at("2026-12-07T17:20"))))
        val v2 = RacerStopwatch.view(RacerStopwatch.running(after).single(), now, zone)
        assertEquals("17 u 20 min", v2.time)
        assertEquals("Doel gehaald", v2.goalLabel)
        assertEquals("+1 u 20 min extra", v2.goalNote)
        assertEquals(1f, v2.ring)
        assertTrue(v2.reached)
    }

    @Test
    fun `hours that do not count stand still, and a day is what is left of it`() {
        val quiet = RacerStopwatch.QuietHours(LocalTime.of(22, 0), LocalTime.of(7, 0))
        // Mon 20:00 to Wed 10:40: counted 2 u + 15 u + 3 u 40 min = 20 u 40 min; a day counts 15 u, so "1 d 5 u".
        val c = RacerStopwatch.counted(Instant.ofEpochMilli(at("2026-12-07T20:00")), Instant.ofEpochMilli(at("2026-12-09T10:40")), quiet, zone)
        assertEquals(Duration.ofHours(2 + 15 + 3).plusMinutes(40), c)
        assertEquals("1 d 5 u", RacerStopwatch.compact(c, Duration.ofHours(15)))
        val sw = mapOf("mode" to "COUNT_UP", "quietHours" to mapOf("start" to "22:00", "end" to "07:00"))
        val d = docs("habits" to listOf(habit("a", 1, "stopwatch" to sw, "runningSince" to at("2026-12-06T20:00"))))
        val v = RacerStopwatch.view(RacerStopwatch.running(d).single(), now, zone)
        assertEquals("1 d 5 u", v.time)
        assertEquals("Telt niet mee tussen 22:00 en 07:00", v.quietNote)
        assertEquals("1 dag", RacerStopwatch.Milestone.DAY_1.label)
    }

    @Test
    fun `durations read like the app`() {
        assertEquals("< 1 min", RacerStopwatch.compact(Duration.ofSeconds(59)))
        assertEquals("2 d", RacerStopwatch.compact(Duration.ofDays(2)))
        assertEquals("3 d 12 min", RacerStopwatch.compact(Duration.ofDays(3).plusMinutes(12)))
        assertEquals("16 u", RacerStopwatch.remaining(Duration.ofHours(16).minusSeconds(30)))
        assertEquals("2 dagen 4 uur", RacerStopwatch.targetDuration(2 * 1440 + 240))
        assertEquals("1 uur 1 minuut", RacerStopwatch.targetDuration(61))
    }
}
