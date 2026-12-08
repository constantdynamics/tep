package nl.constantdynamics.tep.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun `version compare`() {
        assertTrue(Updates.newer("1.0.1", "1.0.0"))
        assertTrue(Updates.newer("1.10.0", "1.9.3"))
        assertFalse(Updates.newer("1.0.0", "1.0.0"))
        assertFalse(Updates.newer("0.9", "1.0.0"))
    }
}
