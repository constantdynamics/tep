package nl.constantdynamics.tep.space

import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.isLive
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.feedback.Routine
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceDocs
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
}
