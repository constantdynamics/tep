package nl.constantdynamics.lessen.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Day
import nl.constantdynamics.lessen.logic.Feedback
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.logic.Records
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.phone.ClaudeScreen
import nl.constantdynamics.lessen.ui.phone.FfeerderApp
import nl.constantdynamics.lessen.ui.phone.LesTheme
import nl.constantdynamics.lessen.ui.phone.Onboarding
import nl.constantdynamics.lessen.ui.phone.PhoneActions
import nl.constantdynamics.lessen.ui.phone.PhoneModel
import nl.constantdynamics.lessen.ui.phone.Tab
import nl.constantdynamics.lessen.ui.tablet.LessonScreen
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.SourceDocs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * Pictures of the phone app (in its three looks) and Tep's screen, to look at (not compared). Run with
 * `./gradlew :lessen:testDebugUnitTest -Pshots`; they land in lessen/build/shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val catalog = Catalog.parse(File("src/main/assets/lessen/tips.json").readText())
    private val today = LocalDate.of(2026, 12, 11)
    private var t = Instant.parse("2026-11-20T08:00:00Z")

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("lessen.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { LesTheme { Box(Modifier.fillMaxSize().background(Les.Bg)) { content() } } }
    }

    private fun apply(docs: SourceDocs, writes: List<Pair<String, JsonObject>>): SourceDocs {
        val colls = docs.docs.mapValues { it.value.toMutableMap() }.toMutableMap()
        for ((c, d) in writes) colls.getOrPut(c) { mutableMapOf() }[d.s("id")!!] = d
        t = t.plusSeconds(60)
        return SourceDocs(colls)
    }

    /** Three weeks of Ffeerder: a tip most days, a few saved, some actions, a few "niet interessant" about the garden. */
    private fun docs(look: Look, todayTip: Int = 11, feedback: Feedback? = null): SourceDocs {
        var d = apply(SourceDocs(), listOf(Records.profileDoc(SourceDocs(), Profile(listOf(1, 2, 3, 6, 7, 9), look = look), t)))
        val past = listOf(4, 104, 22, 117, 63, 185, 1, 52, 123, 115, 9, 88, 102, 25)
        past.forEachIndexed { i, id -> d = apply(d, listOf(Records.dayDoc(d, Day(today.minusDays(14L - i), id), t))) }
        d = apply(d, listOf(Records.dayDoc(d, Day(today, todayTip), t)))
        for (id in listOf(104, 117, 185, 1)) d = apply(d, Records.save(d, id, true, Records.VIA_PHONE, t))
        d = apply(d, Records.save(d, 115, true, Records.VIA_TEP, t))
        for (id in listOf(52, 56, 58)) d = apply(d, Records.feedback(d, id, Feedback.NOT_INTERESTING, Records.VIA_PHONE, t))
        d = apply(d, Records.feedback(d, 22, Feedback.USEFUL, Records.VIA_PHONE, t))
        d = apply(d, Records.feedback(d, 123, Feedback.USEFUL, Records.VIA_PHONE, t))
        d = apply(d, listOf(Records.addAction(d, 4, now = t, id = "a1")))
        d = apply(d, listOf(Records.addAction(d, 117, now = t, id = "a2")))
        d = apply(d, listOf(Records.addAction(d, 101, now = t, id = "a3")))
        d = apply(d, Records.completeAction(d, "a3", true, t))
        if (feedback != null) d = apply(d, Records.feedback(d, todayTip, feedback, Records.VIA_PHONE, t))
        return d
    }

    private fun model(look: Look = Look.GLOW, tip: Int = 11, feedback: Feedback? = null, claude: Boolean = true) = PhoneModel(
        catalog = catalog, book = Records.book(docs(look, tip, feedback)), today = today, paired = true, linked = true,
        syncLine = "Bijgewerkt om 08:02", claude = claude, version = "1.0.0",
    )

    private val actions = PhoneActions(qr = { _, m -> Box(m.background(Color(0xFF0B0C10))) })

    // ---- phone: Samsung A52, 1080 × 2400 at 420 dpi ----

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun welcome() {
        show { Onboarding(PhoneModel(catalog, Records.book(SourceDocs()), today), actions) }
        shot("phone-0a-welkom")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun chooseCategories() {
        show { Onboarding(PhoneModel(catalog, Records.book(SourceDocs()), today), actions, startStep = 1) }
        listOf("Geld & Toekomst", "Woning", "Gezondheid", "Werk").forEach { rule.onNodeWithText(it).performClick() }
        shot("phone-0b-onderwerpen")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun chooseLook() {
        show { Onboarding(PhoneModel(catalog, Records.book(SourceDocs()), today), actions, startStep = 2) }
        shot("phone-0c-stijl")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun reminder() {
        show { Onboarding(PhoneModel(catalog, Records.book(SourceDocs()), today), actions, startStep = 3) }
        shot("phone-0d-herinnering")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun todayGlow() {
        show { FfeerderApp(model(Look.GLOW), actions) }
        shot("phone-1a-vandaag-gloed")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun todayBand() {
        show { FfeerderApp(model(Look.BAND), actions) }
        shot("phone-1b-vandaag-band")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun todayInk() {
        show { FfeerderApp(model(Look.INK), actions) }
        shot("phone-1c-vandaag-inkt")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h1700dp-port-xxhdpi")
    @Test fun todayOpen() {
        show { FfeerderApp(model(Look.GLOW), actions) }
        rule.onNodeWithText("Waarom, hoe en let op").performClick()
        shot("phone-1d-vandaag-open")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun todayNotInteresting() {
        show { FfeerderApp(model(Look.GLOW, tip = 57, feedback = Feedback.NOT_INTERESTING), actions) }
        shot("phone-1e-niet-interessant")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun saved() {
        show { FfeerderApp(model(), actions, startTab = Tab.SAVED) }
        shot("phone-2-bewaard")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun actionList() {
        show { FfeerderApp(model(), actions, startTab = Tab.ACTIONS) }
        shot("phone-3-acties")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h2600dp-port-xxhdpi")
    @Test fun profile() {
        show { FfeerderApp(model(claude = false), actions, startTab = Tab.PROFILE) }
        shot("phone-4-profiel")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun claude() {
        val answer = """
            Met een combiketel van twaalf jaar zit je in de fase waarin onderhoud het meeste oplevert: kleine slijtage aan de pakkingen en de warmtewisselaar wordt dan op tijd gevonden.

            - Kijk in je onderhoudsboekje of op de sticker op de ketel wanneer hij voor het laatst is nagekeken.
            - Vraag bij twee installateurs een onderhoudscontract op; vaak is dat voordeliger dan losse beurten.
            - Vraag tijdens de beurt meteen naar de verwachte levensduur, zodat je kunt sparen voor vervanging.

            Eerste stap: bel deze week een installateur en plan de beurt vóór het koudste deel van de winter.
        """.trimIndent()
        show { ClaudeScreen(11, model(), actions, onBack = {}, initialAnswer = answer) }
        shot("phone-5-vraag-claude")
    }

    // ---- Tep: 1333 × 800 dp, landscape ----

    private fun tep(look: Look, id: Int, saved: Boolean = false, learned: List<String>? = null, kicker: String = "Tip van vandaag") {
        val tip = catalog.tip(id)!!
        show { LessonScreen(tip, catalog.categoryOf(tip), look, kicker, saved, {}, {}, learned) }
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepGlow() {
        tep(Look.GLOW, 11)
        shot("tep-1a-gloed")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepBand() {
        tep(Look.BAND, 104, saved = true, kicker = "Ffeerder")
        shot("tep-1b-band")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepInk() {
        tep(Look.INK, 186, kicker = "Ffeerder")
        shot("tep-1c-inkt")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepLongest() {
        val longest = catalog.tips.maxBy { it.why.length + it.how.sumOf { s -> s.length } + it.watch.length }
        tep(Look.GLOW, longest.id, kicker = "Ffeerder")
        shot("tep-1d-langste-tip")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tepNotInteresting() {
        tep(Look.GLOW, 57, learned = listOf("tuin", "tuinieren"), kicker = "Ffeerder")
        shot("tep-2-niet-interessant")
    }
}
