package nl.constantdynamics.tep.zak.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.ImageCodec
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.Rand
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PairLinkTest {
    private val space = "0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123"

    @Test
    fun `the pairing link reads back as Tep op zak's own space`() {
        repeat(20) {
            val master = B64u.encode(Rand.bytes(32))
            val link = PairLink.build(space, master)
            assertTrue(link.startsWith("tep://koppel?v=1&app=tep&"))
            assertEquals(Scanned.AppLink(SourceId.TEP, space, master), Scanned.parse(link))
            assertEquals(PairLink.Own.Ok(Scanned.AppLink(SourceId.TEP, space, master)), PairLink.parseOwn("  $link\n"))
        }
    }

    @Test
    fun `another app's code is not a Tep op zak link`() {
        val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
        val racer = "tep://koppel?v=1&app=habitracer&s=$space&m=$master"
        assertTrue((PairLink.parseOwn(racer) as PairLink.Own.Bad).why.contains("HabitRacer"))
        assertTrue((PairLink.parseOwn("ABCD-EFGH") as PairLink.Own.Bad).why.contains("Orbit"))
        assertTrue((PairLink.parseOwn("hallo") as PairLink.Own.Bad).why.contains("tep://koppel"))
        // A damaged link says so.
        assertEquals("Deze QR-code is beschadigd.", (PairLink.parseOwn("tep://koppel?v=1&app=tep&s=$space&m=kort") as PairLink.Own.Bad).why)
    }

    @Test
    fun `codes for the tablet are checked before they are sent`() {
        val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
        val battle = "tep://koppel?v=1&app=habitbattle&s=$space&m=$master"
        assertEquals(PairLink.ForTablet.Ok(SourceId.HABITBATTLE, battle), PairLink.parseForTablet(" $battle "))
        assertEquals(PairLink.ForTablet.Ok(SourceId.ORBIT, "ABCDEFGH"), PairLink.parseForTablet("abcd-efgh"))
        assertTrue(PairLink.parseForTablet(PairLink.build(space, master)) is PairLink.ForTablet.Bad)
        assertTrue(PairLink.parseForTablet("https://example.com") is PairLink.ForTablet.Bad)
    }
}

class SyncRulesTest {
    private val t0 = Instant.parse("2026-12-08T10:00:00Z")
    private val photo = JsonObject(TepSpace.photoDoc(ImageCodec.Encoded("image/webp", 4, 3, byteArrayOf(1, 2, 3)), "p1", t0) - "data")
    private val wisdom = TepSpace.wisdomDoc("Rust is ook werk.", id = "w1", now = t0)

    @Test
    fun `photos wait for wifi, everything else goes`() {
        val outbox = mapOf("photos/p1" to photo, "wisdom/w1" to wisdom, "photos/p2" to TepSpace.tombstone(photo.let { JsonObject(it + ("id" to kotlinx.serialization.json.JsonPrimitive("p2"))) }, t0))
        val mobile = SyncRules.hold(outbox, unmetered = false)
        assertTrue(mobile("photos/p1"))
        assertFalse(mobile("wisdom/w1"))
        // Deleting a photo is tiny: it goes right away.
        assertFalse(mobile("photos/p2"))
        val wifi = SyncRules.hold(outbox, unmetered = true)
        assertTrue(outbox.keys.none(wifi))
        assertEquals(setOf("p1"), SyncRules.queuedPhotos(outbox))
    }

    @Test
    fun `queued photos get their picture back right before they are sent`() {
        val p3 = JsonObject(photo + ("id" to kotlinx.serialization.json.JsonPrimitive("p3")))
        val docs = SourceDocs(outbox = mapOf("photos/p1" to photo, "photos/p3" to p3, "wisdom/w1" to wisdom))
        val files = mapOf("p1" to "AQID")
        val sent = SyncRules.hydrate(docs, { false }) { files[it] }
        assertEquals("AQID", sent.outbox["photos/p1"]!!.s("data"))
        // No file: the entry is dropped rather than sent without a picture.
        assertNull(sent.outbox["photos/p3"])
        assertEquals(wisdom, sent.outbox["wisdom/w1"])
        // Held photos stay as they are (no data read at all).
        val held = SyncRules.hydrate(docs, { it.startsWith("photos/") }) { error("must not read $it") }
        assertEquals(docs, held)
    }
}

class ShotWaitTest {
    private val t0 = Instant.parse("2026-12-08T10:00:00Z")
    private val img = ImageCodec.Encoded("image/webp", 20, 12, byteArrayOf(1))
    private fun docs(vararg shots: JsonObject) = SourceDocs(mapOf(TepSpace.SHOTS to shots.associateBy { it.s("id")!! }.mapValues { JsonObject(it.value - "data") }))

    @Test
    fun `waiting, then ready once the shot and its file are there`() {
        val start = 1_000_000L
        val w = ShotWait.phase(SourceDocs(), "c1", start, start + 6_000) { true } as ShotWait.Phase.Waiting
        assertEquals(0.1f, w.progress, 0.001f)
        assertFalse(w.slow)
        assertTrue((ShotWait.phase(SourceDocs(), "c1", start, start + 20_000) { true } as ShotWait.Phase.Waiting).slow)

        val shot = TepSpace.shotDoc("c1", img, Screen.ORBIT_NOW, t0)
        val other = TepSpace.shotDoc("c0", img, Screen.BATTLE, t0)
        // The doc arrived but the file not (yet): keep waiting.
        assertTrue(ShotWait.phase(docs(shot), "c1", start, start + 7_000) { false } is ShotWait.Phase.Waiting)
        assertTrue(ShotWait.phase(docs(other), "c1", start, start + 7_000) { true } is ShotWait.Phase.Waiting)
        val ready = ShotWait.phase(docs(shot, other), "c1", start, start + 7_000) { true } as ShotWait.Phase.Ready
        assertEquals(Screen.ORBIT_NOW, ready.shot.screen)
        // A shot that arrives late still counts.
        assertTrue(ShotWait.phase(docs(shot), "c1", start, start + 90_000) { true } is ShotWait.Phase.Ready)
    }

    @Test
    fun `after a minute the tablet does not answer`() {
        assertEquals(ShotWait.Phase.TimedOut, ShotWait.phase(SourceDocs(), "c1", 0, ShotWait.TIMEOUT_MS) { true })
        val buried = TepSpace.tombstone(TepSpace.shotDoc("c1", img, null, t0), t0)
        assertEquals(ShotWait.Phase.TimedOut, ShotWait.phase(docs(buried), "c1", 0, 61_000) { true })
        assertTrue(ShotWait.pollDelay(false) < ShotWait.pollDelay(true))
    }
}

class DebounceTest {
    @Test
    fun `one write after the last change`() {
        val scope = TestScope(StandardTestDispatcher())
        var runs = 0
        val d = Debounce(scope, 1_000) { runs++ }
        d.poke()
        scope.advanceTimeBy(500)
        d.poke()
        scope.advanceTimeBy(900)
        d.poke()
        scope.advanceTimeBy(999)
        scope.runCurrent()
        assertEquals(0, runs)
        assertTrue(d.pending)
        scope.advanceTimeBy(2)
        scope.runCurrent()
        assertEquals(1, runs)
        assertFalse(d.pending)
        scope.advanceTimeBy(5_000)
        scope.runCurrent()
        assertEquals(1, runs)
    }

    @Test
    fun `flush writes a pending change now, cancel drops it`() {
        val scope = TestScope(StandardTestDispatcher())
        var runs = 0
        val d = Debounce(scope, 1_000) { runs++ }
        d.flush()
        scope.runCurrent()
        assertEquals(0, runs)
        d.poke()
        scope.advanceTimeBy(100)
        d.flush()
        scope.runCurrent()
        assertEquals(1, runs)
        scope.advanceTimeBy(5_000)
        scope.runCurrent()
        assertEquals(1, runs)
        d.poke()
        d.cancel()
        scope.advanceTimeBy(5_000)
        scope.runCurrent()
        assertEquals(1, runs)
    }
}

class AgoTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val now = Instant.parse("2026-12-08T14:30:00Z").toEpochMilli() // 15:30 in Amsterdam

    @Test
    fun `short Dutch times`() {
        assertEquals("nog nooit", Ago.text(0, now, zone))
        assertEquals("zojuist", Ago.text(now - 30_000, now, zone))
        assertEquals("5 min geleden", Ago.text(now - 5 * 60_000, now, zone))
        assertEquals("om 13:05", Ago.text(Instant.parse("2026-12-08T12:05:00Z").toEpochMilli(), now, zone))
        assertEquals("gisteren om 22:00", Ago.text(Instant.parse("2026-12-07T21:00:00Z").toEpochMilli(), now, zone))
        assertEquals("3 december om 09:00", Ago.text(Instant.parse("2026-12-03T08:00:00Z").toEpochMilli(), now, zone))
    }
}
