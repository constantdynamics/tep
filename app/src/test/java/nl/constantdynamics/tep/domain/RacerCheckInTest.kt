package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RacerCheckInTest {
    private val today = LocalDate.parse("2026-11-28") // a Saturday
    private val now = Instant.parse("2026-11-28T09:15:00Z")

    @Test
    fun `the check-in id matches HabitRacer's known answer`() {
        assertEquals("37b920bc-29fb-3881-9941-05a013515c58", RacerCheckIn.entryId("1d0640a5-e093-3a97-a9f4-f7c516f9b351", today))
    }

    private fun habit(id: String, vararg f: Pair<String, Any?>) =
        doc(id, "name" to id, "type" to "BOOLEAN", "isArchived" to false, "frequency" to "DAILY", "createdAt" to 1, *f)

    @Test
    fun `a yes-no check-in is the fixed-id entry, written whole with a stamped updatedAt`() {
        val d = docs("habits" to listOf(habit("h1")))
        val item = RacerCheckIn.items(d, today).single()
        assertFalse(item.done)
        val w = RacerCheckIn.checkIn(d, item, today, null, now).single()
        assertEquals("entries", w.first)
        val e = w.second
        assertEquals(RacerCheckIn.entryId("h1", today), e.s("id"))
        assertEquals("2026-11-28T09:15:00.000Z", e.s("updatedAt"))
        assertEquals(JsonNull, e["deletedAt"])
        assertEquals("h1", e.s("habitId"))
        assertEquals("2026-11-28", e.s("date"))
        assertEquals(true, e.b("completed"))
        assertEquals(JsonNull, e["quantityValue"])
        assertEquals(JsonNull, e["notes"])
        assertEquals(now.toEpochMilli(), e.l("timestamp"))
    }

    @Test
    fun `undo is a tombstone, and checking in again stamps after it`() {
        val id = RacerCheckIn.entryId("h1", today)
        val live = doc(id, "habitId" to "h1", "date" to "2026-11-28", "completed" to true, "quantityValue" to null, "notes" to "fijn", "timestamp" to 1)
        val d = docs("habits" to listOf(habit("h1")), "entries" to listOf(live))
        val item = RacerCheckIn.items(d, today).single()
        assertTrue(item.done)
        val undo = RacerCheckIn.undo(d, item, today, Instant.parse("2026-12-01T07:59:00Z")).single().second
        // The previous updatedAt (2026-12-01T08:00) is later than now: stamp goes 1 ms past it.
        assertEquals("2026-12-01T08:00:00.001Z", undo.s("updatedAt"))
        assertEquals(undo.s("updatedAt"), undo.s("deletedAt"))
        assertEquals("fijn", undo.s("notes"))
        val after = docs("habits" to listOf(habit("h1")), "entries" to listOf(undo))
        val again = RacerCheckIn.checkIn(after, RacerCheckIn.items(after, today).single(), today, null, now).single().second
        assertEquals("2026-12-01T08:00:00.002Z", again.s("updatedAt"))
        assertEquals(JsonNull, again["deletedAt"])
    }

    @Test
    fun `a value decides completed like the phone, and an older-id check-in of today is replaced`() {
        val old = doc("old-26", "habitId" to "km", "date" to "2026-11-28", "completed" to true, "quantityValue" to 3.0, "notes" to null, "timestamp" to 5)
        val d = docs(
            "habits" to listOf(
                habit("km", "type" to "QUANTIFIABLE", "metricType" to "DISTANCE", "unit" to "km", "targetValue" to 5.0),
                habit("sig", "type" to "QUANTIFIABLE", "metricType" to "COUNT", "direction" to "MINIMIZE"),
            ),
            "entries" to listOf(old),
        )
        val items = RacerCheckIn.items(d, today).associateBy { it.id }
        assertEquals(3.0, items.getValue("km").value!!, 1e-9)
        assertEquals(3.0, RacerCheckIn.startValue(items.getValue("km")), 1e-9)
        assertEquals(0.0, RacerCheckIn.startValue(items.getValue("sig")), 1e-9)
        val w = RacerCheckIn.checkIn(d, items.getValue("km"), today, 5.25, now)
        assertEquals(2, w.size)
        assertEquals("old-26", w[0].second.s("id"))
        assertTrue(w[0].second.s("deletedAt") != null)
        assertEquals(5.3, w[1].second.d("quantityValue")!!, 1e-9)
        assertEquals(true, w[1].second.b("completed"))
        // Zero counts as done for "less is better", not otherwise; no value is no check-in.
        assertEquals(true, RacerCheckIn.checkIn(d, items.getValue("sig"), today, 0.0, now).last().second.b("completed"))
        assertEquals(false, RacerCheckIn.checkIn(d, items.getValue("km"), today, 0.0, now).last().second.b("completed"))
        assertTrue(RacerCheckIn.checkIn(d, items.getValue("km"), today, null, now).isEmpty())
    }

    @Test
    fun `schedules mark what is due today`() {
        val d = docs(
            "habits" to listOf(
                habit("week", "frequency" to "WEEKLY", "timesPerWeek" to 2),
                habit("ma", "frequency" to "SPECIFIC_DAYS", "days" to listOf(1, 3)),
                habit("za", "frequency" to "SPECIFIC_DAYS", "days" to listOf(6)),
            ),
            "entries" to listOf(
                doc("e1", "habitId" to "week", "date" to "2026-11-23", "completed" to true),
                doc("e2", "habitId" to "week", "date" to "2026-11-25", "completed" to true),
            ),
        )
        val due = RacerCheckIn.items(d, today).associate { it.id to it.today }
        assertEquals(mapOf("week" to false, "ma" to false, "za" to true), due)
    }

    @Test
    fun `stopwatch start and end write the whole habit doc`() {
        val sw = habit(
            "sw", "type" to "STOPWATCH", "runningSince" to null, "lastEndedAt" to 1_795_800_000_000,
            "stopwatch" to mapOf("mode" to "COUNT_UP", "targetMinutes" to null, "quietHours" to null, "autoRestart" to false),
        )
        val d = docs("habits" to listOf(sw))
        val item = RacerCheckIn.items(d, today).single()
        assertTrue(RacerCheckIn.checkIn(d, item, today, null, now).isEmpty())
        val started = RacerCheckIn.start(d, item, now).single().second
        assertEquals(now.toEpochMilli(), started.l("runningSince"))
        assertEquals("sw", started.s("name"))
        assertEquals(1_795_800_000_000, started.l("lastEndedAt"))
        val running = docs("habits" to listOf(started))
        assertTrue(RacerCheckIn.start(running, RacerCheckIn.items(running, today).single(), now).isEmpty())
        val later = now.plusSeconds(3600)
        val ended = RacerCheckIn.end(running, RacerCheckIn.items(running, today).single(), later).single().second
        assertEquals(JsonNull, ended["runningSince"])
        assertEquals(later.toEpochMilli(), ended.l("lastEndedAt"))
        // With autoRestart the next attempt starts at the same instant.
        val auto = docs("habits" to listOf(JsonObjectWith(started, "stopwatch" to mapOf("mode" to "COUNT_UP", "autoRestart" to true))))
        val restarted = RacerCheckIn.end(auto, RacerCheckIn.items(auto, today).single(), later).single().second
        assertEquals(later.toEpochMilli(), restarted.l("runningSince"))
        assertEquals(later.toEpochMilli(), restarted.l("lastEndedAt"))
    }

    @Test
    fun `numbers read the Dutch way`() {
        assertEquals("5", RacerCheckIn.format(5.0))
        assertEquals("2,5", RacerCheckIn.format(2.5))
        assertEquals("3 d 4 u", RacerCheckIn.elapsed(0, Instant.ofEpochMilli((3 * 1440 + 4 * 60 + 7) * 60_000L)))
        assertEquals("2 u 05", RacerCheckIn.elapsed(0, Instant.ofEpochMilli(125 * 60_000L)))
        assertNull(RacerCheckIn.items(docs(), today).firstOrNull())
    }

    @Suppress("TestFunctionName")
    private fun JsonObjectWith(o: kotlinx.serialization.json.JsonObject, vararg f: Pair<String, Any?>) =
        kotlinx.serialization.json.JsonObject(o + f.associate { it.first to j(it.second) })
}
