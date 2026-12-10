package nl.constantdynamics.tep.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun `version compare`() {
        assertTrue(Updates.newer("1.0.1", "1.0.0"))
        assertTrue(Updates.newer("1.10.0", "1.9.3"))
        assertTrue(Updates.newer("1.10.0", "1.9.0"))
        assertFalse(Updates.newer("1.9.0", "1.10.0"))
        assertFalse(Updates.newer("1.0.0", "1.0.0"))
        assertFalse(Updates.newer("0.9", "1.0.0"))
    }

    @Test
    fun `the tablet takes its own APK, never the phone app's`() {
        assertEquals("tep-1.4.0.apk", Updates.pickApk(listOf("tep-op-zak-1.0.0.apk", "tep-1.4.0.apk"), "1.4.0"))
        assertEquals("tep-1.4.0.apk", Updates.pickApk(listOf("tep-1.4.0.apk", "tep-op-zak-1.0.0.apk"), "1.4.0"))
        assertEquals("tep-1.3.9.apk", Updates.pickApk(listOf("tep-op-zak-1.0.0.apk", "tep-1.3.9.apk"), "1.4.0"))
        assertNull(Updates.pickApk(listOf("tep-op-zak-1.0.0.apk", "notes.txt"), "1.4.0"))
        assertEquals("tep-1.7.0.apk", Updates.pickApk(listOf("tijdlijn-1.0.0.apk", "tep-op-zak-1.2.0.apk", "tep-1.7.0.apk"), "1.7.0"))
        assertNull(Updates.pickApk(listOf("tijdlijn-1.0.0.apk", "tep-op-zak-1.2.0.apk"), "1.7.0"))
        assertEquals("tep-1.9.0.apk", Updates.pickApk(listOf("historoads-1.2.0.apk", "tep-1.9.0.apk", "tijdlijn-1.2.0.apk"), "1.9.0"))
        assertNull(Updates.pickApk(listOf("historoads-1.2.0.apk", "tijdlijn-1.2.0.apk", "tep-op-zak-1.2.1.apk"), "1.9.0"))
        assertEquals("tep-1.10.0.apk", Updates.pickApk(listOf("memorytrimmert-1.0.0.apk", "tep-1.10.0.apk"), "1.10.0"))
        assertNull(Updates.pickApk(listOf("memorytrimmert-1.0.0.apk", "historoads-1.2.0.apk", "tep-op-zak-1.2.2.apk"), "1.10.0"))
        assertEquals(
            "tep-1.11.0.apk",
            Updates.pickApk(listOf("historoads-1.2.0.apk", "memorytrimmert-1.0.0.apk", "tep-op-zak-1.2.2.apk", "tep-1.11.0.apk", "tijdlijn-1.2.0.apk"), "1.11.0"),
        )
    }
}
