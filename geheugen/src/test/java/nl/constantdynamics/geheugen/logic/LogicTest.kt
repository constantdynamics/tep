package nl.constantdynamics.geheugen.logic

import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.sync.SourceDocs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

class LogicTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-10")
    private fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).toInstant(zone).toEpochMilli()

    @Test
    fun `every game makes trials whose own answer is right`() {
        val r = Random(7)
        for (g in Game.entries) for (level in 1..12) {
            val phone = g.onPhone
            val t = if (phone) Trials.phone(g, level.coerceAtLeast(Game.MIN_PHONE), r) else Trials.tep(g, level, r)
            assertTrue("$g $level", t.correct(t.answer))
            assertEquals(g, t.kind)
            if (t.answer.isNotEmpty() && g.answer != Answer.CELLS) assertFalse("$g wrong answer", t.correct(t.answer.drop(1)))
        }
    }

    @Test
    fun `sequences never repeat a token twice in a row and backward is reversed`() {
        val r = Random(1)
        repeat(50) {
            val t = Trials.phone(Game.DIGITS, 9, r)
            assertEquals(9, t.seq.size)
            assertTrue(t.seq.zipWithNext().none { (a, b) -> a == b })
            val b = Trials.phone(Game.DIGITS_BACK, 5, r)
            assertEquals(b.seq.reversed(), b.answer)
            val l = Trials.phone(Game.LETTERS, 6, r)
            assertEquals(6, l.seq.toSet().size)
            assertTrue(l.seq.all { it.single() in Trials.LETTERS })
        }
    }

    @Test
    fun `sort puts digits first in order, then the letters`() {
        val t = Trials.phone(Game.SORT, 6, Random(3))
        val digits = t.seq.filter { it[0].isDigit() }.sortedBy { it.toInt() }
        val letters = t.seq.filter { it[0].isLetter() }.sorted()
        assertTrue(digits.isNotEmpty() && letters.isNotEmpty())
        assertEquals(digits + letters, t.answer)
    }

    @Test
    fun `change detection changes exactly one item`() {
        val r = Random(11)
        repeat(30) {
            val t = Trials.phone(Game.CHANGE, 5, r)
            val diff = t.items.indices.filter { t.items[it] != t.testItems[it] }
            assertEquals(listOf(t.changed), diff)
            assertEquals(listOf(t.changed.toString()), t.answer)
            assertEquals(5, t.items.map { it.cell }.toSet().size)
        }
    }

    @Test
    fun `pattern accepts the cells in any order but not one too many`() {
        val t = Trials.tep(Game.PATTERN, 1, Random(2))
        assertEquals(4, t.cells.size)
        assertTrue(t.correct(t.answer.reversed()))
        val extra = ((0 until 16).map { it.toString() } - t.answer.toSet()).first()
        assertFalse(t.correct(t.answer + extra))
    }

    @Test
    fun `distraction allows one wrong sum`() {
        val t = Trials.phone(Game.DISTRACT, 3, Random(4))
        assertEquals(3, t.sums.size)
        assertTrue(t.correct(t.answer, 1))
        assertFalse(t.correct(t.answer, 2))
    }

    @Test
    fun `sums are right about half the time and shown values are never negative`() {
        val r = Random(5)
        val sums = List(400) { Trials.sum(r) }
        val right = sums.count { it.right }
        assertTrue(right in 140..260)
        assertTrue(sums.all { it.shown >= 0 })
    }

    @Test
    fun `staircase two up one down`() {
        val range = 2..9
        var s = Staircase.State(4)
        s = Staircase.step(s, true, range)
        assertEquals(4, s.level)
        s = Staircase.step(s, true, range)
        assertEquals(5, s.level)
        s = Staircase.step(s, false, range)
        assertEquals(4, s.level)
        s = Staircase.step(Staircase.State(2), false, range)
        assertEquals(2, s.level)
    }

    private fun docsWith(ctx: Ctx, vararg rs: Result): SourceDocs {
        var docs = SourceDocs()
        for (w in Records.add(docs, ctx, rs.toList(), zone, Instant.parse("2026-12-10T12:00:00Z"))) {
            val (coll, doc) = w
            docs = SourceDocs(docs.docs + (coll to (docs.coll(coll) + ((doc["id"] as kotlinx.serialization.json.JsonPrimitive).content to doc))))
        }
        return docs
    }

    @Test
    fun `results round trip through day docs and replay to the level`() {
        val y = today.minusDays(1)
        val docs = docsWith(
            Ctx.PHONE,
            Result("cijfers", ms(y, 9), 4, true, 4), Result("cijfers", ms(y, 9, 1), 4, true, 4),
            Result("cijfers", ms(today, 9), 5, true, 5), Result("cijfers", ms(today, 9, 1), 5, true, 5, dc = true),
        )
        assertEquals(setOf("phone-2026-12-09", "phone-2026-12-10"), docs.coll(Records.DAYS).keys)
        val entries = Records.entries(docs)
        assertEquals(4, entries.size)
        assertEquals(6, Records.level(entries, Ctx.PHONE, Game.DIGITS))
        assertEquals(5, Records.best(entries, Ctx.PHONE, Game.DIGITS))
        assertTrue(Records.dailyDone(entries, today))
        assertEquals(2, Records.streak(entries, today))
        // Adding to a day keeps what was there.
        val more = Records.add(docs, Ctx.PHONE, listOf(Result("letters", ms(today, 10), 3, false, 3)), zone)
        assertEquals(1, more.size)
        assertEquals(3, Records.entries(SourceDocs(mapOf(Records.DAYS to mapOf("phone-2026-12-10" to more[0].second)))).size)
    }

    @Test
    fun `missed questions do not count for the level`() {
        val entries = listOf(
            Entry(Ctx.TEP, today, Result("cijfers", 1, 1, true)),
            Entry(Ctx.TEP, today, Result("cijfers", 2, 1, null)),
            Entry(Ctx.TEP, today, Result("cijfers", 3, 1, true)),
        )
        assertEquals(2, Records.level(entries, Ctx.TEP, Game.DIGITS))
    }

    @Test
    fun `daily challenge takes every phone game in turn`() {
        val games = (0 until Game.PHONE.size).map { Records.dailyGame(today.plusDays(it.toLong())) }
        assertEquals(Game.PHONE.toSet(), games.toSet())
        assertTrue(Game.PHONE.none { it == Game.PATTERN })
    }

    @Test
    fun `tep levels grow the wait first, then the number of items`() {
        val got = (1..9).map { TepPlan.items(Game.DIGITS, it) to TepPlan.delayMin(it) }
        assertEquals(listOf(4 to 1, 4 to 2, 4 to 3, 5 to 2, 5 to 3, 5 to 5, 6 to 3, 6 to 5, 6 to 8), got)
        assertEquals(15, TepPlan.delayMin(30))
        assertEquals("4 cijfers · 1\u00A0min", TepPlan.describe(Game.DIGITS, 1))
    }

    @Test
    fun `slots spread over the screen time and stay inside it`() {
        val w = TepPlan.window(TepSettings())
        assertEquals(9 * 60 until 17 * 60, w)
        val slots = TepPlan.slots(today, 8, w)
        assertEquals(8, slots.size)
        assertEquals(slots, TepPlan.slots(today, 8, w))
        for (s in slots) {
            assertTrue(s.at in s.from until s.to)
            assertTrue(s.at <= w.last + 1 - 30)
        }
        assertTrue(TepPlan.slots(today, 0, w).isEmpty())
        assertEquals(8 * 60 until 22 * 60, TepPlan.window(TepSettings(scheduleOn = false)))
    }

    @Test
    fun `a challenge starts in its slot, is asked after the wait and expires unanswered`() {
        val w = 9 * 60 until 17 * 60
        val slot = TepPlan.slots(today, 8, w)[2]
        val at = today.atStartOfDay().plusMinutes(slot.at.toLong())
        val t0 = at.toInstant(zone).toEpochMilli()
        // Slots 0 and 1 had their turn already.
        val earlier = TepMemory(date = today.toString(), done = listOf(0, 1))
        val before = TepPlan.tick(earlier, at.minusMinutes(1), t0 - 60_000, 8, w, emptyList(), Random(1))
        assertNull(before.started)
        val tick = TepPlan.tick(earlier, at, t0, 8, w, emptyList(), Random(1))
        val c = tick.started!!
        assertEquals(2, c.slot)
        assertEquals(Phase.SHOW, c.phase(t0))
        assertEquals(1, c.trial.level)
        assertEquals(1, c.trial.delayMin)
        assertEquals(Phase.HOLD, c.phase(t0 + c.viewMs + 1))
        assertEquals(Phase.WAIT, c.phase(t0 + c.viewMs + TepPlan.HOLD_MS + 1))
        assertEquals(Phase.ASK, c.phase(c.askAt))
        // The same slot never starts twice.
        val again = TepPlan.tick(tick.memory.copy(active = null), at.plusMinutes(1), t0 + 60_000, 8, w, emptyList(), Random(1))
        assertNull(again.started)
        // Unanswered: it expires as a missed result.
        val late = LocalDateTime.ofInstant(Instant.ofEpochMilli(c.expiresAt), zone)
        val over = TepPlan.tick(tick.memory, late, c.expiresAt, 8, w, emptyList(), Random(1))
        assertNull(over.memory.active)
        assertEquals(null, over.expired!!.ok)
    }

    @Test
    fun `an answer closes the challenge with its outcome`() {
        val w = 9 * 60 until 17 * 60
        val slot = TepPlan.slots(today, 8, w)[0]
        val at = today.atStartOfDay().plusMinutes(slot.at.toLong())
        val t0 = at.toInstant(zone).toEpochMilli()
        val tick = TepPlan.tick(TepMemory(), at, t0, 8, w, emptyList(), Random(9))
        val c = tick.started!!
        val (mem, res) = TepPlan.answer(tick.memory, c.trial.answer, c.askAt + 1000, emptyList(), today)!!
        assertNull(mem.active)
        assertEquals(true, res.ok)
        assertEquals(true, mem.last!!.ok)
        val (_, skipped) = TepPlan.answer(tick.memory, null, c.askAt + 1000, emptyList(), today)!!
        assertNull(skipped.ok)
    }

    @Test
    fun `tep picks the game asked longest ago`() {
        val entries = Game.TEP.filter { it != Game.BIND }.mapIndexed { i, g -> Entry(Ctx.TEP, today, Result(g.id, 100L + i, 1, true)) }
        assertEquals(Game.BIND, TepPlan.pickGame(entries, Random(0)))
        val all = Game.TEP.mapIndexed { i, g -> Entry(Ctx.TEP, today, Result(g.id, 100L + i, 1, true)) }
        assertEquals(Game.TEP.first(), TepPlan.pickGame(all, Random(0)))
    }

    @Test
    fun `progress scores against where you started`() {
        val entries = (0 until 20).map { i ->
            val d = today.minusDays((19 - i).toLong() / 2)
            Entry(Ctx.PHONE, d, Result("cijfers", ms(d, 9, i), if (i < 10) 4 else 6, true))
        }
        val p = Progress.of(entries, Period.DAY, Scope.ALL, today)
        assertEquals(14, p.buckets.size)
        assertEquals(100.0, p.score.first { it != null }!!, 0.001)
        assertEquals(120.0, p.latestScore!!, 0.001)
        assertEquals(1, p.lines.size)
        assertEquals(20, p.lines[0].trials)
        assertTrue(p.trend.last()!! > p.trend.first { it != null }!!)
        assertTrue(Progress.of(entries, Period.DAY, Scope.TEP, today).lines.isEmpty())
        assertEquals(5, Progress.buckets(Period.YEAR, today).size)
        assertEquals("wk 50", Progress.buckets(Period.WEEK, today).last().label)
    }

    @Test
    fun `a lesson every few days, in order`() {
        val now = ms(today, 12)
        assertEquals("werkgeheugen", Coach.lessonDue(emptyMap(), now)!!.id)
        assertNull(Coach.lessonDue(mapOf("werkgeheugen" to now - 86_400_000L), now))
        assertEquals("groeperen", Coach.lessonDue(mapOf("werkgeheugen" to now - 4 * 86_400_000L), now)!!.id)
        assertEquals(3, Coach.tips(Game.DIGITS).size)
    }
}
