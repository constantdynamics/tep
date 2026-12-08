package nl.constantdynamics.tep.sync

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import nl.constantdynamics.tep.sync.orbit.Cpace
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PairingTest {
    @Test
    fun `parses the appsync QR link from PROTOCOL section 7`() {
        val s = Scanned.parse("tep://koppel?v=1&app=habitracer&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8")
        assertEquals(Scanned.AppLink(SourceId.HABITRACER, "0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"), s)
    }

    @Test
    fun `parses the Power Booster link for the home network`() {
        val m = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
        assertEquals(Scanned.LanLink(m), Scanned.parse("tep://koppel?v=1&app=powerbooster&m=$m"))
        assertTrue(Scanned.parse("tep://koppel?v=1&app=powerbooster&m=kort") is Scanned.Invalid)
    }

    @Test
    fun `refuses broken or foreign links`() {
        assertTrue(Scanned.parse("tep://koppel?v=2&app=habitracer&s=x&m=y") is Scanned.Invalid)
        assertTrue(Scanned.parse("tep://koppel?v=1&app=orbit&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8") is Scanned.Invalid)
        assertTrue(Scanned.parse("tep://koppel?v=1&app=habitracer&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=short") is Scanned.Invalid)
        assertTrue(Scanned.parse("https://example.com") is Scanned.Invalid)
        assertTrue(Scanned.parse("K7PQ-M3T0") is Scanned.Invalid) // 0 is not in the alphabet
    }

    @Test
    fun `reads Orbit codes bare, with dashes and from Orbit's link`() {
        assertEquals(Scanned.OrbitCode("K7PQM3TZ"), Scanned.parse(" k7pq–m3tz "))
        assertEquals(Scanned.OrbitCode("K7PQM3TZ"), Scanned.parse("https://constantdynamics.github.io/orbit/#/koppel?c=K7PQM3TZ"))
        val c = Scanned.OrbitCode("K7PQM3TZ")
        assertEquals("K7P", c.lookup)
        assertEquals("QM3TZ", c.prs)
    }

    /** Plays Orbit's side A of the relay, with its own CPace computation. */
    private class FakeOrbitA(prs: String, private val space: String, private val master: String) : Rpc("http://fake", "anon") {
        val sid = ByteArray(16) { (it * 7).toByte() }
        private val ya = Cpace.sampleScalar()
        private val g = Cpace.generator(prs.toByteArray(), sid)
        val Ya = Cpace.scalarMult(ya, g)
        var joined = false
        var tagOk = false
        var isk: ByteArray? = null
        var polls = 0

        override suspend fun call(fn: String, args: JsonObject): kotlinx.serialization.json.JsonElement {
            fun str(k: String) = args[k]!!.jsonPrimitive.content
            return when (fn) {
                "orbit2_pair_peek" -> buildJsonObject {
                    put("state", JsonPrimitive("open")); put("nonce", JsonPrimitive(B64u.encode(sid)))
                    put("msg_a", JsonPrimitive(B64u.encode(Ya))); put("expires_in", JsonPrimitive(120))
                }
                "orbit2_pair_join" -> {
                    val yb = B64u.decode(str("p_msg_b"), 32)!!
                    val k = Cpace.scalarMultVfy(ya, yb)
                    isk = Cpace.isk(sid, k, Ya, yb)
                    tagOk = Cpace.tagB(sid, isk!!, yb).contentEquals(B64u.decode(str("p_tag_b"), 64))
                    joined = true
                    buildJsonObject { put("state", JsonPrimitive("joined")); put("expires_in", JsonPrimitive(110)) }
                }
                "orbit2_pair_fetch" -> {
                    polls++
                    if (polls < 3) buildJsonObject { put("state", JsonPrimitive("joined")) }
                    else buildJsonObject {
                        put("state", JsonPrimitive("fetched"))
                        put("box", JsonPrimitive(Cpace.sealBoxForTest(isk!!, str("p_lookup"), space, master, ByteArray(12) { 9 })))
                    }
                }
                else -> error(fn)
            }
        }
    }

    @Test
    fun `responder pairs with Orbit and receives space and master`() = runTest {
        val space = "a1b2c3d4-0000-4000-8000-123456789abc"
        val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
        val a = FakeOrbitA("QM3TZ", space, master)
        var waits = 0
        val box = OrbitResponder(a, pollMs = 10).pair(Scanned.OrbitCode("K7PQM3TZ")) { waits++ }
        assertTrue(a.joined)
        assertTrue("tag_b must verify on A's side", a.tagOk)
        assertEquals(space, box.space)
        assertEquals(master, box.master)
        assertEquals(2, waits)
    }

    @Test
    fun `a mistyped password half fails without pairing`() = runTest {
        val a = FakeOrbitA("QM3TZ", "a1b2c3d4-0000-4000-8000-123456789abc", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8")
        try {
            OrbitResponder(a, pollMs = 10).pair(Scanned.OrbitCode("K7PQM3TA"))
            fail("should not pair")
        } catch (e: PairException) {
            assertTrue(e.canRetry)
        }
        assertTrue(a.joined)
        assertTrue(!a.tagOk)
    }

    @Test
    fun `isk agrees on both sides`() {
        val sid = ByteArray(16) { 1 }
        val g = Cpace.generator("ABCDE".toByteArray(), sid)
        val ya = Cpace.sampleScalar()
        val yb = Cpace.sampleScalar()
        val Ya = Cpace.scalarMult(ya, g)
        val Yb = Cpace.scalarMult(yb, g)
        assertArrayEquals(Cpace.isk(sid, Cpace.scalarMultVfy(ya, Yb), Ya, Yb), Cpace.isk(sid, Cpace.scalarMultVfy(yb, Ya), Ya, Yb))
    }
}
