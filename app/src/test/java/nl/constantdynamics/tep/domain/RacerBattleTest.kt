package nl.constantdynamics.tep.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class RacerBattleTest {
    private val today = LocalDate.parse("2026-12-08")

    @Test
    fun `racer streak counts back from today or yesterday`() {
        val days = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(3), today.minusDays(5))
        assertEquals(3, Racer.currentStreak(days, today))
        assertEquals(4, Racer.currentStreak(days + today, today))
        assertEquals(0, Racer.currentStreak(setOf(today.minusDays(2)), today))
        assertEquals(4, Racer.longestStreak(days + today))
    }

    @Test
    fun `race ranks today's value against the field like the app`() {
        val past = listOf(5.0, 6.0, 4.0, 3.0).mapIndexed { i, v -> Racer.Run("e$i", today.minusDays(i + 1L), v) }
        val r = Racer.race(past + Racer.Run("now", today, 4.5), 4.5, maximize = true)
        // Field = best 75 % of 5 (6, 5, 4.5) ∪ most recent 25 % (4.5, today's own) → 3 entries, "Position 3 of 4".
        assertEquals(listOf(6.0, 5.0, 4.5), r.field)
        assertEquals(listOf(true, false, false), r.records)
        assertEquals(3, r.position)
        assertEquals(4, r.total)
        assertEquals(5.0, r.nextTarget!!, 0.0)
        assertEquals(0.5, r.distanceToNext!!, 1e-9)
        // Last three by date: 4.5 (today), 5.0, 6.0 → no improvement, so no estimate.
        assertNull(r.estDays)
        val best = Racer.race(past + Racer.Run("now", today, 7.0), 7.0, maximize = true)
        assertTrue(best.personalBest)
        val min = Racer.race(past + Racer.Run("now", today, 3.5), 3.5, maximize = false)
        assertEquals(2, min.position)
    }

    @Test
    fun `race estimates the days to the next position from recent improvement`() {
        val runs = listOf(3.0, 4.0, 5.0, 8.0).mapIndexed { i, v -> Racer.Run("e$i", today.minusDays(3L - i), v) }
        val r = Racer.race(runs, 5.0, maximize = true)
        // Next target 8.0, distance 3.0; improvements 5-4 = 1 and 8-5 = 3 (newest first: 8, 5, 4) → avg 2 → 1 day.
        assertEquals(2, r.position)
        assertEquals(1, r.estDays)
    }

    @Test
    fun `racer habits from synced docs`() {
        val d = docs(
            "habits" to listOf(doc("h1", "name" to "Lezen", "icon" to "📖", "type" to "BOOLEAN", "isArchived" to false, "createdAt" to 1), doc("h2", "name" to "Oud", "isArchived" to true)),
            "entries" to listOf(
                doc("e1", "habitId" to "h1", "date" to "2026-12-08", "completed" to true, "timestamp" to 1),
                doc("e2", "habitId" to "h1", "date" to "2026-12-07", "completed" to true, "timestamp" to 1),
                doc("e3", "habitId" to "h1", "date" to "2026-12-06", "completed" to false, "timestamp" to 1),
            ),
        )
        val h = Racer.habits(d, today)
        assertEquals(1, h.size)
        assertTrue(h[0].doneToday)
        assertEquals(2, h[0].currentStreak)
        assertNull(h[0].race)
    }

    private fun battle(vararg extra: Pair<String, List<kotlinx.serialization.json.JsonObject>>) = docs(
        "settings" to listOf(doc("settings", "checksPerDay" to 4, "windowStart" to "09:00", "windowEnd" to "21:00", "graceMinutes" to 30)),
        "habits" to listOf(doc("a", "name" to "Water", "question" to "Water gedronken?", "createdAt" to 1, "archived" to false), doc("b", "name" to "Weg", "question" to "?", "createdAt" to 2, "archived" to true)),
        *extra,
    )

    @Test
    fun `battle slots are done, missed, open or upcoming`() {
        val d = battle(
            "days" to listOf(doc("2026-12-08", "schedule" to listOf(600, 700, 760, 900))),
            "checks" to listOf(doc("2026-12-08@600", "date" to "2026-12-08", "time" to 600, "answers" to mapOf("a" to "yes"), "answeredAt" to 1, "via" to "app")),
        )
        val t = Battle.today(d, LocalDateTime.parse("2026-12-08T12:50")) // minute 770
        assertEquals(listOf(Battle.SlotState.DONE, Battle.SlotState.MISSED, Battle.SlotState.OPEN, Battle.SlotState.UPCOMING), t.slots.map { it.state })
        assertEquals(760, t.dueMinute)
        assertEquals(1, t.habits.size)
        assertEquals(1, t.habits[0].yes)
    }

    @Test
    fun `battle answer is a checks doc via tep`() {
        val d = battle("days" to listOf(doc("2026-12-08", "schedule" to listOf(760))))
        val (coll, c) = Battle.answer(d, today, 760, mapOf("a" to "no"), Instant.parse("2026-12-08T11:51:00Z"))!!
        assertEquals("checks", coll)
        assertEquals("2026-12-08@760", c.s("id"))
        assertEquals("tep", c.s("via"))
        assertEquals(760L, c.l("time"))
        assertEquals("no", c.o("answers")!!.s("a"))
        assertEquals(Instant.parse("2026-12-08T11:51:00Z").toEpochMilli(), c.l("answeredAt"))
        // Already answered: nothing more.
        assertNull(Battle.answer(docs("checks" to listOf(c)), today, 760, mapOf("a" to "yes"), Instant.now()))
    }

    @Test
    fun `battle streak counts won days, an empty today does not break it`() {
        val by = mapOf(today.minusDays(1) to (2 to 1), today.minusDays(2) to (1 to 1), today.minusDays(3) to (0 to 2))
        assertEquals(2, Battle.streak(by, today))
        assertEquals(3, Battle.streak(by + (today to (1 to 0)), today))
        assertEquals(0, Battle.streak(by + (today to (0 to 1)), today))
    }

    @Test
    fun `legacy history counts in the tallies`() {
        val d = battle("legacy" to listOf(doc("legacy", "legacy" to mapOf("a" to mapOf("2026-12-07" to mapOf("yes" to 3, "no" to 1))))))
        assertEquals(3 to 1, Battle.tallies(d).getValue("a").getValue(today.minusDays(1)))
    }

    @Test
    fun `generateTimes spreads checks over the window`() {
        repeat(50) { seed ->
            val t = Battle.generateTimes(6, 510, 1290, Random(seed))
            assertEquals(6, t.size)
            assertTrue(t.all { it in 510 until 1290 })
            assertTrue(t.zipWithNext().all { (a, b) -> b - a >= 15 })
        }
        assertEquals(2, Battle.generateTimes(10, 600, 630).size)
        assertTrue(Battle.generateTimes(3, 600, 600).isEmpty())
    }

    @Test
    fun `planDay plans the rest of the day pro rata, once`() {
        val d = battle()
        val (coll, day) = Battle.planDay(d, LocalDateTime.parse("2026-12-08T15:00"), Instant.parse("2026-12-08T14:00:00Z"), Random(1))!!
        assertEquals("days", coll)
        assertEquals("2026-12-08", day.s("id"))
        val sched = day.a("schedule")!!.map { it.toString().toInt() }
        assertEquals(2, sched.size) // 4 checks × (21:00 − 15:05) / 12 h ≈ 2
        assertTrue(sched.all { it >= 905 })
        assertNull(Battle.planDay(docs("days" to listOf(day)) .let { it.copy(docs = it.docs + d.docs) }, LocalDateTime.parse("2026-12-08T15:00"), Instant.now()))
        assertNull(Battle.planDay(d, LocalDateTime.parse("2026-12-08T21:30"), Instant.now()))
    }
}
