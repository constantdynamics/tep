package nl.constantdynamics.tep.sync.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The same test values as Power Booster's PbLanTest (worked out with an independent implementation). */
class PbLanTest {
    private val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    private val iv = ByteArray(12) { it.toByte() }

    @Test
    fun `known values shared with Power Booster`() {
        val k = PbLan.keys(master)
        assertEquals("MqJFgyuhV13R", k.room)
        assertEquals(
            "1.AAECAwQFBgcICQoLlbYgcaW1EmN2UrAVVvsQrQ4Y2a_clfz9t5DIr1UyJD98kwuFfFN8IJhSr3rDC91aZYxxwR2aOA",
            PbLan.seal(k, "req", 7, """{"sentAt":1765185000000,"acked":["a1"]}""", iv),
        )
        assertEquals(
            """{"actions":[{"id":"a2","type":"done","momentId":"coffee-1","date":"2026-12-08"}]}""",
            PbLan.open(k, "res", 7, "1.AAECAwQFBgcICQoLlbYyd7-oPHknSrt5G-xI8RkSy_7eh-Dz4YjboRJsJGFI3w-Wcixsz0cqDMlo72h1Qxpw2JFicZQ22ukhboUmqSX1WSvNEu-aWOeW5HalGqVRYjwNJr8EAJOLeWKdBBtiUQ"),
        )
    }

    @Test
    fun `a blob only opens for its own direction, number and key`() {
        val k = PbLan.keys(master)
        val blob = PbLan.seal(k, "req", 7, "hallo")
        assertEquals("hallo", PbLan.open(k, "req", 7, blob))
        assertNull(PbLan.open(k, "res", 7, blob))
        assertNull(PbLan.open(k, "req", 8, blob))
        assertNull(PbLan.open(PbLan.keys(PbLan.newMaster()), "req", 7, blob))
    }
}
