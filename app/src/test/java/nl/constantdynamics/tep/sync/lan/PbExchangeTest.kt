package nl.constantdynamics.tep.sync.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** Tep's answers to Power Booster, as the phone would send them. */
class PbExchangeTest {
    private val master = PbLan.newMaster()
    private val keys = PbLan.keys(master)
    private val day = TabletDay(
        date = "2026-12-08", title = "Dinsdag 8 december", dayType = "Thuisdag", wake = "2026-12-08T07:00", bed = "2026-12-08T23:00",
        lead = 5, grace = 20, checkedIn = true,
        moments = listOf(TabletMoment("coffee-1", "coffee", "coffee", "Koffie 1", time = "2026-12-08T08:30", status = "open")),
        progress = listOf(TabletCount("coffee", "Koffie", 0, 2)),
    )

    private fun request(seq: Long, acked: List<String> = emptyList(), k: PbLan.Keys = keys, room: String = k.room): String {
        val plain = WireJson.encodeToString(SyncRequest.serializer(), SyncRequest(1_765_185_000_000, acked, day))
        return WireJson.encodeToString(Envelope.serializer(), Envelope(room = room, seq = seq, blob = PbLan.seal(k, "req", seq, plain)))
    }

    private fun errorOf(r: PbExchange.Result) = WireJson.decodeFromString(Envelope.serializer(), r.body).error

    @Test
    fun `a good request stores the day and gets the taps back`() {
        val tap = TabletAction("t1", "done", "coffee-1", "2026-12-08", at = 5)
        val r = PbExchange.handle(request(3), master, 2, listOf(tap), "1.4.0")
        assertEquals(200, r.code)
        assertNotNull(r.update)
        val u = r.update!!
        assertEquals(3L, u.seq)
        assertEquals(day, u.day)
        val env = WireJson.decodeFromString(Envelope.serializer(), r.body)
        val res = WireJson.decodeFromString(SyncResponse.serializer(), PbLan.open(keys, "res", 3, env.blob!!)!!)
        assertEquals(listOf(tap), res.actions)
        assertEquals("1.4.0", res.tep)

        // Confirmed taps are not sent again.
        val again = PbExchange.handle(request(4, acked = listOf("t1")), master, 3, listOf(tap), "1.4.0")
        val res2 = WireJson.decodeFromString(SyncResponse.serializer(), PbLan.open(keys, "res", 4, WireJson.decodeFromString(Envelope.serializer(), again.body).blob!!)!!)
        assertEquals(emptyList<TabletAction>(), res2.actions)
        assertEquals(listOf("t1"), again.update!!.acked)
    }

    @Test
    fun `strangers, replays and broken requests change nothing`() {
        val other = PbLan.keys(PbLan.newMaster())
        PbExchange.handle(request(3, k = other), master, 0, emptyList(), "x").let { assertEquals(404, it.code); assertEquals("unknown-room", errorOf(it)); assertNull(it.update) }
        PbExchange.handle(request(3), null, 0, emptyList(), "x").let { assertEquals(404, it.code); assertNull(it.update) }
        // The right room with a forged blob.
        PbExchange.handle(request(3, k = other, room = keys.room), master, 0, emptyList(), "x").let { assertEquals(400, it.code); assertNull(it.update) }
        PbExchange.handle(request(3), master, 3, emptyList(), "x").let {
            assertEquals(409, it.code)
            assertEquals(3L, WireJson.decodeFromString(Envelope.serializer(), it.body).last)
            assertNull(it.update)
        }
        PbExchange.handle("geen json", master, 0, emptyList(), "x").let { assertEquals(400, it.code) }
    }

    @Test
    fun `the small server carries a request and its answer`() {
        val server = LanServer { path, body -> if (path == PbLan.PATH) 200 to body.uppercase() else 404 to "{}" }
        val port = server.start(0)
        try {
            val c = URL("http://127.0.0.1:$port${PbLan.PATH}").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write("""{"a":"b"}""".toByteArray()) }
            assertEquals(200, c.responseCode)
            assertEquals("""{"A":"B"}""", c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val g = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
            assertEquals(405, g.responseCode)
        } finally {
            server.stop()
        }
    }
}
