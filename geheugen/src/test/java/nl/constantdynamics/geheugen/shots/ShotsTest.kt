package nl.constantdynamics.geheugen.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import nl.constantdynamics.geheugen.logic.Challenge
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Entry
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Outcome
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.geheugen.logic.Trials
import nl.constantdynamics.geheugen.ui.Mem
import nl.constantdynamics.geheugen.ui.ResponseInput
import nl.constantdynamics.geheugen.ui.phone.LessonScreen
import nl.constantdynamics.geheugen.ui.phone.MemTheme
import nl.constantdynamics.geheugen.ui.phone.MemorytrimmertApp
import nl.constantdynamics.geheugen.ui.phone.PhoneActions
import nl.constantdynamics.geheugen.ui.phone.PhoneModel
import nl.constantdynamics.geheugen.ui.phone.PlayScreen
import nl.constantdynamics.geheugen.ui.phone.SettingsScreen
import nl.constantdynamics.geheugen.ui.phone.Tab
import nl.constantdynamics.geheugen.ui.tablet.AskScreen
import nl.constantdynamics.geheugen.ui.tablet.RememberScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Pictures of the phone app and Tep's two screens, to look at (not compared). Run with
 * `./gradlew :geheugen:testDebugUnitTest -Pshots`; they land in geheugen/build/shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 10)

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("geheugen.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { MemTheme { Box(Modifier.fillMaxSize().background(Mem.Bg)) { content() } } }
    }

    /** Six weeks of playing: a few games most days, slowly better; Tep asking a few times a day. */
    private fun history(): List<Entry> {
        val r = Random(7)
        val out = ArrayList<Entry>()
        for (back in 41 downTo 0) {
            val d = today.minusDays(back.toLong())
            if (r.nextInt(7) == 0) continue
            val noon = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            var t = noon
            listOf(Game.DIGITS, Game.BLOCKS, Game.COLOURS, Game.LETTERS).shuffled(r).take(2).forEach { g ->
                val base = g.start + (41 - back) / 12.0
                repeat(12) {
                    val l = (base + r.nextInt(-1, 2)).toInt().coerceIn(2, g.max)
                    out += Entry(Ctx.PHONE, d, Result(g.id, t++, l, r.nextInt(10) < 7, l))
                }
            }
            repeat(r.nextInt(3, 7)) { i ->
                val g = Game.TEP[(back + i) % Game.TEP.size]
                val l = 1 + (41 - back) / 10 + r.nextInt(0, 2)
                val ok: Boolean? = if (r.nextInt(8) == 0) null else r.nextInt(10) < 7
                out += Entry(Ctx.TEP, d, Result(g.id, t++, l, ok, TepPlan.items(g, l), TepPlan.delayMin(l)))
            }
        }
        return out.sortedBy { it.r.t }
    }

    private val model by lazy { PhoneModel(entries = history(), paired = true, syncLine = "Bijgewerkt om 14:02", rounds = 3, version = "1.0.0") }
    private val actions = PhoneActions(save = {}, qr = { _, m -> Box(m.background(Color(0xFF0B0C10))) })

    // ---- phone: Samsung A52, 1080 × 2400 at 420 dpi ----

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneToday() {
        show { MemorytrimmertApp(model, actions, today) }
        shot("phone-1-vandaag")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneTodayEmpty() {
        show { MemorytrimmertApp(PhoneModel(version = "1.0.0"), actions, today) }
        shot("phone-1b-vandaag-leeg")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneProgress() {
        show { MemorytrimmertApp(model, actions, today, startTab = Tab.PROGRESS) }
        shot("phone-2-voortgang")
        rule.onNodeWithText("Week").performClick()
        shot("phone-2b-voortgang-week")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h2000dp-port-xxhdpi")
    @Test fun phoneProgressLong() {
        show { MemorytrimmertApp(model, actions, today, startTab = Tab.PROGRESS) }
        rule.onNodeWithText("Blokjes").performClick()
        shot("phone-2c-voortgang-lang")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phonePlay() {
        show { PlayScreen(Game.DIGITS, true, model, actions, onClose = {}) }
        shot("phone-3-spel-intro")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneAnswerDigits() {
        show { Column(Modifier.padding(20.dp)) { ResponseInput(Trials.phone(Game.DIGITS, 6, Random(1)), onSubmit = {}) } }
        shot("phone-4-antwoord-cijfers")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneAnswerBind() {
        show { Column(Modifier.padding(20.dp)) { ResponseInput(Trials.phone(Game.BIND, 4, Random(1)), onSubmit = {}) } }
        shot("phone-4b-antwoord-kleur-vorm")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneAnswerColours() {
        show { Column(Modifier.padding(20.dp)) { ResponseInput(Trials.phone(Game.COLOURS, 5, Random(1)), onSubmit = {}) } }
        shot("phone-4c-antwoord-kleuren")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneLessons() {
        show { MemorytrimmertApp(model, actions, today, startTab = Tab.LESSONS) }
        shot("phone-5-lessen")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneLesson() {
        show { LessonScreen("groeperen", onBack = {}, onOpen = {}) }
        shot("phone-5b-les")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneSettings() {
        show { SettingsScreen(model, actions.let { PhoneActions(save = {}, pair = { "tep://koppel" }, qr = it.qr) }, onBack = {}) }
        shot("phone-6-instellingen")
    }

    // ---- Tep: the tablet in landscape ----

    private fun challenge(game: Game, level: Int, shownAgo: Long = 0): Challenge {
        val t = Trials.tep(game, level, Random(5))
        val now = System.currentTimeMillis() - shownAgo
        val view = TepPlan.viewMs(t)
        val askAt = now + view + t.delayMin * 60_000L
        return Challenge("c-${game.id}", 0, t, now, view, askAt, askAt + TepPlan.ASK_MS)
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepRemember() {
        show { RememberScreen(challenge(Game.DIGITS, 4)) }
        shot("tep-1-onthoud-cijfers")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepRememberPlaces() {
        show { RememberScreen(challenge(Game.PLACES, 5)) }
        shot("tep-1b-onthoud-waar")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepRememberColours() {
        show { RememberScreen(challenge(Game.COLOURS, 4)) }
        shot("tep-1c-onthoud-kleuren")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepHold() {
        val c = challenge(Game.DIGITS, 4)
        show { RememberScreen(c.copy(shownAt = c.shownAt - c.viewMs - 1_000)) }
        shot("tep-2-houd-vast")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepAsk() {
        val c = challenge(Game.DIGITS, 4)
        show { AskScreen(c.copy(askAt = System.currentTimeMillis() - 60_000, shownAt = System.currentTimeMillis() - 3 * 60_000), null, {}) }
        shot("tep-3-wat-was-het-cijfers")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepAskPattern() {
        val c = challenge(Game.PATTERN, 4, shownAgo = 3 * 60_000L)
        show { AskScreen(c.copy(askAt = System.currentTimeMillis() - 60_000), null, {}) }
        shot("tep-3b-wat-was-het-patroon")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepAskChange() {
        val c = challenge(Game.CHANGE, 4, shownAgo = 3 * 60_000L)
        show { AskScreen(c.copy(askAt = System.currentTimeMillis() - 60_000), null, {}) }
        shot("tep-3c-wat-was-het-veranderd")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepVerdict() {
        val c = challenge(Game.DIGITS, 4)
        val given = c.trial.answer.toMutableList().also { it[2] = if (it[2] == "1") "2" else "1" }
        val o = Outcome(c.id, c.trial, false, given, System.currentTimeMillis(), 3)
        show { AskScreen(null, o, {}) }
        shot("tep-4-uitslag-fout")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepVerdictRight() {
        val c = challenge(Game.PATTERN, 4)
        show { AskScreen(null, Outcome(c.id, c.trial, true, c.trial.answer, System.currentTimeMillis(), 5), {}) }
        shot("tep-4b-uitslag-goed")
    }
}
