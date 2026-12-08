package nl.constantdynamics.tep.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.lan.Envelope
import nl.constantdynamics.tep.sync.lan.PbLan
import nl.constantdynamics.tep.sync.lan.SyncRequest
import nl.constantdynamics.tep.sync.lan.SyncResponse
import nl.constantdynamics.tep.sync.lan.TabletCount
import nl.constantdynamics.tep.sync.lan.TabletDay
import nl.constantdynamics.tep.sync.lan.TabletMoment
import nl.constantdynamics.tep.sync.lan.WireJson
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.PairException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** Power Booster through the store: pair, receive the day, tap, and hear that the phone has it. */
class TepStoreLanTest {
    private val master = PbLan.newMaster()
    private val keys = PbLan.keys(master)
    private val day = TabletDay(
        date = "2026-12-08", title = "Dinsdag 8 december", dayType = "Thuisdag", wake = "2026-12-08T07:00", bed = "2026-12-08T23:00",
        lead = 5, grace = 20, checkedIn = true,
        moments = listOf(TabletMoment("coffee-1", "coffee", "coffee", "Koffie 1", time = "2026-12-08T08:30", status = "open")),
        progress = listOf(TabletCount("coffee", "Koffie", 0, 2)),
    )

    private fun phone(store: TepStore, seq: Long, acked: List<String> = emptyList()): SyncResponse? {
        val plain = WireJson.encodeToString(SyncRequest.serializer(), SyncRequest(0, acked, day))
        val body = WireJson.encodeToString(Envelope.serializer(), Envelope(room = keys.room, seq = seq, blob = PbLan.seal(keys, "req", seq, plain)))
        val (code, text) = store.handleLan(PbLan.PATH, body)
        if (code != 200) return null
        val env = WireJson.decodeFromString(Envelope.serializer(), text)
        return WireJson.decodeFromString(SyncResponse.serializer(), PbLan.open(keys, "res", seq, env.blob!!)!!)
    }

    @Test
    fun `pair, show the day, tap and forget the tap once the phone has it`() = runBlocking {
        val dir = Files.createTempDirectory("tep").toFile()
        val store = TepStore(dir, Rpc(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        store.load()
        assertEquals(null, phone(store, 1)) // not paired yet
        store.pairLan(Scanned.LanLink(master))
        assertTrue(store.state.value.paired(SourceId.POWERBOOSTER))

        assertEquals(emptyList<Any>(), phone(store, 1)!!.actions)
        val docs = store.state.value.docs.getValue(SourceId.POWERBOOSTER)
        assertEquals("Koffie 1", PowerBooster.view(docs)!!.moments.single().title)
        assertEquals(1L, store.state.value.links.getValue(SourceId.POWERBOOSTER).cursor)
        assertEquals(null, phone(store, 1)) // the same number again: refused

        store.pbAction("done", "coffee-1")
        assertTrue(PowerBooster.view(store.state.value.docs.getValue(SourceId.POWERBOOSTER))!!.moments.single().done)
        val tap = phone(store, 2)!!.actions.single()
        assertEquals("done", tap.type)
        assertEquals("2026-12-08", tap.date)
        // Still there until the phone confirms it.
        assertEquals(1, phone(store, 3)!!.actions.size)
        assertEquals(0, phone(store, 4, acked = listOf(tap.id))!!.actions.size)
        assertTrue(store.state.value.docs.getValue(SourceId.POWERBOOSTER).outbox.isEmpty())

        // After a restart everything is still there.
        val again = TepStore(dir, Rpc(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        again.load()
        assertEquals(4L, again.state.value.links.getValue(SourceId.POWERBOOSTER).cursor)
        assertEquals("Koffie 1", PowerBooster.view(again.state.value.docs.getValue(SourceId.POWERBOOSTER))!!.moments.single().title)
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `a link kept in Tep op zak pairs Power Booster again, but only with its own room`() = runBlocking {
        val dir = Files.createTempDirectory("tep").toFile()
        val store = TepStore(dir, Rpc(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        store.load()
        val room = PbLan.keys(master).room
        try {
            store.restoreLink(TepSpace.SavedLink(SourceId.POWERBOOSTER, "AAAAAAAAAAAA", master))
            fail("a room that does not belong to the key")
        } catch (_: PairException) {
        }
        assertFalse(store.state.value.paired(SourceId.POWERBOOSTER))
        store.restoreLink(TepSpace.SavedLink(SourceId.POWERBOOSTER, room, master))
        assertTrue(store.state.value.paired(SourceId.POWERBOOSTER))
        assertEquals(emptyList<Any>(), phone(store, 1)!!.actions)
        dir.deleteRecursively()
        Unit
    }
}
