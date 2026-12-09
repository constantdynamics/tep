package nl.constantdynamics.geschiedenis.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import org.robolectric.shadows.ShadowDialog
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import nl.constantdynamics.geschiedenis.data.SavedView
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.test.core.app.ApplicationProvider
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.data.WorldAsset
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Pieces
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Precision
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.model.World
import nl.constantdynamics.geschiedenis.ui.MapStyle
import nl.constantdynamics.geschiedenis.ui.WorldMap
import nl.constantdynamics.geschiedenis.ui.phone.DETAIL_PAGE
import nl.constantdynamics.geschiedenis.ui.phone.TijdlijnPhone
import nl.constantdynamics.geschiedenis.ui.tablet.Recent
import nl.constantdynamics.geschiedenis.ui.tablet.TijdlijnPiece
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Pictures of the phone app and Tep's screen, to look at (not compared). Run with
 * `./gradlew :geschiedenis:testDebugUnitTest -Pshots`; they land in geschiedenis/build/shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val catalog = Catalog.parse(
        File("src/main/assets/geschiedenis/events.json").readText(), File("src/main/assets/geschiedenis/places.json").readText(),
        File("src/main/assets/geschiedenis/icons.json").readText(),
    )

    init {
        WorldAsset.set(File("src/main/assets/geschiedenis/world.bin").inputStream().use { World.read(it) })
    }
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun prefs(name: String) = TijdlijnPrefs(context, name)

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        // Draw the window into a bitmap ourselves: captureToImage waits for a frame Robolectric never draws.
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        // A dialog (the phone's Verhaallijn and Ontdek) is a window of its own: over the dim, in the middle.
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { d ->
            canvas.drawColor(android.graphics.Color.argb(150, 0, 0, 0))
            canvas.save()
            canvas.translate((view.width - d.width) / 2f, (view.height - d.height) / 2f)
            d.draw(canvas)
            canvas.restore()
        }
        val dir = File(System.getProperty("geschiedenis.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @Composable () -> Unit) {
        Recent.ids.clear()
        rule.mainClock.autoAdvance = false
        rule.setContent(content)
    }

    // Samsung A52: 1080 × 2400 at 420 dpi. Inter comes from the phone app's own fonts.
    private val inter = FontFamily(
        Font(File("../tijdlijn/src/main/res/font/inter_regular.ttf"), FontWeight.Normal),
        Font(File("../tijdlijn/src/main/res/font/inter_medium.ttf"), FontWeight.Medium),
        Font(File("../tijdlijn/src/main/res/font/inter_semibold.ttf"), FontWeight.SemiBold),
        Font(File("../tijdlijn/src/main/res/font/inter_bold.ttf"), FontWeight.Bold),
    )

    private fun phonePrefs(name: String, filters: Filters = Filters()) = prefs(name).apply {
        saveView(SavedView(1485.0, 0.14))
        saveFilters(filters)
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneMain() {
        show { TijdlijnPhone(catalog, phonePrefs("p1"), "1.2.0", {}, font = inter) }
        shot("phone-main")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneDetail() {
        show { TijdlijnPhone(catalog, phonePrefs("p2"), "1.2.0", {}, font = inter) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Zoeken").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription("Zoek een gebeurtenis").performTextInput("drukpers")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.onAllNodesWithText(catalog["gutenberg"]!!.name)[0].performClick()
        shot("phone-detail")
    }

    /** A connected event opens as a new page, from the top; back returns to the first page where it was. */
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneDetailNewPageFromTheTop() {
        show { TijdlijnPhone(catalog, phonePrefs("p4"), "1.2.0", {}, font = inter) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Zoeken").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription("Zoek een gebeurtenis").performTextInput("drukpers")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        val first = catalog["gutenberg"]!!
        rule.onAllNodesWithText(first.name)[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)

        val page = hasTestTag(DETAIL_PAGE)
        fun scrolled() = rule.onAllNodes(page, useUnmergedTree = true).fetchSemanticsNodes().single().config[SemanticsProperties.VerticalScrollAxisRange].value()
        val next = catalog.all(first.causes + first.related + first.effects).first()
        rule.onNode(page, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val link = rule.onAllNodes(hasText(next.name, substring = true) and hasAnyAncestor(page), useUnmergedTree = true)[0]
        val down = scrolled()
        assertTrue("scrolled: $down", down > 100f)

        link.performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)
        assertEquals(0f, scrolled(), 0.5f)
        assertTrue(rule.onAllNodes(hasText(next.name) and hasAnyAncestor(page), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        shot("phone-detail-next")

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)
        assertEquals(down, scrolled(), 0.5f)
        assertTrue(rule.onAllNodes(hasText(first.name) and hasAnyAncestor(page), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneStory() {
        show { TijdlijnPhone(catalog, phonePrefs("p5"), "1.2.0", {}, font = inter) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Zoeken").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription("Zoek een gebeurtenis").performTextInput("drukpers")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.onAllNodesWithText(catalog["gutenberg"]!!.name)[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)
        val page = hasTestTag(DETAIL_PAGE)
        val button = rule.onNode(hasText("Open als verhaallijn", substring = true) and hasAnyAncestor(page), useUnmergedTree = true)
        rule.onNode(page, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        button.performScrollTo()
        button.performClick()
        shot("phone-story")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneDiscover() {
        show { TijdlijnPhone(catalog, phonePrefs("p6"), "1.2.0", {}, font = inter) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Ontdek een willekeurige gebeurtenis").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(4000)
        shot("phone-discover")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneFilters() {
        val f = Filters().flip(Category.SPORT).flip(Category.NATUUR)
        show { TijdlijnPhone(catalog, phonePrefs("p3", f), "1.2.0", {}, font = inter) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Filters, 2 uit").performClick()
        shot("phone-filters")
    }

    // Lenovo Tab P11: 2000 × 1200, landscape.
    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletAround() {
        show { TijdlijnPiece(catalog, 0, prefs("t1"), {}, {}, random = Random(3)) }
        shot("tep-tijdlijn")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletTheme() {
        show { TijdlijnPiece(catalog, 1, prefs("t2"), {}, {}, random = Random(11)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText("Wist je dat", substring = true)[0].performClick()
        shot("tep-tijdlijn-thema")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletDetail() {
        val focus = Pieces.pick(catalog.events, 0, Random(5))!!.focus
        show { TijdlijnPiece(catalog, 0, prefs("t3"), {}, {}, random = Random(5)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText(focus.name)[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)
        shot("tep-tijdlijn-detail")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletStory() {
        val focus = Pieces.pick(catalog.events, 0, Random(5))!!.focus
        show { TijdlijnPiece(catalog, 0, prefs("t5"), {}, {}, random = Random(5)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText(focus.name)[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800)
        rule.onAllNodesWithText("Open als verhaallijn")[0].performClick()
        shot("tep-tijdlijn-verhaal")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletFilters() {
        show { TijdlijnPiece(catalog, 0, prefs("t4"), {}, {}, random = Random(8)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText("Filters")[0].performClick()
        shot("tep-tijdlijn-filters")
    }

    /** The maps in both styles: a city in the world and in Europe, a region in Asia (Russia split at the Urals) and in Europe. */
    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun maps() {
        val asia = catalog.events.filter { it.region == Region.AZIE && it.place?.precision == Precision.REGION }.maxBy { it.popularity }
        val picks = listOf(catalog["columbus"]!!, catalog["da-vinci"]!!, asia, catalog["vikingen"]!!)
        show {
            Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF07070C)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (style in listOf(MapStyle.Atlas, MapStyle.Night)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (e in picks) {
                            val europe = nl.constantdynamics.geschiedenis.model.MapView.of(e) == nl.constantdynamics.geschiedenis.model.MapView.EUROPE
                            WorldMap(e, style, if (europe) Modifier.size(300.dp, 181.dp) else Modifier.size(340.dp, 148.dp))
                        }
                    }
                }
            }
        }
        shot("maps")
    }
}
