package nl.constantdynamics.ffeerder

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.logic.Records
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SourceSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.io.path.createTempDirectory

class FfeerderStoreTest {
    private val catalog = Catalog.parse(File("../lessen/src/main/assets/lessen/tips.json").readText())
    private val server = FakeServer()
    private val day = LocalDate.of(2026, 12, 11)
    private var now = day.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun TestScope.store(dir: File = createTempDirectory("les").toFile()) = FfeerderStore(
        dir, catalog, server, this, clock = { now++ }, io = StandardTestDispatcher(testScheduler), pushDelayMs = 1_000,
    ).also { it.load() }

    /** Tep: a second device with the same link. */
    private val tep = SourceSync(SourceId.FFEERDER, server)

    private fun withOutbox(docs: SourceDocs, writes: List<Pair<String, JsonObject>>) =
        SourceDocs(docs.docs, writes.associate { (c, d) -> "$c/${d.s("id")}" to d })

    @Test
    fun `no tip before the profile, then one tip a day that stays`() = runTest {
        val dir = createTempDirectory("les").toFile()
        val s = store(dir)
        assertNull(s.ensureToday(day))
        s.setProfile(Profile(listOf(1, 2, 3)))
        val tip = s.ensureToday(day)!!
        assertTrue(tip.categoryId in setOf(1, 2, 3))
        assertEquals(tip, s.ensureToday(day))
        advanceUntilIdle()
        assertTrue(server.calls.isEmpty())
        // Kept on the phone.
        val again = store(dir)
        assertEquals(tip.id, again.state.value.book.days[day]!!.tipId)
        assertEquals(tip, again.ensureToday(day))
    }

    @Test
    fun `another tip is added to today`() = runTest {
        val s = store()
        s.setProfile(Profile(listOf(5)))
        val first = s.ensureToday(day)!!
        val more = s.another(day)!!
        assertNotEquals(first.id, more)
        assertEquals(listOf(first.id, more), s.state.value.book.days[day]!!.read)
    }

    @Test
    fun `an action is added once per tip`() = runTest {
        val s = store()
        s.addAction(7)
        s.addAction(7)
        assertEquals(1, s.state.value.book.actions.size)
        val id = s.state.value.book.actions.single().id
        s.completeAction(id, true)
        s.addAction(7)
        assertEquals(2, s.state.value.book.actions.size)
    }

    @Test
    fun `pairing sends everything and what Tep does comes back`() = runTest {
        val s = store()
        s.setProfile(Profile(listOf(1, 9)))
        val daily = s.ensureToday(day)!!
        s.save(9, true)
        advanceUntilIdle()
        val text = s.pairText()
        advanceUntilIdle()
        val link = s.state.value.link!!
        assertEquals("ffeerder", server.spaces[link.space]!!.app)
        val scanned = Scanned.parse(text) as Scanned.AppLink
        assertEquals(SourceId.FFEERDER, scanned.source)
        assertFalse(s.state.value.tepJoined)

        // Tep pulls the phone's documents: the profile, the tip of the day, the saved tip.
        val tl = Link(SourceId.FFEERDER.id, scanned.space, scanned.master, pairedAt = "x")
        var t = tep.cycle(tl, SourceDocs(), forceFull = true).docs
        val book = Records.book(t)
        assertEquals(listOf(1, 9), book.profile!!.categories)
        assertEquals(daily.id, book.days[day]!!.tipId)
        assertTrue(book.mark(9).saved)

        // On Tep: joined, one saved and one "niet interessant".
        val writes = listOf(Records.META to Records.tepMetaDoc()) +
            Records.save(t, 185, true, Records.VIA_TEP) + Records.feedback(t, 4, Feedback.NOT_INTERESTING, Records.VIA_TEP)
        t = withOutbox(t, writes)
        tep.cycle(tl, t)

        assertTrue(s.sync())
        val b = s.state.value.book
        assertTrue(s.state.value.tepJoined)
        assertTrue(b.mark(185).saved)
        assertEquals(Feedback.NOT_INTERESTING, b.mark(4).feedback)
        assertEquals(text, s.pairText())
    }

    @Test
    fun `writes while paired go up after a short wait`() = runTest {
        val s = store()
        s.setProfile(Profile())
        s.pairText()
        advanceUntilIdle()
        val before = server.calls.count { it == "appsync_push" }
        s.feedback(12, Feedback.USEFUL)
        advanceUntilIdle()
        assertTrue(server.calls.count { it == "appsync_push" } > before)
        assertTrue(s.state.value.docs.outbox.isEmpty())
        val t = tep.cycle(s.state.value.link!!, SourceDocs(), forceFull = true).docs
        assertEquals(Feedback.USEFUL, Records.book(t).mark(12).feedback)
    }

    @Test
    fun `unpairing keeps everything and deletes the space`() = runTest {
        val s = store()
        s.setProfile(Profile(listOf(2)))
        s.save(11, true)
        s.pairText()
        advanceUntilIdle()
        val space = s.state.value.link!!.space
        s.unpair()
        advanceUntilIdle()
        assertNull(s.state.value.link)
        assertFalse(server.spaces.containsKey(space))
        assertTrue(s.state.value.book.mark(11).saved)
        assertNotNull(s.state.value.book.profile)
        s.pairText()
        advanceUntilIdle()
        val link = s.state.value.link!!
        assertNotEquals(space, link.space)
        assertTrue(Records.book(tep.cycle(link, SourceDocs(), forceFull = true).docs).mark(11).saved)
    }
}
