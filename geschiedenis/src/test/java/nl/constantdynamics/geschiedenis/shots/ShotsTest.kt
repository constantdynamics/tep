package nl.constantdynamics.geschiedenis.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Pieces
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Category
import nl.constantdynamics.geschiedenis.model.Region
import nl.constantdynamics.geschiedenis.ui.EventDetail
import nl.constantdynamics.geschiedenis.ui.FilterPanel
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Look
import nl.constantdynamics.geschiedenis.ui.Slate
import nl.constantdynamics.geschiedenis.ui.phone.TijdlijnPhone
import nl.constantdynamics.geschiedenis.ui.tablet.Recent
import nl.constantdynamics.geschiedenis.ui.tablet.TijdlijnPiece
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

    private val catalog = Catalog.parse(File("src/main/assets/geschiedenis/events.json").readText())
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun prefs(name: String) = TijdlijnPrefs(context, name)

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        // Draw the window into a bitmap ourselves: captureToImage waits for a frame Robolectric never draws.
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("geschiedenis.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @Composable () -> Unit) {
        Recent.ids.clear()
        rule.mainClock.autoAdvance = false
        rule.setContent(content)
    }

    // Samsung A52: 1080 × 2400 at 420 dpi.
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneMain() {
        show { TijdlijnPhone(catalog, prefs("p1"), "1.0.0", {}) }
        shot("phone-main")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneDetail() {
        val e = catalog["mona-lisa"] ?: catalog.events.filter { it.teaser != null }.maxBy { it.popularity }
        show {
            CompositionLocalProvider(LocalLook provides Look(1f)) {
                Box(Modifier.fillMaxSize().background(Slate.Surface).padding(horizontal = 18.dp)) {
                    EventDetail(e, catalog, onNavigate = {}, onStory = {}, onOpenUrl = {})
                }
            }
        }
        shot("phone-detail")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-port-xxhdpi")
    @Test fun phoneFilters() {
        val f = Filters(categories = setOf(Category.KUNST, Category.WETENSCHAP), regions = setOf(Region.EUROPA))
        show {
            CompositionLocalProvider(LocalLook provides Look(1f)) {
                Box(Modifier.fillMaxSize().background(Slate.Surface).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                    FilterPanel(f, {}, catalog.events, catalog.events.count(f::matches))
                }
            }
        }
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
        rule.onAllNodesWithText("WIST JE DAT", substring = true)[0].performClick()
        shot("tep-tijdlijn-thema")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletDetail() {
        val focus = Pieces.pick(catalog.events, 0, Random(5))!!.focus
        show { TijdlijnPiece(catalog, 0, prefs("t3"), {}, {}, random = Random(5)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText(focus.name)[0].performClick()
        shot("tep-tijdlijn-detail")
    }

    @Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
    @Test fun tabletFilters() {
        show { TijdlijnPiece(catalog, 0, prefs("t4"), {}, {}, random = Random(8)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText("Filters")[0].performClick()
        shot("tep-tijdlijn-filters")
    }
}
