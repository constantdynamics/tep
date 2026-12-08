package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class OrbitPlusTest {
    private val today = LocalDate.parse("2026-12-08") // Tuesday of ISO week 50

    private fun goal(id: String, kind: String, target: Int, done: Int, points: Int, order: Int, week: String = "2026-W50", vararg f: Pair<String, Any?>) =
        doc(id, "week" to week, "title" to id, "kind" to kind, "target" to target, "done" to done, "points" to points, "order" to order, *f)

    @Test
    fun `week keys follow ISO weeks`() {
        assertEquals("2026-W50", OrbitPlus.weekKey(today))
        assertEquals("2026-W53", OrbitPlus.weekKey(LocalDate.parse("2027-01-01"))) // Friday: still the old year's week
        assertEquals("2027-W01", OrbitPlus.weekKey(LocalDate.parse("2027-01-04")))
        assertEquals("2026-W01", OrbitPlus.weekKey(LocalDate.parse("2025-12-29"))) // Monday whose Thursday is in 2026
    }

    @Test
    fun `score counts partial count goals pro rata and compares the unrounded percentage`() {
        val d = docs(
            "goals" to listOf(
                goal("sport", "count", 3, 2, 30, 1),
                goal("aangifte", "check", 1, 1, 10, 2),
                goal("weg", "check", 1, 1, 50, 3, "2026-W50", "deletedAt" to "2026-12-07T10:00:00.000Z"),
                goal("vorige", "check", 1, 0, 50, 1, "2026-W49"),
            ),
        )
        val goals = OrbitPlus.goalsOfWeek(d, "2026-W50")
        assertEquals(listOf("sport", "aangifte"), goals.map { it.id })
        val s = OrbitPlus.score(goals, OrbitPlus.GoalPrefs())
        assertEquals(30.0, s.earned, 1e-9)
        assertEquals(40, s.total)
        assertEquals(75, s.percent)
        assertEquals(OrbitPlus.Tier.BRONS, s.tier)
        assertTrue(s.earns)
        assertEquals("2 van 3", goals[0].label)
        assertEquals("Gedaan", goals[1].label)
    }

    @Test
    fun `three thirds reach gold despite float noise, all-zero points weigh goals equally`() {
        val thirds = (1..3).map { OrbitPlus.Goal("g$it", "g$it", true, 3, 3, 1) }
        assertEquals(OrbitPlus.Tier.GOUD, OrbitPlus.score(thirds, OrbitPlus.GoalPrefs()).tier)
        val zero = listOf(OrbitPlus.Goal("a", "a", false, 1, 1, 0), OrbitPlus.Goal("b", "b", false, 1, 0, 0))
        val s = OrbitPlus.score(zero, OrbitPlus.GoalPrefs())
        assertEquals(50, s.percent)
        assertEquals(OrbitPlus.Tier.GEEN, s.tier)
        assertFalse(s.earns)
        // Over target counts as the target, a check goal is always target 1.
        val over = OrbitPlus.goalsOfWeek(docs("goals" to listOf(goal("x", "count", 2, 5, 10, 1), goal("y", "check", 7, 3, 10, 2))), "2026-W50")
        assertEquals(1, over[1].target)
        assertEquals(100, OrbitPlus.score(over, OrbitPlus.GoalPrefs()).percent)
    }

    @Test
    fun `thresholds come from Orbit's settings and stay ordered`() {
        val d = docs("settings" to listOf(doc("settings", "goals" to mapOf("brons" to 50, "zilver" to 40, "goud" to 120, "minimum" to 30))))
        assertEquals(OrbitPlus.GoalPrefs(50, 50, 100, 30), OrbitPlus.goalPrefs(d))
        assertEquals(OrbitPlus.GoalPrefs(), OrbitPlus.goalPrefs(docs()))
    }

    @Test
    fun `spaarpot is banked weeks minus purchases, with the next reward as incentive`() {
        val d = docs(
            "weeks" to listOf(doc("2026-W48", "banked" to 30), doc("2026-W49", "banked" to 0), doc("2026-W47", "banked" to 40, "deletedAt" to "2026-12-01T00:00:00.000Z")),
            "purchases" to listOf(doc("p1", "cost" to 12), doc("p2", "cost" to 50, "deletedAt" to "2026-12-02T00:00:00.000Z")),
            "rewards" to listOf(doc("r1", "title" to "Bioscoop", "cost" to 25, "order" to 2), doc("r2", "title" to "Taartje", "cost" to 5, "order" to 1), doc("r3", "title" to "Weekend weg", "cost" to 200, "order" to 3)),
        )
        val bank = OrbitPlus.bank(d)
        assertEquals(18, bank)
        val inc = OrbitPlus.incentive(bank, OrbitPlus.rewards(d))
        assertEquals(listOf("Taartje"), inc.affordable.map { it.title })
        assertEquals("Bioscoop", inc.next?.title)
        assertEquals(7, inc.short)
    }

    @Test
    fun `week is null without goals this week`() {
        assertNull(OrbitPlus.week(docs("goals" to listOf(goal("vorige", "check", 1, 0, 50, 1, "2026-W49"))), today))
        val w = OrbitPlus.week(docs("goals" to listOf(goal("a", "check", 1, 0, 10, 1))), today)
        assertEquals(50, w?.number)
    }

    @Test
    fun `countdown picks timed tasks of today and appointments within the window`() {
        val d = docs(
            "tasks" to listOf(
                doc("t1", "title" to "Bellen", "due" to "2026-12-08", "dueTime" to "10:20", "checklist" to listOf<Any>(), "doneAt" to null),
                doc("t2", "title" to "Te laat", "due" to "2026-12-07", "dueTime" to "10:10", "checklist" to listOf<Any>(), "doneAt" to null),
                doc("t3", "title" to "Klaar", "due" to "2026-12-08", "dueTime" to "10:05", "checklist" to listOf<Any>(), "doneAt" to "2026-12-08T08:00:00.000Z"),
            ),
            "moments" to listOf(
                doc("o1", "kind" to "once", "title" to "Tandarts", "date" to "2026-12-08", "start" to "10:04", "end" to "10:30", "allDay" to false, "prep" to listOf<Any>()),
                doc("r1", "kind" to "routine", "title" to "Stand-up", "weekdays" to listOf(1), "start" to "10:02", "end" to "10:15", "allDay" to false, "prep" to listOf<Any>()),
                doc("o2", "kind" to "once", "title" to "Ver weg", "date" to "2026-12-08", "start" to "13:00", "end" to "14:00", "allDay" to false, "prep" to listOf<Any>()),
            ),
        )
        val now = LocalDateTime.parse("2026-12-08T10:00:00")
        val list = OrbitPlus.countdowns(d, now)
        assertEquals(listOf("Tandarts", "Bellen"), list.map { it.title })
        assertEquals(4, list[0].minutes)
        assertEquals(OrbitPlus.Stage.NU, list[0].stage)
        assertEquals("begint over 4 min", list[0].label)
        assertTrue(list[0].appointment)
        assertEquals(OrbitPlus.Stage.STRAKS, list[1].stage)
        assertEquals("10:20", list[1].time)
        // Within the last minute it "begint nu"; the settings can switch it off.
        assertEquals("begint nu", OrbitPlus.countdowns(d, LocalDateTime.parse("2026-12-08T10:03:30"))[0].label)
        val off = docs("settings" to listOf(doc("settings", "countdown" to mapOf("show" to false))), "tasks" to d.coll("tasks").values.toList())
        assertTrue(OrbitPlus.countdowns(off, now).isEmpty())
    }

    @Test
    fun `minutes labels match Orbit`() {
        assertEquals("25 min", OrbitPlus.minutesLabel(25))
        assertEquals("1 u 20 min", OrbitPlus.minutesLabel(80))
        assertEquals("2 uur", OrbitPlus.minutesLabel(120))
        assertEquals(OrbitPlus.Stage.BIJNA, OrbitPlus.stage(15))
        assertEquals(OrbitPlus.Stage.STRAKS, OrbitPlus.stage(16))
    }

    @Test
    fun `a note from Tep has Orbit's shape`() {
        val n = OrbitPlus.note("  Garage bellen  ", Instant.parse("2026-12-08T09:30:00Z"))!!
        assertTrue(n.s("id")!!.startsWith("tep-"))
        assertEquals("Garage bellen", n.s("text"))
        assertEquals("tep", n.s("source"))
        assertEquals(JsonNull, n["taskId"])
        assertEquals("2026-12-08T09:30:00.000Z", n.s("createdAt"))
        assertEquals(n.s("createdAt"), n.s("updatedAt"))
        assertNull(OrbitPlus.note("   ", Instant.now()))
    }

    @Test
    fun `tidy answers are checked field by field`() {
        fun o(vararg f: Pair<String, Any?>) = j(mapOf(*f)) as JsonObject
        val ok = OrbitPlus.parseTidy(o("text" to "Tandarts bellen.", "kind" to "task", "title" to "Tandarts bellen", "date" to "2026-12-09", "time" to "14:30", "endTime" to null))!!
        assertEquals(OrbitPlus.Kind.TASK, ok.kind)
        assertEquals(LocalDate.parse("2026-12-09"), ok.date)
        // An appointment without a time falls back to a task, a task without a title to a note.
        assertEquals(OrbitPlus.Kind.TASK, OrbitPlus.parseTidy(o("text" to "x", "kind" to "appointment", "title" to "Overleg", "date" to "2026-12-09", "time" to "25:00"))!!.kind)
        assertEquals(OrbitPlus.Kind.NOTE, OrbitPlus.parseTidy(o("text" to "x", "kind" to "task", "title" to " "))!!.kind)
        assertNull(OrbitPlus.parseTidy(o("text" to "  ")))
        assertEquals("morgen 14:30", OrbitPlus.whenLabel(ok.date, ok.time, today))
        assertEquals("vrijdag 11 dec", OrbitPlus.whenLabel(LocalDate.parse("2026-12-11"), null, today))
    }

    @Test
    fun `tasks and appointments from Tep have Orbit's shape`() {
        val now = Instant.parse("2026-12-08T09:30:00Z")
        val d = docs("tasks" to listOf(doc("t1", "order" to 7)))
        val t = OrbitPlus.task(d, "Tandarts bellen", "Tandarts bellen morgen", LocalDate.parse("2026-12-09"), "14:30", now)!!
        assertEquals(8L, t.l("order"))
        assertEquals("2026-12-09", t.s("due"))
        assertEquals("14:30", t.s("dueTime"))
        assertEquals(JsonNull, t["doneAt"])
        assertNotNull(t.a("checklist"))
        val noDate = OrbitPlus.task(d, "Iets", "", null, "14:30", now)!!
        assertEquals(JsonNull, noDate["dueTime"])
        val a = OrbitPlus.appointment("Overleg", "", LocalDate.parse("2026-12-09"), "23:30", null, now)!!
        assertEquals("once", a.s("kind"))
        assertEquals("23:59", a.s("end"))
        assertEquals("cat-afspraak", a.s("categoryId"))
        assertEquals(JsonPrimitive(true), a["remindAtStart"])
    }
}
