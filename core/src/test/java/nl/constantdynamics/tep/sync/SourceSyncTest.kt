package nl.constantdynamics.tep.sync

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceSyncTest {
    private val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    private val space = "0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123"

    private fun d(id: String, ts: String, name: String) = JsonObject(
        mapOf("id" to JsonPrimitive(id), "updatedAt" to JsonPrimitive(ts), "deletedAt" to JsonNull, "name" to JsonPrimitive(name)),
    )

    @Test
    fun `two devices converge, last writer wins, outbox survives a pull`() = runTest {
        val server = FakeServer()
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        server.create(space, keys.auth)
        val sync = SourceSync(SourceId.HABITBATTLE, server)
        val link = Link("habitbattle", space, master, pairedAt = "2026-12-08T00:00:00.000Z")

        // Phone writes two docs (sealed exactly as the JS client would).
        server.call("appsync_push", kotlinx.serialization.json.buildJsonObject {
            put("p_space", JsonPrimitive(space)); put("p_auth", JsonPrimitive(keys.auth))
            put("p_docs", kotlinx.serialization.json.JsonArray(listOf(
                DocCodec.seal(keys, "habits", d("h1", "2026-12-08T09:00:00.000Z", "Water")),
                DocCodec.seal(keys, "habits", d("h2", "2026-12-08T09:00:00.000Z", "Telefoon")),
            ).map { w -> kotlinx.serialization.json.buildJsonObject { put("k", JsonPrimitive(w.k)); put("updated_at", JsonPrimitive(w.updatedAt)); put("blob", JsonPrimitive(w.blob)) } }))
        })

        val r1 = sync.cycle(link, SourceDocs(), now = 1)
        assertEquals(setOf("h1", "h2"), r1.docs.coll("habits").keys)
        assertTrue(r1.changed)
        assertTrue(r1.link.cursor > 0)

        // Tep edits h1 (newer); a stale remote copy must not overwrite it.
        val mine = d("h1", "2026-12-08T10:00:00.000Z", "Water (Tep)")
        val local = SourceDocs(r1.docs.docs + ("habits" to (r1.docs.coll("habits") + ("h1" to mine))), mapOf("habits/h1" to mine))
        val r2 = sync.cycle(r1.link, local, now = 2)
        assertTrue(r2.docs.outbox.isEmpty())
        assertEquals("Water (Tep)", r2.docs.coll("habits")["h1"]!!.str("name"))

        // A fresh device sees Tep's version.
        val r3 = SourceSync(SourceId.HABITBATTLE, server).cycle(link, SourceDocs(), now = 3)
        assertEquals("Water (Tep)", r3.docs.coll("habits")["h1"]!!.str("name"))
        assertEquals("Telefoon", r3.docs.coll("habits")["h2"]!!.str("name"))
    }

    @Test
    fun `a wrong key never surfaces foreign documents`() = runTest {
        val server = FakeServer()
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        server.create(space, keys.auth)
        // A row sealed with Orbit's salt (other protocol) is skipped, not thrown.
        val orbitKeys = SpaceKeys.derive(Protocol.ORBIT, master)
        val w = DocCodec.seal(orbitKeys, "tasks", d("t1", "2026-12-08T09:00:00.000Z", "x"))
        server.spaces[space]!!.second[w.k] = FakeServer.Row(w.k, w.updatedAt, w.blob, ++server.rev)
        val r = SourceSync(SourceId.HABITRACER, server).cycle(Link("habitracer", space, master, pairedAt = ""), SourceDocs(), now = 1)
        assertTrue(r.docs.docs.values.all { it.isEmpty() })
    }

    @Test
    fun `transform keeps images out of memory`() = runTest {
        val server = FakeServer()
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        server.create(space, keys.auth)
        val img = JsonObject(d("m1", "2026-12-08T09:00:00.000Z", "x") + ("data" to JsonPrimitive("AAAA")))
        val w = DocCodec.seal(keys, "images", img)
        server.spaces[space]!!.second[w.k] = FakeServer.Row(w.k, w.updatedAt, w.blob, ++server.rev)
        var seen = 0
        val sync = SourceSync(SourceId.DHD, server, DocTransform { _, coll, doc -> seen++; if (coll == "images") JsonObject(doc - "data") else doc })
        val r = sync.cycle(Link("dailyhappydrawing", space, master, pairedAt = ""), SourceDocs(), now = 1)
        assertEquals(1, seen)
        assertTrue(r.docs.coll("images")["m1"]!!["data"] == null)
    }

    @Test
    fun `held outbox entries stay until they may go`() = runTest {
        val server = FakeServer()
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        server.create(space, keys.auth)
        val sync = SourceSync(SourceId.TEP, server)
        val link = Link("tep", space, master, pairedAt = "2026-12-08T00:00:00.000Z")
        val photo = d("p1", "2026-12-08T09:00:00.000Z", "foto")
        val text = d("w1", "2026-12-08T09:00:00.000Z", "tekst")
        val out = SourceDocs(mapOf("photos" to mapOf("p1" to photo), "wisdom" to mapOf("w1" to text)), mapOf("photos/p1" to photo, "wisdom/w1" to text))
        val metered = sync.cycle(link, out, now = 1, hold = { it.startsWith("photos/") })
        assertEquals(setOf("photos/p1"), metered.docs.outbox.keys)
        val wifi = sync.cycle(metered.link, metered.docs, now = 2)
        assertTrue(wifi.docs.outbox.isEmpty())
        assertEquals(setOf("p1"), wifi.docs.coll("photos").keys)
    }
}
