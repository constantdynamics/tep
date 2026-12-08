package nl.constantdynamics.tijdlijn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private val release = listOf(
        "tep-1.7.0.apk" to "u/tep",
        "tep-op-zak-1.2.0.apk" to "u/zak",
        "tijdlijn-1.1.0.apk" to "u/tijdlijn",
    )

    @Test fun picksTheTijdlijnApkWhenNewer() {
        val u = Updates.pick(release, "1.0.0")
        assertEquals("1.1.0", u?.version)
        assertEquals("u/tijdlijn", u?.url)
    }

    @Test fun nothingWhenCurrentOrOlder() {
        assertNull(Updates.pick(release, "1.1.0"))
        assertNull(Updates.pick(release, "1.2.0"))
    }

    @Test fun ignoresOtherApps() {
        assertNull(Updates.pick(listOf("tep-9.0.0.apk" to "x", "tep-op-zak-9.0.0.apk" to "y"), "1.0.0"))
    }

    @Test fun debugSuffixIsIgnored() {
        assertFalse(Updates.newer("1.0.0", "1.0.0-debug"))
        assertTrue(Updates.newer("1.0.1", "1.0.0-debug"))
    }
}
