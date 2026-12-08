package nl.constantdynamics.tep.zak.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.ImageCodec
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SourceSync
import nl.constantdynamics.tep.sync.SpaceKeys
import nl.constantdynamics.tep.sync.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Base64
import kotlin.io.path.createTempDirectory

class ZakStoreTest {
    private val server = FakeServer()
    private var unmetered = true

    private fun TestScope.store(dir: File = createTempDirectory("zak").toFile()) = ZakStore(
        dir, server, this, unmeteredNow = { unmetered },
        io = StandardTestDispatcher(testScheduler), pushDelayMs = 1_500, settingsDelayMs = 1_000,
    ).also { it.load() }

    /** What the tablet sees: a second device with the same link, pulling everything. */
    private suspend fun tablet(link: Link): SourceDocs = SourceSync(SourceId.TEP, server).cycle(link, SourceDocs(), forceFull = true).docs

    @Test
    fun `making a space pushes a small doc so the server keeps it`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        assertEquals("tep", server.spaces[link.space]!!.app)
        assertEquals(SpaceKeys.derive(Protocol.APPSYNC, link.master).auth, server.spaces[link.space]!!.auth)
        val t = tablet(link)
        assertEquals("tep", t.coll(ZakStore.META)["app"]!!.s("app"))
        assertTrue(s.state.value.docs.outbox.isEmpty())
        assertEquals(PairLink.Own.Ok(nl.constantdynamics.tep.sync.Scanned.AppLink(SourceId.TEP, link.space, link.master)), PairLink.parseOwn(PairLink.build(link.space, link.master)))
    }

    @Test
    fun `a photo waits for wifi as a file, then goes with its picture`() = runTest {
        val dir = createTempDirectory("zak").toFile()
        val s = store(dir)
        val link = s.createSpace()
        advanceUntilIdle()
        unmetered = false
        val bytes = ByteArray(300) { it.toByte() }
        assertTrue(s.addPhoto(ImageCodec.Encoded("image/webp", 40, 30, bytes)))
        s.addWisdom(listOf("Rust is ook werk."))
        advanceUntilIdle()
        val id = TepSpace.photos(s.state.value.docs).single().id
        assertEquals(setOf(id), s.state.value.queuedPhotos)
        // The doc in memory and on disk has no picture; the file has.
        assertNull(s.state.value.docs.outbox["photos/$id"]!!["data"])
        assertTrue(s.photoFile(id)!!.readBytes().contentEquals(bytes))
        assertFalse(File(dir, "docs.json").readText().contains(Base64.getEncoder().encodeToString(bytes)))
        // The text went; the photo did not.
        var t = tablet(link)
        assertEquals(1, TepSpace.wisdom(t).size)
        assertTrue(TepSpace.photos(t).isEmpty())

        // Wifi: it goes on the next round, picture included.
        unmetered = true
        s.setUnmetered(true)
        advanceUntilIdle()
        assertTrue(s.state.value.queuedPhotos.isEmpty())
        t = tablet(link)
        val doc = t.coll(TepSpace.PHOTOS)[id]!!
        assertEquals(Base64.getEncoder().encodeToString(bytes), doc.s("data"))
        assertEquals(40L, (doc["w"] as kotlinx.serialization.json.JsonPrimitive).content.toLong())
        // The round trip back to the phone does not bring the data into memory.
        s.sync(forceFull = true)
        assertNull(s.state.value.docs.coll(TepSpace.PHOTOS)[id]!!["data"])

        // Deleting goes right away, also off wifi, and removes the file.
        unmetered = false
        s.deletePhoto(id)
        advanceUntilIdle()
        assertNull(s.photoFile(id))
        assertFalse(tablet(link).coll(TepSpace.PHOTOS)[id]!!.isLive())
    }

    @Test
    fun `at most 60 photos`() = runTest {
        val s = store()
        s.createSpace()
        unmetered = false
        repeat(TepSpace.MAX_PHOTOS) { assertTrue(s.addPhoto(ImageCodec.Encoded("image/webp", 1, 1, byteArrayOf(1)))) }
        assertFalse(s.addPhoto(ImageCodec.Encoded("image/webp", 1, 1, byteArrayOf(1))))
        assertEquals(TepSpace.MAX_PHOTOS, s.photoCount())
    }

    @Test
    fun `settings are written once, a second after the last change`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        assertNull(s.state.value.sharedSettings())
        s.editSettings { it.copy(intervalSec = 60) }
        advanceTimeBy(600)
        s.editSettings { it.withWeight("wisdom", 5) }
        advanceTimeBy(600)
        runCurrent()
        // Still a draft: nothing written yet, but the screen shows both changes.
        assertNull(s.state.value.docs.coll(TepSpace.SETTINGS)[TepSpace.TABLET])
        assertEquals(60, s.state.value.tabletSettings().intervalSec)
        assertEquals(5, s.state.value.tabletSettings().weight("wisdom"))
        advanceUntilIdle()
        assertNull(s.state.value.settingsDraft)
        val got = TepSpace.settings(tablet(link), TepSettings(pinHash = "tablet"))!!
        assertEquals(60, got.intervalSec)
        assertEquals(5, got.weight("wisdom"))
        assertEquals("tablet", got.pinHash)
        val pushes = server.calls.count { it == "appsync_push" }
        // Setting the same values again writes nothing.
        s.editSettings { it.copy(intervalSec = 60) }
        advanceUntilIdle()
        assertEquals(pushes, server.calls.count { it == "appsync_push" })
    }

    @Test
    fun `commands, texts and the Claude routine reach the tablet`() = runTest {
        val s = store()
        val link = s.createSpace()
        val shot = s.command(TepSpace.Kind.SHOT)!!
        s.command(TepSpace.Kind.SHOW, screen = Screen.WISDOM)
        s.addWisdom(listOf("Eén.", "Twee."))
        s.saveRoutine(Routine("trig_abcdef123", "geheim"))
        advanceUntilIdle()
        val t = tablet(link)
        val cmds = TepSpace.pendingCommands(t, System.currentTimeMillis())
        assertEquals(setOf(TepSpace.Kind.SHOT, TepSpace.Kind.SHOW), cmds.map { it.kind }.toSet())
        assertEquals(shot, cmds.first { it.kind == TepSpace.Kind.SHOT }.id)
        // Newest first keeps the order of the pasted list.
        assertEquals(listOf("Eén.", "Twee."), TepSpace.wisdom(t).map { it.text })
        assertEquals(Routine("trig_abcdef123", "geheim"), TepSpace.routine(t))
        val w = TepSpace.wisdom(s.state.value.docs).last()
        s.editWisdom(w.id, "Twee!")
        s.deleteWisdom(TepSpace.wisdom(s.state.value.docs).first().id)
        advanceUntilIdle()
        assertEquals(listOf("Twee!"), TepSpace.wisdom(tablet(link)).map { it.text })
    }

    @Test
    fun `a screenshot from the tablet lands as a file`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        val keys = SpaceKeys.derive(Protocol.APPSYNC, link.master)
        val img = ImageCodec.Encoded("image/webp", 20, 12, byteArrayOf(7, 7, 7))
        val doc = TepSpace.shotDoc("c1", img, Screen.BATTLE)
        server.call("appsync_push", kotlinx.serialization.json.buildJsonObject {
            put("p_space", kotlinx.serialization.json.JsonPrimitive(link.space))
            put("p_auth", kotlinx.serialization.json.JsonPrimitive(keys.auth))
            put("p_docs", kotlinx.serialization.json.JsonArray(listOf(nl.constantdynamics.tep.sync.DocCodec.seal(keys, TepSpace.SHOTS, doc)).map { w ->
                kotlinx.serialization.json.buildJsonObject {
                    put("k", kotlinx.serialization.json.JsonPrimitive(w.k)); put("updated_at", kotlinx.serialization.json.JsonPrimitive(w.updatedAt))
                    put("blob", kotlinx.serialization.json.JsonPrimitive(w.blob))
                }
            }))
        })
        s.onLive(server.rev)
        advanceUntilIdle()
        assertTrue(s.shotFile("c1")!!.readBytes().contentEquals(byteArrayOf(7, 7, 7)))
        val phase = ShotWait.phase(s.state.value.docs, "c1", 0, 1_000) { s.shotFile(it) != null }
        assertEquals(Screen.BATTLE, (phase as ShotWait.Phase.Ready).shot.screen)
        assertNull(s.state.value.docs.coll(TepSpace.SHOTS)["c1"]!!["data"])
    }

    @Test
    fun `a second phone joins with the link, a wrong link is refused`() = runTest {
        val first = store()
        val link = first.createSpace()
        first.addWisdom(listOf("Samen."))
        advanceUntilIdle()
        val second = store()
        second.join(PairLink.build(link.space, link.master))
        assertEquals(listOf("Samen."), TepSpace.wisdom(second.state.value.docs).map { it.text })
        val other = store()
        try {
            other.join("tep://koppel?v=1&app=tep&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f19999&m=${link.master}")
            fail("joined a space that does not exist")
        } catch (e: PairException) {
            assertTrue(e.message!!.contains("bestaat niet meer"))
        }
        assertNull(other.state.value.link)
    }

    @Test
    fun `the link and documents survive a restart`() = runTest {
        val dir = createTempDirectory("zak").toFile()
        val s = store(dir)
        val link = s.createSpace()
        s.addWisdom(listOf("Blijft."))
        advanceUntilIdle()
        val again = store(dir)
        assertEquals(link, again.state.value.link?.copy(cursor = link.cursor, lastFull = link.lastFull))
        assertEquals(listOf("Blijft."), TepSpace.wisdom(again.state.value.docs).map { it.text })
    }

    @Test
    fun `unpairing here keeps the cloud copy, wiping deletes it`() = runTest {
        val dir = createTempDirectory("zak").toFile()
        val s = store(dir)
        val link = s.createSpace()
        unmetered = false
        s.addPhoto(ImageCodec.Encoded("image/webp", 1, 1, byteArrayOf(1)))
        advanceUntilIdle()
        s.unpair(wipeCloud = false)
        assertNull(s.state.value.link)
        assertTrue(server.spaces.containsKey(link.space))
        assertTrue(File(dir, "photos").listFiles()!!.isEmpty())
        assertFalse(File(dir, "link.json").exists())

        val s2 = store()
        val link2 = s2.createSpace()
        advanceUntilIdle()
        s2.unpair(wipeCloud = true)
        assertFalse(server.spaces.containsKey(link2.space))
        assertNull(s2.state.value.link)
    }

    @Test
    fun `without a connection, unpairing with wipe changes nothing`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        server.offline = true
        try {
            s.unpair(wipeCloud = true)
            fail("should have failed")
        } catch (e: nl.constantdynamics.tep.sync.SyncException) {
            // expected
        }
        assertEquals(link.space, s.state.value.link?.space)
        assertFalse(s.sync())
        assertEquals("Geen verbinding", s.state.value.error)
        assertFalse(s.state.value.linkBroken)
    }

    @Test
    fun `a deleted space shows as a broken link`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        server.spaces.remove(link.space)
        assertFalse(s.sync())
        assertTrue(s.state.value.linkBroken)
    }

    /** Puts [doc] in the space as another device (the tablet) would. */
    private suspend fun pushAsTablet(link: Link, coll: String, doc: kotlinx.serialization.json.JsonObject) {
        val keys = SpaceKeys.derive(Protocol.APPSYNC, link.master)
        server.call("appsync_push", kotlinx.serialization.json.buildJsonObject {
            put("p_space", kotlinx.serialization.json.JsonPrimitive(link.space))
            put("p_auth", kotlinx.serialization.json.JsonPrimitive(keys.auth))
            put("p_docs", kotlinx.serialization.json.JsonArray(listOf(nl.constantdynamics.tep.sync.DocCodec.seal(keys, coll, doc)).map { w ->
                kotlinx.serialization.json.buildJsonObject {
                    put("k", kotlinx.serialization.json.JsonPrimitive(w.k)); put("updated_at", kotlinx.serialization.json.JsonPrimitive(w.updatedAt))
                    put("blob", kotlinx.serialization.json.JsonPrimitive(w.blob))
                }
            }))
        })
    }

    @Test
    fun `the tablet's question is answered here and the yes reaches the tablet`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        val asked = TepSpace.restoreDoc(listOf(SourceId.ORBIT, SourceId.HABITRACER), fromPhone = false)
        pushAsTablet(link, TepSpace.RESTORE, asked)
        s.onLive(server.rev)
        advanceUntilIdle()
        val now = System.currentTimeMillis()
        val r = TepSpace.askedRestore(s.state.value.docs, now)!!
        assertEquals(listOf(SourceId.ORBIT, SourceId.HABITRACER), r.apps)

        s.answerRestore(r.id, yes = true)
        assertNull(TepSpace.askedRestore(s.state.value.docs, now))
        advanceUntilIdle()
        val t = TepSpace.restores(tablet(link)).single()
        assertTrue(t.approved(System.currentTimeMillis()))
        assertEquals(listOf(SourceId.ORBIT, SourceId.HABITRACER), t.apps)
    }

    @Test
    fun `a no reaches the tablet, and a request from the phone is confirmed already`() = runTest {
        val s = store()
        val link = s.createSpace()
        advanceUntilIdle()
        val asked = TepSpace.restoreDoc(listOf(SourceId.DHD), fromPhone = false)
        pushAsTablet(link, TepSpace.RESTORE, asked)
        s.onLive(server.rev)
        advanceUntilIdle()
        s.answerRestore(asked.s("id")!!, yes = false)
        s.requestRestore(listOf(SourceId.HABITBATTLE, SourceId.TEP))
        advanceUntilIdle()
        val now = System.currentTimeMillis()
        val all = TepSpace.restores(tablet(link))
        assertEquals(TepSpace.RestoreState.NO, all.first { it.id == asked.s("id") }.state)
        val mine = all.first { it.fromPhone }
        assertEquals(listOf(SourceId.HABITBATTLE), mine.apps)
        assertTrue(mine.approved(now))
    }
}
