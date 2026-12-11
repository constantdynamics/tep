package nl.constantdynamics.lessen.logic

import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.SourceDocs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

class LogicTest {
    private val catalog = Catalog.parse(File("src/main/assets/lessen/tips.json").readText())
    private val day = LocalDate.of(2026, 12, 11)
    private var t = Instant.parse("2026-12-11T08:00:00Z")

    private fun apply(docs: SourceDocs, writes: List<Pair<String, JsonObject>>): SourceDocs {
        val colls = docs.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
        for ((c, d) in writes) colls.getOrPut(c) { mutableMapOf() }[d.s("id")!!] = d
        t = t.plusSeconds(1)
        return SourceDocs(colls)
    }

    private fun withProfile(cats: List<Int> = emptyList()) = apply(SourceDocs(), listOf(Records.profileDoc(SourceDocs(), Profile(cats), t)))

    // ---- the catalogue ----------------------------------------------------------------------------

    @Test
    fun `the catalogue has complete tips, at least 20 in every category`() {
        assertTrue(catalog.tips.size >= 270)
        assertEquals((1..11).toList(), catalog.categories.map { it.id })
        assertEquals(catalog.tips.size, catalog.tips.map { it.id }.toSet().size)
        for (c in catalog.categories) assertTrue(c.name, catalog.tips.count { it.categoryId == c.id } >= 20)
        assertTrue(catalog.tips.all { catalog.category(it.categoryId) != null })
        for (tip in catalog.tips) {
            assertTrue(tip.title, tip.why.isNotBlank() && tip.watch.isNotBlank() && tip.how.size in 3..5)
            assertTrue(tip.title, tip.tags.size in 2..4 && tip.tags.all { it in catalog.data.tags })
        }
    }

    @Test
    fun `no tip or category carries an emoji`() {
        val emoji = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}]")
        val all = catalog.tips.flatMap { listOf(it.title, it.shortText, it.why, it.watch) + it.how } + catalog.categories.map { it.name }
        assertTrue(all.filter { emoji.containsMatchIn(it) }.joinToString(), all.none { emoji.containsMatchIn(it) })
    }

    // ---- records ----------------------------------------------------------------------------------

    @Test
    fun `the profile goes round through its document`() {
        val p = Profile(listOf(1, 3), notifyOn = false, notifyTime = "07:45")
        val docs = apply(SourceDocs(), listOf(Records.profileDoc(SourceDocs(), p, t)))
        assertEquals(p, Records.book(docs).profile)
        assertEquals(7 * 60 + 45, Records.book(docs).profile!!.notifyMin)
    }

    @Test
    fun `a category that comes with an update is offered once`() {
        val cats = (1..11).map { Category(it, "C$it", "overig", "#808080") }
        val grown = Catalog(CatalogData(categories = cats))
        // A profile from 1.0 knew 1 to 10: category 11 is new to it.
        val old = Profile(listOf(1, 2, 3))
        assertEquals(listOf(11), old.notOffered(grown).map { it.id })
        // Everything (empty) already includes it.
        assertTrue(Profile().notOffered(grown).isEmpty())

        val yes = old.answer(grown, 11, take = true)
        assertEquals(listOf(1, 2, 3, 11), yes.categories)
        assertTrue(yes.notOffered(grown).isEmpty())
        val no = old.answer(grown, 11, take = false)
        assertEquals(listOf(1, 2, 3), no.categories)
        assertTrue(no.notOffered(grown).isEmpty())

        // What was offered goes round through the document, so Tep and a new phone agree.
        val docs = apply(SourceDocs(), listOf(Records.profileDoc(SourceDocs(), no, t)))
        assertEquals(no, Records.book(docs).profile)
        assertEquals((1..11).toList(), Records.book(docs).profile!!.offered)
    }

    @Test
    fun `saving, a thumbs down and undoing it`() {
        var docs = withProfile()
        docs = apply(docs, Records.save(docs, 12, true, Records.VIA_PHONE, t))
        assertTrue(Records.book(docs).mark(12).saved)
        assertEquals(listOf(12), Records.book(docs).saved().map { it.first })

        // Niet interessant also takes it off the saved list.
        docs = apply(docs, Records.feedback(docs, 12, Feedback.NOT_INTERESTING, Records.VIA_TEP, t))
        val m = Records.book(docs).mark(12)
        assertEquals(Feedback.NOT_INTERESTING, m.feedback)
        assertFalse(m.saved)
        assertEquals(Records.VIA_TEP, docs.coll(Records.TIPS)["12"]!!.s("via"))

        docs = apply(docs, Records.feedback(docs, 12, null, Records.VIA_PHONE, t))
        assertNull(Records.book(docs).mark(12).feedback)
    }

    @Test
    fun `actions are added, ticked off and deleted with a tombstone`() {
        var docs = withProfile()
        val add = Records.addAction(docs, 5, now = t, id = "act-1")
        docs = apply(docs, listOf(add))
        assertEquals(5, Records.book(docs).openAction(5)!!.tipId)
        docs = apply(docs, Records.completeAction(docs, "act-1", true, t))
        assertNull(Records.book(docs).openAction(5))
        assertEquals(1, Records.book(docs).stats().actionsDone)
        docs = apply(docs, Records.deleteAction(docs, "act-1", t))
        assertTrue(Records.book(docs).actions.isEmpty())
        assertNotNull(docs.coll(Records.ACTIONS)["act-1"]!!.s("deletedAt"))
    }

    @Test
    fun `forgetting the taste keeps the saved tips`() {
        var docs = withProfile()
        docs = apply(docs, Records.save(docs, 3, true, Records.VIA_PHONE, t))
        docs = apply(docs, Records.feedback(docs, 3, Feedback.USEFUL, Records.VIA_PHONE, t))
        docs = apply(docs, Records.feedback(docs, 44, Feedback.NOT_INTERESTING, Records.VIA_PHONE, t))
        docs = apply(docs, Records.forgetTaste(docs, Records.VIA_PHONE, t))
        val b = Records.book(docs)
        assertTrue(b.mark(3).saved)
        assertNull(b.mark(3).feedback)
        assertNull(b.mark(44).feedback)
    }

    // ---- learning ---------------------------------------------------------------------------------

    @Test
    fun `niet interessant lowers the weight of the same subject, saving raises it`() {
        var docs = withProfile()
        val tuin = catalog.tips.filter { it.categoryId == 6 }
        val geld = catalog.tips.filter { it.categoryId == 1 }
        val before = Taste.of(catalog, Records.book(docs))
        val tuinBefore = before.weight(tuin[5], Records.book(docs), Picker.categories(catalog, Records.book(docs)))
        for (tip in tuin.take(3)) docs = apply(docs, Records.feedback(docs, tip.id, Feedback.NOT_INTERESTING, Records.VIA_PHONE, t))
        for (tip in geld.take(3)) docs = apply(docs, Records.save(docs, tip.id, true, Records.VIA_PHONE, t))
        val book = Records.book(docs)
        val taste = Taste.of(catalog, book)
        val cats = Picker.categories(catalog, book)
        assertTrue(taste.weight(tuin[5], book, cats) < tuinBefore / 2)
        assertTrue(taste.weight(geld[5], book, cats) > taste.weight(tuin[5], book, cats) * 4)
        // The tips you dismissed never come back.
        assertEquals(0.0, taste.weight(tuin[0], book, cats), 0.0)
        assertTrue(taste.disliked().any { it.feature == Taste.cat(6) })
        assertTrue(taste.liked().any { it.feature == Taste.cat(1) })
        assertTrue(Taste.cat(6) in taste.lessAbout(tuin[1]))
    }

    @Test
    fun `only the chosen categories come up`() {
        val book = Records.book(withProfile(listOf(2, 7)))
        val pool = Picker.pool(catalog, book)
        assertEquals(catalog.tips.count { it.categoryId in setOf(2, 7) }, pool.size)
        assertTrue(pool.keys.all { it.categoryId in setOf(2, 7) })
    }

    // ---- picking ----------------------------------------------------------------------------------

    @Test
    fun `the tip of the day is fixed for the day and new`() {
        var docs = withProfile()
        val a = Picker.daily(catalog, Records.book(docs), day)!!
        assertEquals(a, Picker.daily(catalog, Records.book(docs), day))
        docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, a.id), t)))
        assertEquals(a, Picker.daily(catalog, Records.book(docs), day))
        // Every day another one, never one read before.
        val seen = mutableSetOf(a.id)
        var d = day
        repeat(30) {
            d = d.plusDays(1)
            val tip = Picker.daily(catalog, Records.book(docs), d)!!
            assertTrue(seen.add(tip.id))
            docs = apply(docs, listOf(Records.dayDoc(docs, Day(d, tip.id), t)))
        }
    }

    @Test
    fun `another tip today is not one of today's`() {
        var docs = withProfile(listOf(9))
        val first = Picker.daily(catalog, Records.book(docs), day)!!
        docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, first.id), t)))
        val more = mutableListOf<Int>()
        repeat(10) {
            val tip = Picker.another(catalog, Records.book(docs), day, Random(it))!!
            assertTrue(tip.id != first.id && tip.id !in more)
            more += tip.id
            docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, first.id, more.toList()), t)))
        }
        assertEquals(11, Records.book(docs).days[day]!!.read.size)
    }

    @Test
    fun `Tep shows the tip of the day first, then others, never a dismissed one`() {
        var docs = withProfile()
        val daily = Picker.daily(catalog, Records.book(docs), day)!!
        docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, daily.id), t)))
        val first = Picker.forTep(catalog, Records.book(docs), day, Picker.TepMemory())!!
        assertTrue(first.daily)
        assertEquals(daily, first.tip)
        assertEquals(day, first.memory.dailyOn)

        val dismissed = catalog.tips.filter { it.categoryId == 4 }.map { it.id }
        for (id in dismissed) docs = apply(docs, Records.feedback(docs, id, Feedback.NOT_INTERESTING, Records.VIA_TEP, t))
        var memory = first.memory
        repeat(60) {
            val p = Picker.forTep(catalog, Records.book(docs), day, memory, random = Random(it))!!
            assertFalse(p.daily)
            assertTrue(p.tip.id !in dismissed)
            assertTrue(p.tip.id !in memory.recent)
            memory = p.memory
        }
    }

    @Test
    fun `on Tep no tip comes back before every tip of your categories has been up`() {
        val docs = withProfile(listOf(1))
        val pool = catalog.tips.filter { it.categoryId == 1 }.map { it.id }.toSet()
        var memory = Picker.TepMemory()
        val shown = mutableListOf<Int>()
        repeat(pool.size * 3) {
            val p = Picker.forTep(catalog, Records.book(docs), day, memory, random = Random(it))!!
            // Within a round: never one that was up already.
            val inRound = shown.size % pool.size
            assertTrue(p.tip.id !in shown.takeLast(inRound))
            // Across rounds: the start of a round is not the end of the previous one.
            assertTrue(p.tip.id !in shown.takeLast(pool.size / 2))
            shown += p.tip.id
            memory = p.memory
        }
        for (round in shown.chunked(pool.size)) assertEquals(pool, round.toSet())
    }

    @Test
    fun `the tip of the day is not shown again when Tep showed it in this round`() {
        var docs = withProfile()
        val daily = Picker.daily(catalog, Records.book(docs), day)!!
        docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, daily.id), t)))
        val p = Picker.forTep(catalog, Records.book(docs), day, Picker.TepMemory(round = setOf(daily.id), recent = listOf(daily.id)), random = Random(3))!!
        assertFalse(p.daily)
        assertNotEquals(daily.id, p.tip.id)
        // Already shown today: it does not come back as the tip of the day.
        val q = Picker.forTep(catalog, Records.book(docs), day, Picker.TepMemory(dailyOn = day), random = Random(4))!!
        assertFalse(q.daily)
    }

    @Test
    fun `what Tep remembers survives a restart`() {
        val memory = Picker.TepMemory(round = setOf(3, 1, 2), recent = listOf(2, 1, 3), dailyOn = day)
        assertEquals(memory, Picker.TepMemory.decode(memory.encode()))
        assertEquals(Picker.TepMemory(), Picker.TepMemory.decode(Picker.TepMemory().encode()))
        assertEquals(Picker.TepMemory(), Picker.TepMemory.decode(null))
        assertEquals(Picker.TepMemory(), Picker.TepMemory.decode("onzin"))
    }

    @Test
    fun `a dismissed tip of the day is not shown on Tep`() {
        var docs = withProfile()
        val daily = Picker.daily(catalog, Records.book(docs), day)!!
        docs = apply(docs, listOf(Records.dayDoc(docs, Day(day, daily.id), t)))
        docs = apply(docs, Records.feedback(docs, daily.id, Feedback.NOT_INTERESTING, Records.VIA_PHONE, t))
        val p = Picker.forTep(catalog, Records.book(docs), day, Picker.TepMemory(), random = Random(1))!!
        assertFalse(p.daily)
        assertNotEquals(daily.id, p.tip.id)
    }

    @Test
    fun `Tep joined shows in the book`() {
        val docs = apply(withProfile(), listOf(Records.META to Records.tepMetaDoc(t)))
        assertTrue(Records.book(docs).tepJoined)
    }
}
