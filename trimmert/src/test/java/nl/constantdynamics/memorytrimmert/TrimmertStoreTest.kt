package nl.constantdynamics.memorytrimmert

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SourceSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.io.path.createTempDirectory

class TrimmertStoreTest {
    private val server = FakeServer()
    private val day = LocalDate.of(2026, 12, 10)
    private val noon = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private var now = noon

    private fun TestScope.store(dir: File = createTempDirectory("mem").toFile()) = TrimmertStore(
        dir, server, this, clock = { now }, io = StandardTestDispatcher(testScheduler), zone = { ZoneOffset.UTC }, pushDelayMs = 1_000,
    ).also { it.load() }

    /** Tep: a second device with the same link. */
    private val tep = SourceSync(SourceId.MEMORYTRIMMERT, server)

    private fun result(ok: Boolean?, l: Int = 4, t: Long = now) = Result("cijfers", t, l, ok, l)

    @Test
    fun `results are kept on the phone without Tep`() = runTest {
        val dir = createTempDirectory("mem").toFile()
        val s = store(dir)
        s.save(listOf(result(true), result(true, 5, now + 1)))
        advanceUntilIdle()
        assertTrue(server.calls.isEmpty())
        val again = store(dir)
        val e = Records.entries(again.state.value.docs)
        assertEquals(2, e.size)
        assertEquals(Ctx.PHONE, e.first().ctx)
        assertEquals(day, e.first().date)
    }

    @Test
    fun `pairing sends the history and Tep's answers come back`() = runTest {
        val s = store()
        s.save(listOf(result(true)))
        advanceUntilIdle()
        val text = s.pairText()
        advanceUntilIdle()
        val link = s.state.value.link!!
        assertEquals("memorytrimmert", server.spaces[link.space]!!.app)
        val scanned = Scanned.parse(text) as Scanned.AppLink
        assertEquals(SourceId.MEMORYTRIMMERT, scanned.source)
        assertEquals(link.space, scanned.space)
        assertFalse(s.state.value.tepJoined)

        // Tep pulls the phone's day, joins and answers a question of its own.
        val tl = Link(SourceId.MEMORYTRIMMERT.id, scanned.space, scanned.master, pairedAt = "x")
        var t = tep.cycle(tl, SourceDocs(), forceFull = true).docs
        assertEquals(1, Records.entries(t).size)
        val writes = listOf(Records.META to Records.tepMetaDoc()) + Records.add(t, Ctx.TEP, listOf(result(true, 1)), ZoneOffset.UTC)
        t = SourceDocs(t.docs, writes.associate { (c, d) -> "$c/${d["id"].toString().trim('"')}" to d })
        tep.cycle(tl, t)

        assertTrue(s.sync())
        assertTrue(s.state.value.tepJoined)
        val e = Records.entries(s.state.value.docs)
        assertEquals(listOf(Ctx.PHONE, Ctx.TEP), e.map { it.ctx }.sortedBy { it.ordinal })
        assertEquals(text, s.pairText())
    }

    @Test
    fun `results saved while paired go up after a short wait`() = runTest {
        val s = store()
        s.pairText()
        advanceUntilIdle()
        val before = server.calls.count { it == "appsync_push" }
        s.save(listOf(result(false)))
        advanceUntilIdle()
        assertTrue(server.calls.count { it == "appsync_push" } > before)
        assertTrue(s.state.value.docs.outbox.isEmpty())
        val link = s.state.value.link!!
        val t = tep.cycle(link, SourceDocs(), forceFull = true).docs
        assertEquals(false, Records.entries(t).single().r.ok)
    }

    @Test
    fun `unpairing keeps the results and deletes the space`() = runTest {
        val s = store()
        s.save(listOf(result(true)))
        s.pairText()
        advanceUntilIdle()
        val space = s.state.value.link!!.space
        s.unpair()
        advanceUntilIdle()
        assertNull(s.state.value.link)
        assertFalse(server.spaces.containsKey(space))
        assertEquals(1, Records.entries(s.state.value.docs).size)
        // A new pairing starts a new space with the same history.
        s.pairText()
        advanceUntilIdle()
        val link = s.state.value.link!!
        assertTrue(link.space != space)
        assertEquals(1, Records.entries(tep.cycle(link, SourceDocs(), forceFull = true).docs).size)
    }

    @Test
    fun `lessons and rounds are remembered`() = runTest {
        val dir = createTempDirectory("mem").toFile()
        val s = store(dir)
        s.readLesson("groeperen")
        s.roundDone()
        s.roundDone()
        advanceUntilIdle()
        val again = store(dir)
        assertEquals(2, again.state.value.prefs.rounds)
        assertEquals(noon, again.state.value.prefs.lessonsRead["groeperen"])
    }
}
