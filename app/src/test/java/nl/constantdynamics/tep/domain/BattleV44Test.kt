package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** Habit Battle v4.4 on Tep: weekdays and frequency per habit, `days.asks`, pauses and deleted habits. */
class BattleV44Test {
    private val today = LocalDate.parse("2026-12-08") // a Tuesday (ISO 2)
    private val noon = LocalDateTime.parse("2026-12-08T12:50") // minute 770

    private fun habit(id: String, created: Int, vararg f: Pair<String, Any?>) =
        doc(id, "name" to "Gewoonte $id", "question" to "Vraag $id?", "createdAt" to created, "archived" to false, *f)

    private val settings = doc("settings", "checksPerDay" to 4, "windowStart" to "09:00", "windowEnd" to "21:00", "graceMinutes" to 30)

    @Test
    fun `a check asks the habits of its asks entry, only habits of today take part`() {
        val habits = listOf(habit("a", 1), habit("b", 2, "days" to listOf(2)), habit("c", 3, "days" to listOf(1, 3)))
        val d = docs(
            "settings" to listOf(settings),
            "habits" to habits,
            "days" to listOf(doc("2026-12-08", "schedule" to listOf(760), "asks" to mapOf("760" to listOf("b", "c")))),
        )
        val t = Battle.today(d, noon)
        assertEquals(listOf("a", "b"), t.habits.map { it.id })
        assertEquals(760, t.dueMinute)
        // "c" does not take part on Tuesday, so only "b" is asked.
        assertEquals(listOf("b"), t.asked.map { it.id })
        // Without asks every habit of today is asked.
        val plain = docs("settings" to listOf(settings), "habits" to habits, "days" to listOf(doc("2026-12-08", "schedule" to listOf(760))))
        assertEquals(listOf("a", "b"), Battle.today(plain, noon).asked.map { it.id })
    }

    @Test
    fun `a pause covers its days up to and including the end, without checks`() {
        val d = docs(
            "settings" to listOf(settings),
            "habits" to listOf(habit("a", 1)),
            "days" to listOf(doc("2026-12-08", "schedule" to listOf(760))),
            "pauses" to listOf(doc("p1", "startDate" to "2026-12-07", "endDate" to "2026-12-08")),
        )
        val t = Battle.today(d, noon)
        assertEquals(Battle.Pause(LocalDate.parse("2026-12-07"), LocalDate.parse("2026-12-08")), t.pause)
        assertNull(t.dueMinute)
        assertEquals(emptyList<Battle.Slot>(), t.slots)
        val open = docs("settings" to listOf(settings), "habits" to listOf(habit("a", 1)), "pauses" to listOf(doc("p2", "startDate" to "2026-12-01", "endDate" to null)))
        assertNull(Battle.planDay(open, noon, Instant.now()))
        // A pause that ended yesterday, or one with a tombstone, no longer counts.
        val over = docs("pauses" to listOf(doc("p3", "startDate" to "2026-12-01", "endDate" to "2026-12-07"), tomb("p4")))
        assertNull(Battle.pauseOn(over, today))
    }

    private fun tomb(id: String) = JsonObject(mapOf("id" to JsonPrimitive(id), "updatedAt" to JsonPrimitive("2026-12-08T08:00:00.000Z"), "deletedAt" to JsonPrimitive("2026-12-08T08:00:00.000Z")))

    @Test
    fun `planning a day assigns the habits by frequency, as the app's DayPlanner`() {
        val d = docs("settings" to listOf(settings), "habits" to listOf(habit("a", 1), habit("b", 2, "frequency" to 25), habit("c", 3, "days" to listOf(1))))
        val (_, day) = Battle.planDay(d, LocalDateTime.parse("2026-12-08T07:00"), Instant.parse("2026-12-08T06:00:00Z"), Random(3))!!
        val schedule = day.a("schedule")!!.map { it.toString().toInt() }
        assertEquals(4, schedule.size)
        val asks = day.o("asks")!!
        assertEquals(schedule.map { it.toString() }.toSet(), asks.keys)
        val lists = schedule.map { m -> (asks[m.toString()] as kotlinx.serialization.json.JsonArray).map { (it as JsonPrimitive).content } }
        assertEquals(4, lists.count { "a" in it })
        assertEquals(1, lists.count { "b" in it })
        assertEquals(0, lists.count { "c" in it })
        // Order within a check follows the habits' order.
        lists.filter { "b" in it }.forEach { assertEquals(listOf("a", "b"), it) }
    }

    @Test
    fun `checks per frequency round half up and give at least one`() {
        assertEquals(6, Battle.checksForFrequency(6, 100))
        assertEquals(5, Battle.checksForFrequency(6, 75))
        assertEquals(3, Battle.checksForFrequency(6, 50))
        assertEquals(2, Battle.checksForFrequency(6, 25))
        assertEquals(1, Battle.checksForFrequency(1, 25))
        assertEquals(0, Battle.checksForFrequency(0, 50))
    }

    @Test
    fun `the answers of a deleted habit no longer count`() {
        val lastWeek = "2026-12-01"
        val d = docs(
            "settings" to listOf(settings),
            "habits" to listOf(habit("a", 1), tomb("x")),
            "checks" to listOf(
                doc("$lastWeek@600", "date" to lastWeek, "time" to 600, "answers" to mapOf("a" to "yes", "x" to "no"), "answeredAt" to 1, "via" to "app"),
            ),
        )
        assertEquals(100, Battle.today(d, noon).duel.lastWeek)
    }
}
