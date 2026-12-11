package nl.constantdynamics.tep.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.flow.flowOf
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.data.TepState
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.ui.Dashboard
import nl.constantdynamics.tep.ui.DashboardActions
import nl.constantdynamics.tep.ui.TepTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

/**
 * Pictures of the dashboard on the Tab P11 (2000 × 1200), to look at (not compared). Run with
 * `./gradlew :app:testDebugUnitTest -Pshots`; they land in app/build/shots.
 *
 * The demo has a Power Booster moment at hand ("Schouders los", in three minutes): on any other screen it is the
 * banner top left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-hdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(3000)
        shotNow(name)
    }

    /** As it is now, without letting the clock run first. */
    private fun shotNow(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("tep.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The demo dashboard, opened on [screen]. HistoRoads is off (it would load its events), and so are the moments
     * of the other apps: the demo's surprise check would jump to the front.
     */
    private fun dashboard(screen: Screen) {
        val settings = TepSettings(demo = true, pixelShift = false, momentsOn = setOf(SourceId.POWERBOOSTER.id))
            .withWeight(Screen.TIJDLIJN.weightKey, 0)
        val actions = DashboardActions(
            completeTask = {}, answerBattle = { _, _ -> }, pbAction = { _, _, _, _ -> }, pbUndo = {},
            imageFile = { null }, photoFile = { null }, openSettings = {}, openUpdate = {}, show = flowOf(screen),
        )
        rule.mainClock.autoAdvance = false
        rule.setContent { TepTheme { Dashboard(TepState(settings = settings), LocalDateTime.now(), null, null, actions) } }
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.mainClock.advanceTimeBy(1500)
    }

    @Test fun banner() {
        dashboard(Screen.ORBIT_NOW)
        shot("pb-1-banner")
        tap("Schouders los")
        shot("pb-2-banner-open")
        tap("Andere optie")
        shot("pb-3-banner-andere-optie")
        tap("Terug")
        tap("Later")
        shot("pb-4-banner-later")
        tap("Terug")
        tap("Gedaan")
        shot("pb-5-banner-ongedaan")
    }

    @Test fun bannerOnOtherScreens() {
        dashboard(Screen.BATTLE)
        shot("pb-6-banner-battle")
    }

    @Test fun noBannerOnItsOwnScreen() {
        dashboard(Screen.POWERBOOSTER)
        shot("pb-7-powerbooster-zonder-banner")
    }

    /** Gedaan on the Power Booster screen: a tick for two seconds, then the next screen with the undo top left. */
    @Test fun doneMovesOn() {
        dashboard(Screen.POWERBOOSTER)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(3000)
        rule.onNodeWithText("Gedaan").performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Afgevinkt").assertExists()
        shotNow("pb-8-gedaan-vinkje")
        rule.mainClock.advanceTimeBy(1500)
        shot("pb-9-volgende-scherm-ongedaan")
        rule.onNodeWithText("Ongedaan maken").assertExists()
    }
}
