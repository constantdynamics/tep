package nl.constantdynamics.tep.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import nl.constantdynamics.tep.ui.screens.FilmFrames
import nl.constantdynamics.tep.ui.screens.loadPbFilm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PbFilmTest {
    @Test
    fun `a Power Booster film moves on by itself, without a backdrop`() {
        // A film as Tep keeps it, drawn the way the screens draw it: each time a picture is due, the next one shows.
        val file = File.createTempFile("film", ".webp")
        try {
            javaClass.getResourceAsStream("/pbfilm/spreidsprongen.webp")!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            val frames = FilmFrames(loadPbFilm(file)!!)
            assertTrue(frames.moves)
            assertEquals(480 to 540, frames.width to frames.height)
            frames.start()
            val first = frames.render().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            assertEquals("no backdrop", 0, Color.alpha(first.getPixel(5, 5)))
            assertEquals("the figure is drawn", 0xFF, Color.alpha(first.getPixel(240, 200)))
            assertTrue("the film says when its next picture is due", frames.due > SystemClock.uptimeMillis())
            Thread.sleep(300) // six pictures at 20 a second
            assertFalse("a later picture differs from the first", first.sameAs(frames.render().asAndroidBitmap()))
            frames.stop()
        } finally {
            file.delete()
        }
    }
}
