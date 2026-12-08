package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class OrbitTest {
    private val today = LocalDate.parse("2026-12-08") // a Tuesday

    private fun task(id: String, vararg f: Pair<String, Any?>) =
        doc(id, "title" to id, "checklist" to listOf<Any>(), "doneAt" to null, "order" to 0, "createdAt" to "2026-12-01T08:00:00.000Z", *f)

    @Test
    fun `vandaag holds overdue and today, sorted like Orbit`() {
        val d = docs(
            "tasks" to listOf(
                task("later", "due" to "2026-12-09"),
                task("ooit"),
                task("plain", "due" to "2026-12-08"),
                task("timed", "due" to "2026-12-08", "dueTime" to "14:00"),
                task("early", "due" to "2026-12-08", "dueTime" to "09:00"),
                task("late", "due" to "2026-12-06"),
                task("done", "due" to "2026-12-08", "doneAt" to "2026-12-08T07:00:00.000Z"),
                task("prio", "due" to "2026-12-08", "priority" to 1),
                task("gone", "due" to "2026-12-08", "deletedAt" to "2026-12-08T07:00:00.000Z"),
            ),
        )
        val list = Orbit.todayTasks(d, today)
        assertEquals(listOf("late", "early", "timed", "prio", "plain"), list.map { it.id })
        assertEquals(2, list.first().overdueDays)
    }

    @Test
    fun `nextDue follows Orbit's recurrence rules`() {
        fun rec(vararg f: Pair<String, Any?>) = j(mapOf(*f)) as kotlinx.serialization.json.JsonObject
        assertEquals(LocalDate.parse("2026-12-09"), Orbit.nextDue(rec("freq" to "daily", "interval" to 1), today, today))
        // Friday → next working day is Monday.
        assertEquals(LocalDate.parse("2026-12-14"), Orbit.nextDue(rec("freq" to "weekdays", "interval" to 1), LocalDate.parse("2026-12-11"), LocalDate.parse("2026-12-11")))
        // Weekly on Monday and Thursday, from Tuesday → Thursday.
        assertEquals(LocalDate.parse("2026-12-10"), Orbit.nextDue(rec("freq" to "weekly", "interval" to 1, "byWeekday" to listOf(0, 3)), today, today))
        // Every 2 weeks on Monday, from Tuesday → Monday after next week.
        assertEquals(LocalDate.parse("2026-12-21"), Orbit.nextDue(rec("freq" to "weekly", "interval" to 2, "byWeekday" to listOf(0)), today, today))
        assertEquals(LocalDate.parse("2027-01-08"), Orbit.nextDue(rec("freq" to "monthly", "interval" to 1), today, today))
        // An old due date jumps past today.
        assertEquals(LocalDate.parse("2026-12-09"), Orbit.nextDue(rec("freq" to "daily", "interval" to 1), LocalDate.parse("2026-11-01"), today))
    }

    @Test
    fun `completing a recurring task writes doneAt and the next one`() {
        val d = docs(
            "tasks" to listOf(
                task(
                    "t1", "due" to "2026-12-08", "dueTime" to "10:00", "notes" to "n", "listId" to "l1", "priority" to 2,
                    "recurrence" to mapOf("freq" to "daily", "interval" to 1),
                    "checklist" to listOf(mapOf("id" to "chk-a", "title" to "stap", "done" to true)),
                ),
            ),
        )
        val now = Instant.parse("2026-12-08T09:30:00Z")
        val out = Orbit.complete(d, "t1", now, ZoneOffset.UTC)
        assertEquals(2, out.size)
        val (c1, done) = out[0]
        assertEquals("tasks", c1)
        assertEquals("2026-12-08T09:30:00.000Z", done.s("doneAt"))
        assertEquals("2026-12-08T09:30:00.000Z", done.s("updatedAt"))
        val next = out[1].second
        assertTrue(next.s("id")!!.matches(Regex("^task-[0-9a-z]{12}$")))
        assertEquals("2026-12-09", next.s("due"))
        assertEquals("10:00", next.s("dueTime"))
        assertEquals(JsonNull, next["doneAt"])
        assertEquals("l1", next.s("listId"))
        val chk = next.a("checklist")!![0] as kotlinx.serialization.json.JsonObject
        assertEquals(JsonPrimitive(false), chk["done"])
        assertNotEquals("chk-a", chk.s("id"))
        // Completing it again does nothing.
        val after = docs("tasks" to listOf(done))
        assertTrue(Orbit.complete(after, "t1", now, ZoneOffset.UTC).isEmpty())
    }

    @Test
    fun `agenda builds routines, once-moments and exceptions`() {
        val d = docs(
            "categories" to listOf(doc("c1", "name" to "Werk", "color" to "#112233")),
            "moments" to listOf(
                doc("r1", "kind" to "routine", "title" to "Stand-up", "weekdays" to listOf(1), "start" to "09:30", "end" to "09:45", "allDay" to false, "categoryId" to "c1", "color" to null, "prep" to listOf<Any>()),
                doc("r2", "kind" to "routine", "title" to "Sport", "weekdays" to listOf(1), "start" to "18:00", "end" to "19:00", "allDay" to false, "prep" to listOf<Any>()),
                doc("r3", "kind" to "routine", "title" to "Verplaatst", "weekdays" to listOf(0), "start" to "11:00", "end" to "12:00", "allDay" to false, "prep" to listOf<Any>()),
                doc("o1", "kind" to "once", "title" to "Tandarts", "date" to "2026-12-08", "start" to "14:00", "end" to "14:30", "allDay" to false, "color" to "#AA0000", "prep" to listOf(mapOf("id" to "p1"))),
                doc("o2", "kind" to "once", "title" to "Morgen", "date" to "2026-12-09", "start" to "14:00", "end" to "14:30", "allDay" to false),
            ),
            "exceptions" to listOf(
                doc("x1", "momentId" to "r2", "date" to "2026-12-08", "skip" to true, "change" to null),
                doc("x2", "momentId" to "r3", "date" to "2026-12-07", "skip" to false, "change" to mapOf("date" to "2026-12-08", "start" to "16:00", "end" to "16:30")),
            ),
            "prepChecks" to listOf(doc("o1@2026-12-08", "done" to listOf("p1"))),
        )
        val occ = Orbit.occurrencesOn(d, today)
        assertEquals(listOf("Stand-up", "Tandarts", "Verplaatst"), occ.map { it.title })
        assertEquals(0xFF112233, occ[0].color)
        assertEquals(0xFFAA0000, occ[1].color)
        assertEquals(1, occ[1].prepDone)
        assertEquals(LocalDateTime.parse("2026-12-08T16:00"), occ[2].startAt)
    }

    @Test
    fun `startingSoon finds an appointment within ten minutes`() {
        val d = docs("moments" to listOf(doc("o1", "kind" to "once", "title" to "Bellen", "date" to "2026-12-08", "start" to "10:00", "end" to "10:15", "allDay" to false)))
        assertNull(Orbit.startingSoon(d, LocalDateTime.parse("2026-12-08T09:40")))
        val soon = Orbit.startingSoon(d, LocalDateTime.parse("2026-12-08T09:52"))
        assertTrue(soon is Orbit.Soon.Moment)
        assertNull(Orbit.startingSoon(d, LocalDateTime.parse("2026-12-08T10:00")))
    }
}
