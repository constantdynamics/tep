package nl.constantdynamics.tep.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PbFilmsTest {
    private val ok = "https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/rups.webp"

    @Test
    fun `only a WebP in a Power Booster release is fetched`() {
        assertTrue(PbFilms.allowed(ok))
        assertTrue(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-2/kin-intrekken.webp"))
        assertFalse(PbFilms.allowed(null))
        assertFalse(PbFilms.allowed("http://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/rups.webp"))
        assertFalse(PbFilms.allowed("https://github.com/someone/else/releases/download/x/rups.webp"))
        assertFalse(PbFilms.allowed("https://example.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/rups.webp"))
        assertFalse(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/rups.apk"))
        assertFalse(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/../../x/rups.webp"))
        assertFalse(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/rups.webp"))
        assertFalse(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/a/b/rups.webp"))
        assertFalse(PbFilms.allowed("https://github.com/constantdynamics/powerbooster/releases/download/oefenfilms-1/r?u=s.webp"))
    }

    @Test
    fun `a film is kept under a name from its address, so a new release is fetched anew`() {
        val name = PbFilms.name(ok)
        assertEquals(name, PbFilms.name(ok))
        assertTrue(name.matches(Regex("[0-9a-f]{32}\\.webp")))
        assertNotEquals(name, PbFilms.name(ok.replace("oefenfilms-1", "oefenfilms-2")))
    }

    @Test
    fun `only a real WebP is kept`() {
        val f = File.createTempFile("film", ".part")
        try {
            f.writeBytes("RIFF".toByteArray() + byteArrayOf(4, 0, 0, 0) + "WEBPVP8X".toByteArray())
            assertTrue(PbFilms.isWebp(f))
            f.writeBytes("<html>Not Found</html>".toByteArray())
            assertFalse(PbFilms.isWebp(f))
        } finally {
            f.delete()
        }
    }
}
