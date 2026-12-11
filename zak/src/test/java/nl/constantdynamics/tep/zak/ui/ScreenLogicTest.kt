package nl.constantdynamics.tep.zak.ui

import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.feedback.FeedbackException
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.zak.data.CircleFlow
import nl.constantdynamics.tep.zak.data.ZakState
import nl.constantdynamics.tep.zak.image.PhotoDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScreenLogicTest {
    @Test
    fun `the settings mirror the tablet's choices`() {
        assertEquals("3 min", TabletChoices.intervalLabel(180))
        assertEquals("45 s", TabletChoices.intervalLabel(45))
        assertEquals("1 min 30 s", TabletChoices.intervalLabel(90))
        assertEquals(6, TabletChoices.indexOfClosest(180))
        assertEquals(0, TabletChoices.indexOfClosest(1))
        // Words of Wisdom, the photo frame and the Tijdlijn each have their own "how often".
        val keys = TabletChoices.WEIGHTS.map { it.key }
        assertEquals(listOf("orbit", "habitracer", "habitbattle", "dailyhappydrawing", "powerbooster", "ffeerder", "wisdom", "photos", "tijdlijn"), keys)
        assertEquals(Screen.WISDOM.weightKey, "wisdom")
        assertTrue(keys.all { it in TepSettings.DEFAULT_WEIGHTS })
        assertEquals(6, TabletChoices.WEIGHT_LABELS.size)
    }

    @Test
    fun `a pause runs until the start of tomorrow's screen time`() {
        val zone = ZoneId.of("Europe/Amsterdam")
        val today = LocalDate.of(2026, 12, 8)
        val at = TabletChoices.tomorrowMorning(TepSettings(onTime = "08:30"), today, zone)
        assertEquals(LocalDate.of(2026, 12, 9).atTime(8, 29).atZone(zone).toInstant().toEpochMilli(), at)
        val noSchedule = TabletChoices.tomorrowMorning(TepSettings(scheduleOn = false), today, zone)
        assertEquals(LocalDate.of(2026, 12, 9).atTime(5, 59).atZone(zone).toInstant().toEpochMilli(), noSchedule)
    }

    @Test
    fun `pairing on the tablet shows its progress`() {
        val sent = LinkPending(pair = true, at = 1_000)
        assertEquals("Verstuurd. De tablet koppelt…", pendingText(sent, null, 0, 2_000))
        // An old status (from before the command) does not count yet.
        assertEquals("Verstuurd. De tablet koppelt…", pendingText(sent, TepSpace.AppStatus("orbit", true, 0, null), 500, 2_000))
        assertNull(pendingText(sent, TepSpace.AppStatus("orbit", true, 0, null), 1_500, 2_000))
        assertEquals("Deze code werkt niet (meer).", pendingText(sent, TepSpace.AppStatus("orbit", false, 0, "Deze code werkt niet (meer)."), 1_500, 2_000))
        assertTrue(pendingText(sent, null, 0, 62_000)!!.startsWith("De tablet heeft nog niet gereageerd"))
        val unpair = LinkPending(pair = false, at = 1_000)
        assertEquals("Verstuurd. De tablet ontkoppelt…", pendingText(unpair, TepSpace.AppStatus("orbit", true, 0, null), 1_500, 2_000))
        assertNull(pendingText(unpair, TepSpace.AppStatus("orbit", false, 0, null), 1_500, 2_000))
    }

    @Test
    fun `the Claude routine is checked before saving`() {
        assertEquals("Plak de URL van de taak.", routineProblem("", "x"))
        assertTrue(routineProblem("https://example.com/fire", "x")!!.startsWith("Dit is geen URL"))
        assertEquals("Plak de token.", routineProblem("trig_abcdef123", " "))
        assertNull(routineProblem("trig_abcdef123", "geheim"))
        assertNull(routineProblem("https://api.anthropic.com/v1/claude_code/routines/trig_abcdef123/fire", "geheim"))
    }

    @Test
    fun `plain messages after adding photos`() {
        assertEquals("3 foto's toegevoegd.", addedMessage(3, 0, 0))
        assertEquals("1 foto toegevoegd. Er passen hoogstens 60 foto's op de tablet; 2 konden er niet meer bij. Haal er eerst een paar weg.", addedMessage(1, 2, 0))
        assertEquals("1 foto kon Tep op zak niet openen.", addedMessage(0, 0, 1))
    }

    @Test
    fun `sync and app lines`() {
        assertEquals("Deze koppeling werkt niet meer", syncLine(ZakState(linkBroken = true, error = "x"), 0))
        assertEquals("Geen verbinding", syncLine(ZakState(error = "Geen verbinding"), 0))
        assertEquals("Bijgewerkt zojuist", syncLine(ZakState(lastOk = 1_000), 2_000))
        assertEquals("niet gekoppeld", appLine(null, 0))
        assertEquals("Te druk", appLine(TepSpace.AppStatus("orbit", true, 5, "Te druk"), 10))
        assertEquals("bijgewerkt zojuist", appLine(TepSpace.AppStatus("orbit", true, 5, null), 10))
    }

    @Test
    fun `photos are decoded big enough, never needlessly big`() {
        assertEquals(1, PhotoDecoder.sampleSize(1600, 1200, 1600))
        assertEquals(2, PhotoDecoder.sampleSize(4000, 3000, 1600))
        assertEquals(4, PhotoDecoder.sampleSize(9000, 6000, 1600))
        assertEquals(1, PhotoDecoder.sampleSize(800, 600, 1600))
        // EXIF orientation 6 (the phone held upright) turns a quarter clockwise.
        assertEquals(PhotoDecoder.Turn(90, false), PhotoDecoder.turn(6))
        assertEquals(PhotoDecoder.Turn(0, false), PhotoDecoder.turn(1))
        assertEquals(PhotoDecoder.Turn(270, false), PhotoDecoder.turn(8))
    }

    @Test
    fun `a busy Claude asks for another tap, other errors pass through`() {
        assertEquals("Claude is even druk. Tik over een minuut op Opnieuw.", CircleFlow.failText(FeedbackException("Claude is even druk: het gaat later vanzelf.", true)))
        assertEquals("Geen verbinding", CircleFlow.failText(FeedbackException("Geen verbinding", true)))
    }

    @Test
    fun `the QR code holds the link`() {
        val m = qrModules("tep://koppel?v=1&app=tep&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8")
        assertTrue(m.size >= 21)
        assertEquals(m.size, m[0].size)
        // The three finder patterns: dark corners.
        assertTrue(m[0][0] && m[0][m.size - 1] && m[m.size - 1][0])
    }

    @Test
    fun `minutes left round up and never show zero`() {
        assertEquals(10, minutesLeft(600_000, 0))
        assertEquals(1, minutesLeft(1_000, 0))
        assertEquals(1, minutesLeft(0, 5_000))
        assertEquals(2, minutesLeft(61_000, 0))
    }
}
