package nl.constantdynamics.tep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TepSettingsTest {
    private val s = TepSettings() // 09:00–17:00, weekend off

    @Test
    fun `settings from an older Tep get Power Booster with its defaults, and keep the rest`() {
        val old = TepSettings(appWeight = mapOf("orbit" to 5, "habitracer" to 0, "habitbattle" to 2, "dailyhappydrawing" to 1), momentsOn = setOf("orbit"))
        val now = old.withNewApps()
        assertEquals(3, now.weight(nl.constantdynamics.tep.sync.SourceId.POWERBOOSTER))
        assertEquals(5, now.weight(nl.constantdynamics.tep.sync.SourceId.ORBIT))
        assertEquals(0, now.weight(nl.constantdynamics.tep.sync.SourceId.HABITRACER))
        assertEquals(setOf("orbit", "powerbooster"), now.momentsOn)
        // Switched off later by hand: stays off.
        val off = now.withWeight(nl.constantdynamics.tep.sync.SourceId.POWERBOOSTER, 0).withMoments(nl.constantdynamics.tep.sync.SourceId.POWERBOOSTER, false)
        assertEquals(off, off.withNewApps())
    }

    @Test
    fun `settings of Tep 1_9 get the jump for a HabitRacer overtake once, a later choice stays`() {
        val old = TepSettings(momentsOn = setOf("orbit", "habitbattle", "powerbooster"), momentsKnown = emptySet())
        val now = old.withNewApps()
        assertTrue(now.momentsFor(nl.constantdynamics.tep.sync.SourceId.HABITRACER))
        assertEquals(setOf("orbit", "habitbattle", "powerbooster", "habitracer"), now.momentsOn)
        assertEquals(now, now.withNewApps())

        val off = now.withMoments(nl.constantdynamics.tep.sync.SourceId.HABITRACER, false)
        assertFalse(off.momentsFor(nl.constantdynamics.tep.sync.SourceId.HABITRACER))
        assertEquals(off, off.withNewApps())
        // A switch flipped before the migration ran counts as a choice too.
        val choseOff = old.withMoments(nl.constantdynamics.tep.sync.SourceId.HABITRACER, false)
        assertEquals(choseOff, choseOff.withNewApps())
        // New settings already know it.
        assertEquals(TepSettings(), TepSettings().withNewApps())
    }

    @Test
    fun `a settings file of Tep 1_9 reads with the HabitRacer jump on, one of 1_10 as it was`() {
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val racer = nl.constantdynamics.tep.sync.SourceId.HABITRACER
        val off = TepSettings().withMoments(racer, false)
        val file = json.encodeToJsonElement(TepSettings.serializer(), off) as kotlinx.serialization.json.JsonObject
        assertEquals(off, TepSettings.fromStored(file))
        val older = kotlinx.serialization.json.JsonObject(file - TepSettings.MOMENTS_KNOWN)
        assertTrue(TepSettings.fromStored(older)!!.momentsFor(racer))
    }

    @Test
    fun `awake inside screen times on weekdays only`() {
        assertTrue(s.awakeAt(LocalDateTime.parse("2026-12-08T09:00"), 0))
        assertTrue(s.awakeAt(LocalDateTime.parse("2026-12-08T16:59"), 0))
        assertFalse(s.awakeAt(LocalDateTime.parse("2026-12-08T17:00"), 0))
        assertFalse(s.awakeAt(LocalDateTime.parse("2026-12-08T08:59"), 0))
        assertFalse(s.awakeAt(LocalDateTime.parse("2026-12-12T12:00"), 0)) // Saturday
        assertTrue(s.copy(weekendOff = false).awakeAt(LocalDateTime.parse("2026-12-12T12:00"), 0))
        assertTrue(s.copy(scheduleOn = false).awakeAt(LocalDateTime.parse("2026-12-12T03:00"), 0))
    }

    @Test
    fun `screen times may cross midnight`() {
        val night = s.copy(onTime = "20:00", offTime = "02:00", weekendOff = false)
        assertTrue(night.awakeAt(LocalDateTime.parse("2026-12-08T23:00"), 0))
        assertTrue(night.awakeAt(LocalDateTime.parse("2026-12-09T01:30"), 0))
        assertFalse(night.awakeAt(LocalDateTime.parse("2026-12-09T12:00"), 0))
    }

    @Test
    fun `pause keeps the screen dark`() {
        assertFalse(s.copy(pausedUntil = 1000).awakeAt(LocalDateTime.parse("2026-12-08T10:00"), 999))
        assertTrue(s.copy(pausedUntil = 1000).awakeAt(LocalDateTime.parse("2026-12-08T10:00"), 1000))
    }

    @Test
    fun `next wake skips the weekend and the pause`() {
        assertEquals(LocalDateTime.parse("2026-12-09T09:00"), s.nextWake(LocalDateTime.parse("2026-12-08T17:30"), 0))
        assertEquals(LocalDateTime.parse("2026-12-14T09:00"), s.nextWake(LocalDateTime.parse("2026-12-11T17:30"), 0)) // Friday → Monday
        assertNull(s.copy(pausedUntil = Long.MAX_VALUE).nextWake(LocalDateTime.parse("2026-12-08T17:30"), 0))
        assertNull(s.copy(scheduleOn = false).nextWake(LocalDateTime.parse("2026-12-08T17:30"), 0))
    }

    @Test
    fun `pin hash`() {
        assertEquals(TepSettings.hashPin("1234"), TepSettings.hashPin("1234"))
        assertTrue(TepSettings.hashPin("1234") != TepSettings.hashPin("1235"))
    }
}
