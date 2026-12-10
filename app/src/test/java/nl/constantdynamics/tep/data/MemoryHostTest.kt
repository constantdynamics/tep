package nl.constantdynamics.tep.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Phase
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.Protocol
import nl.constantdynamics.tep.sync.Rand
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SpaceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

/** Tep's side of Memorytrimmert: a challenge starts in its slot, is asked minutes later, and its result goes to the phone. */
class MemoryHostTest {
    private val server = FakeServer()
    private val day = LocalDate.of(2026, 12, 10)
    private var ms = 0L
    private fun at(t: LocalDateTime) = t.toInstant(ZoneOffset.UTC).toEpochMilli().also { ms = it }

    private fun store(): TepStore {
        val dir = Files.createTempDirectory("tep").toFile()
        return TepStore(dir, server, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)).also { it.load() }
    }

    private fun host(store: TepStore) = MemoryHost(
        store, Files.createTempDirectory("mem").toFile(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        clock = { ms }, zone = { ZoneOffset.UTC }, random = Random(3),
    ).also { it.load() }

    /** The phone makes the space; Tep pairs with its code. */
    private suspend fun paired(): TepStore {
        val master = B64u.encode(Rand.bytes(32))
        val space = server.createSpace(SpaceKeys.derive(Protocol.APPSYNC, master).auth, SourceId.MEMORYTRIMMERT.id)
        return store().also { it.pairApp(Scanned.AppLink(SourceId.MEMORYTRIMMERT, space, master)) }
    }

    private fun firstSlot(s: TepSettings) = TepPlan.slots(day, s.memoryPerDay, TepPlan.window(s)).first().at

    @Test
    fun `a challenge starts in its slot, is asked later and the answer is saved for the phone`() = runBlocking {
        val store = paired()
        val host = host(store)
        val start = day.atStartOfDay().plusMinutes(firstSlot(store.state.value.settings).toLong())
        host.tick(start.minusMinutes(1).also { at(it) })
        assertNull(host.memory.value.active)

        host.tick(start.also { at(it) })
        val c = host.memory.value.active!!
        assertEquals(Phase.SHOW, c.phase(ms))
        // Tep told the phone it has joined.
        assertTrue(Records.tepJoined(store.state.value.docs.getValue(SourceId.MEMORYTRIMMERT)))

        at(start.plusMinutes(c.trial.delayMin + 1L))
        assertEquals(Phase.ASK, c.phase(ms))
        host.answer(c.trial.answer)
        assertNull(host.memory.value.active)
        assertEquals(true, host.memory.value.last!!.ok)
        val e = Records.entries(store.state.value.docs.getValue(SourceId.MEMORYTRIMMERT)).single()
        assertEquals(Ctx.TEP, e.ctx)
        assertEquals(true, e.r.ok)
        assertEquals(c.trial.delayMin, e.r.d)
        assertTrue(store.state.value.docs.getValue(SourceId.MEMORYTRIMMERT).outbox.keys.any { it == "days/tep-$day" })
    }

    @Test
    fun `an unanswered question expires and counts as missed`() = runBlocking {
        val store = paired()
        val host = host(store)
        val start = day.atStartOfDay().plusMinutes(firstSlot(store.state.value.settings).toLong())
        host.tick(start.also { at(it) })
        val c = host.memory.value.active!!
        at(LocalDateTime.ofEpochSecond(c.expiresAt / 1000 + 1, 0, ZoneOffset.UTC))
        host.tick(LocalDateTime.ofEpochSecond(ms / 1000, 0, ZoneOffset.UTC))
        assertNull(host.memory.value.active)
        val e = Records.entries(store.state.value.docs.getValue(SourceId.MEMORYTRIMMERT)).single()
        assertNull(e.r.ok)
        assertTrue(!e.counts)
    }

    @Test
    fun `demo mode runs challenges without saving, none without Memorytrimmert or at zero a day`() = runBlocking {
        val store = store()
        val host = host(store)
        val start = day.atStartOfDay().plusMinutes(firstSlot(store.state.value.settings).toLong())
        host.tick(start.also { at(it) })
        assertNull(host.memory.value.active)

        store.updateSettings { it.copy(demo = true) }
        host.tick(start.also { at(it) })
        val c = host.memory.value.active
        assertNotNull(c)
        at(start.plusMinutes(c!!.trial.delayMin + 1L))
        host.answer(null)
        assertEquals(null, host.memory.value.last!!.ok)
        assertNull(store.state.value.docs[SourceId.MEMORYTRIMMERT])

        store.updateSettings { it.copy(memoryPerDay = 0) }
        host.tick(start.plusHours(3).also { at(it) })
        assertNull(host.memory.value.active)
    }
}
