package nl.constantdynamics.ffeerder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private val release = listOf(
        "tep-1.10.0.apk" to "u/tep",
        "tep-op-zak-1.2.2.apk" to "u/zak",
        "historoads-1.2.0.apk" to "u/historoads",
        "tijdlijn-1.2.0.apk" to "u/tijdlijn",
        "memorytrimmert-1.3.0.apk" to "u/mem",
        "ffeerder-1.1.0.apk" to "u/ffeerder",
    )

    @Test fun picksTheFfeerderApkWhenNewer() {
        val u = Updates.pick(release, "1.0.0")
        assertEquals("1.1.0", u?.version)
        assertEquals("u/ffeerder", u?.url)
    }

    @Test fun nothingWhenCurrentOrOlder() {
        assertNull(Updates.pick(release, "1.1.0"))
        assertNull(Updates.pick(release, "1.1.0-debug"))
        assertNull(Updates.pick(release, "2.0.0"))
    }

    @Test fun ignoresOtherApps() {
        assertNull(Updates.pick(release.filterNot { it.first.startsWith("ffeerder") }, "0.1.0"))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(Updates.newer("1.10.0", "1.9.9"))
        assertFalse(Updates.newer("1.0.0", "1.0.0"))
    }
}
