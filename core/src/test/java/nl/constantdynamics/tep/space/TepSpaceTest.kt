package nl.constantdynamics.tep.space

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TepSpaceTest {
    private val t0 = Instant.parse("2026-12-08T10:00:00Z")
    private fun docs(vararg d: Pair<String, JsonObject>) =
        SourceDocs(d.groupBy({ it.first }, { it.second }).mapValues { (_, l) -> l.associateBy { it.s("id")!! } })

    @Test
    fun `settings travel without the pin and demo mode`() {
        val phone = TepSettings(intervalSec = 60, pinHash = "secret", demo = true).withWeight("wisdom", 5)
        val doc = TepSpace.settingsDoc(phone, null, t0)
        val tablet = TepSettings(pinHash = "mine", demo = false)
        val got = TepSpace.settings(docs(TepSpace.SETTINGS to doc), tablet)!!
        assertEquals(60, got.intervalSec)
        assertEquals(5, got.weight("wisdom"))
        assertEquals("mine", got.pinHash)
        assertFalse(got.demo)
    }

    @Test
    fun `unknown or missing settings fields keep the local value`() {
        val doc = TepSpace.settingsDoc(TepSettings(), null, t0)
        val trimmed = JsonObject(doc + ("settings" to JsonObject(mapOf("intervalSec" to kotlinx.serialization.json.JsonPrimitive(300), "future" to kotlinx.serialization.json.JsonPrimitive(1)))))
        val got = TepSpace.settings(docs(TepSpace.SETTINGS to trimmed), TepSettings(brightness = 0.6f))!!
        assertEquals(300, got.intervalSec)
        assertEquals(0.6f, got.brightness)
    }

    @Test
    fun `shared settings of Tep 1_9 switch the HabitRacer jump on once, newer ones keep their choice`() {
        val racer = SourceId.HABITRACER
        // Written by Tep 1.10: no momentsKnown, HabitRacer had no moments yet.
        val written = TepSpace.settingsDoc(TepSettings(momentsOn = setOf("orbit", "habitbattle", "powerbooster")), null, t0)
        val settings = written.getValue("settings").jsonObject
        val old = JsonObject(written + ("settings" to JsonObject(settings - "momentsKnown")))
        val tablet = TepSettings().withNewApps().withMoments(racer, false)
        assertTrue(TepSpace.settings(docs(TepSpace.SETTINGS to old), tablet)!!.momentsFor(racer))

        // Written by Tep 1.11 with the jump switched off: it stays off.
        val chosen = TepSpace.settingsDoc(tablet, null, t0)
        assertFalse(TepSpace.settings(docs(TepSpace.SETTINGS to chosen), TepSettings().withNewApps())!!.momentsFor(racer))
    }

    @Test
    fun `a pasted list becomes clean texts`() {
        val list = TepSpace.splitList("- Rust is ook werk.\n\n• “Klein beginnen.”\n1. Klein beginnen.\n  x\n2) Je hoeft niet alles vandaag.")
        assertEquals(listOf("Rust is ook werk.", "Klein beginnen.", "Je hoeft niet alles vandaag."), list)
    }

    @Test
    fun `every text comes by once before any repeats`() {
        val all = (1..7).map { TepSpace.Wisdom("w$it", "tekst $it", it.toLong()) }
        val seen = (0 until 7).map { TepSpace.pickWisdom(all, it)!!.id }.toSet()
        assertEquals(7, seen.size)
        assertEquals(TepSpace.pickWisdom(all, 3), TepSpace.pickWisdom(all, 10))
        assertNull(TepSpace.pickWisdom(emptyList(), 0))
    }

    @Test
    fun `wisdom edits keep id and creation time and get a later stamp`() {
        val a = TepSpace.wisdomDoc("Eerste", now = t0)
        val b = TepSpace.wisdomDoc("Tweede", prev = a, now = t0)
        assertEquals(a.s("id"), b.s("id"))
        assertTrue(b.s("updatedAt")!! > a.s("updatedAt")!!)
        assertEquals("Tweede", TepSpace.wisdom(docs(TepSpace.WISDOM to b)).single().text)
        val grave = TepSpace.tombstone(b, t0)
        assertFalse(grave.isLive())
        assertNull(grave["text"])
        assertTrue(TepSpace.wisdom(docs(TepSpace.WISDOM to grave)).isEmpty())
    }

    @Test
    fun `commands expire and unknown ones are buried`() {
        val now = t0.toEpochMilli()
        val show = TepSpace.commandDoc(TepSpace.Kind.SHOW, screen = Screen.WISDOM, now = t0)
        val old = TepSpace.commandDoc(TepSpace.Kind.SHOT, now = t0.minusSeconds(3600))
        val weird = JsonObject(TepSpace.commandDoc(TepSpace.Kind.SYNC, now = t0) + ("kind" to kotlinx.serialization.json.JsonPrimitive("dance")))
        val d = docs(TepSpace.COMMANDS to show, TepSpace.COMMANDS to old, TepSpace.COMMANDS to weird)
        val pending = TepSpace.pendingCommands(d, now)
        assertEquals(listOf(TepSpace.Kind.SHOW), pending.map { it.kind })
        assertEquals(Screen.WISDOM, pending.single().screen)
        assertEquals(setOf(old.s("id"), weird.s("id")), TepSpace.staleCommands(d, now).map { it.s("id") }.toSet())
    }

    @Test
    fun `status and routine round trip`() {
        val st = TepSpace.Status("1.4.0", Screen.PHOTOS, true, 80, false, listOf(TepSpace.AppStatus("orbit", true, 5, null)), 100)
        val d = docs(TepSpace.STATUS to TepSpace.statusDoc(st, null, t0))
        assertEquals(st, TepSpace.status(d))
        assertTrue(TepSpace.sameStatus(st, st.copy(at = 200, apps = listOf(TepSpace.AppStatus("orbit", true, 9, null)))))
        assertFalse(TepSpace.sameStatus(st, st.copy(screen = Screen.WISDOM)))

        val r = Routine("trig_0123456789", "tok")
        assertEquals(r, TepSpace.routine(docs(TepSpace.CLAUDE to TepSpace.routineDoc(r, null, t0))))
        assertNull(TepSpace.routine(docs(TepSpace.CLAUDE to TepSpace.routineDoc(Routine("nope", "tok"), null, t0))))
    }

    @Test
    fun `same payload ignores the time`() {
        val a = TepSpace.settingsDoc(TepSettings(), null, t0)
        val b = TepSpace.settingsDoc(TepSettings(), a, t0)
        assertNotEquals(a, b)
        assertTrue(TepSpace.samePayload(b, a))
        assertFalse(TepSpace.samePayload(TepSpace.settingsDoc(TepSettings(intervalSec = 61), a, t0), a))
    }

    private val space1 = "11111111-2222-4333-8444-555555555555"
    private val space2 = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
    private val master1 = B64u.encode(ByteArray(32) { 1 })
    private val master2 = B64u.encode(ByteArray(32) { 2 })

    @Test
    fun `kept links round trip and anything odd is left out`() {
        val racer = TepSpace.SavedLink(SourceId.HABITRACER, space1, master1)
        val orbit = TepSpace.SavedLink(SourceId.ORBIT, space2, master2)
        val badSpace = TepSpace.linkDoc(TepSpace.SavedLink(SourceId.DHD, "not-a-space", master1), null, t0)
        val badMaster = TepSpace.linkDoc(TepSpace.SavedLink(SourceId.HABITBATTLE, space1, "kort"), null, t0)
        val own = TepSpace.linkDoc(TepSpace.SavedLink(SourceId.TEP, space1, master1), null, t0)
        val gone = TepSpace.tombstone(TepSpace.linkDoc(TepSpace.SavedLink(SourceId.DHD, space1, master1), null, t0), t0)
        val d = docs(
            TepSpace.LINKS to TepSpace.linkDoc(racer, null, t0), TepSpace.LINKS to TepSpace.linkDoc(orbit, null, t0),
            TepSpace.LINKS to badSpace, TepSpace.LINKS to badMaster, TepSpace.LINKS to own, TepSpace.LINKS to gone,
        )
        assertEquals(mapOf(SourceId.HABITRACER to racer, SourceId.ORBIT to orbit), TepSpace.links(d))
    }

    @Test
    fun `Power Booster's link keeps its room, and is written once`() {
        // No server space: the room label from the QR key (PROTOCOL.md §9) stands in for it.
        val pb = TepSpace.SavedLink(SourceId.POWERBOOSTER, "MqJFgyuhV13R", master1)
        val d = docs(
            TepSpace.LINKS to TepSpace.linkDoc(pb, null, t0),
            TepSpace.LINKS to TepSpace.linkDoc(TepSpace.SavedLink(SourceId.HABITRACER, "MqJFgyuhV13R", master2), null, t0),
        )
        assertEquals(mapOf(SourceId.POWERBOOSTER to pb), TepSpace.links(d))
        assertTrue(TepSpace.linkWrites(d, listOf(pb), t0).isEmpty())
        assertEquals(emptyMap<SourceId, TepSpace.SavedLink>(), TepSpace.links(docs(TepSpace.LINKS to TepSpace.linkDoc(pb.copy(space = space1), null, t0))))
    }

    @Test
    fun `the tablet only writes links that are new or changed`() {
        val racer = TepSpace.SavedLink(SourceId.HABITRACER, space1, master1)
        val d = docs(TepSpace.LINKS to TepSpace.linkDoc(racer, null, t0))
        assertTrue(TepSpace.linkWrites(d, listOf(racer), t0).isEmpty())
        val moved = racer.copy(space = space2)
        val battle = TepSpace.SavedLink(SourceId.HABITBATTLE, space2, master2)
        val w = TepSpace.linkWrites(d, listOf(moved, battle, TepSpace.SavedLink(SourceId.TEP, space1, master1)), t0)
        assertEquals(listOf("habitracer", "habitbattle"), w.map { it.s("id") })
        assertEquals(space2, w[0].s("space"))
        // A changed link keeps a later stamp than the one it replaces.
        assertTrue(w[0].s("updatedAt")!! > d.coll(TepSpace.LINKS)["habitracer"]!!.s("updatedAt")!!)
    }

    @Test
    fun `a request from the tablet waits for the phone, then is carried out and shown`() {
        val now = t0.toEpochMilli()
        val asked = TepSpace.restoreDoc(listOf(SourceId.ORBIT, SourceId.TEP, SourceId.ORBIT, SourceId.DHD), fromPhone = false, now = t0)
        var d = docs(TepSpace.RESTORE to asked)
        val r = TepSpace.askedRestore(d, now)!!
        assertEquals(listOf(SourceId.ORBIT, SourceId.DHD), r.apps)
        assertFalse(r.fromPhone)
        assertFalse(r.approved(now))
        assertTrue(TepSpace.staleRestores(d, now).isEmpty())

        // Yes on the phone two minutes later: no longer a question, now approved for the tablet.
        val yes = TepSpace.decideRestore(asked, yes = true, now = t0.plusSeconds(120))
        d = docs(TepSpace.RESTORE to yes)
        assertNull(TepSpace.askedRestore(d, now + 120_000))
        assertTrue(TepSpace.restores(d).single().approved(now + 120_000))
        // Still approved nine minutes after the yes, not after eleven.
        assertTrue(TepSpace.restores(d).single().approved(now + 120_000 + 9 * 60_000))
        assertFalse(TepSpace.restores(d).single().approved(now + 120_000 + 11 * 60_000))

        // Carried out: the phone shows the result for a while; after that the tablet buries it.
        val done = TepSpace.doneRestore(yes, "Orbit en Daily Happy Drawing zijn weer gekoppeld.", t0.plusSeconds(130))
        d = docs(TepSpace.RESTORE to done)
        val cur = TepSpace.currentRestore(d, now + 130_000)!!
        assertEquals(TepSpace.RestoreState.DONE, cur.state)
        assertEquals("Orbit en Daily Happy Drawing zijn weer gekoppeld.", cur.result)
        assertFalse(cur.approved(now + 130_000))
        assertTrue(TepSpace.staleRestores(d, now + 130_000).isEmpty())
        assertEquals(1, TepSpace.staleRestores(d, now + 130_000 + 11 * 60_000).size)
    }

    @Test
    fun `a no, an expired question and a broken request are buried`() {
        val now = t0.toEpochMilli()
        val no = TepSpace.decideRestore(TepSpace.restoreDoc(listOf(SourceId.ORBIT), fromPhone = false, now = t0), yes = false, now = t0)
        val old = TepSpace.restoreDoc(listOf(SourceId.ORBIT), fromPhone = false, now = t0.minusSeconds(11 * 60))
        val broken = JsonObject(TepSpace.restoreDoc(listOf(SourceId.ORBIT), fromPhone = false, now = t0) + ("state" to kotlinx.serialization.json.JsonPrimitive("maybe")))
        val fine = TepSpace.restoreDoc(listOf(SourceId.HABITRACER), fromPhone = false, now = t0)
        val d = docs(TepSpace.RESTORE to no, TepSpace.RESTORE to old, TepSpace.RESTORE to broken, TepSpace.RESTORE to fine)
        assertEquals(setOf(no.s("id"), old.s("id"), broken.s("id")), TepSpace.staleRestores(d, now).map { it.s("id") }.toSet())
        assertEquals(fine.s("id"), TepSpace.askedRestore(d, now)!!.id)
        assertEquals(TepSpace.RestoreState.NO, TepSpace.restores(d).first { it.id == no.s("id") }.state)
    }

    @Test
    fun `a request from the phone is confirmed already`() {
        val now = t0.toEpochMilli()
        val r = TepSpace.restores(docs(TepSpace.RESTORE to TepSpace.restoreDoc(listOf(SourceId.HABITBATTLE), fromPhone = true, now = t0))).single()
        assertTrue(r.fromPhone)
        assertTrue(r.approved(now))
        assertFalse(r.waiting(now))
    }

    @Test
    fun `the outcome reads as one line`() {
        assertEquals("Orbit is weer gekoppeld.", TepSpace.restoreSummary(listOf(SourceId.ORBIT), emptyList()))
        assertEquals(
            "Orbit, HabitRacer en Habit Battle zijn weer gekoppeld. Niet gelukt: Daily Happy Drawing (geen verbinding).",
            TepSpace.restoreSummary(listOf(SourceId.ORBIT, SourceId.HABITRACER, SourceId.HABITBATTLE), listOf(SourceId.DHD to "Geen verbinding.")),
        )
        assertEquals("Er was niets om terug te koppelen.", TepSpace.restoreSummary(emptyList(), emptyList()))
    }
}
