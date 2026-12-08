package nl.constantdynamics.tep.sync.orbit

import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.hexToBytes
import nl.constantdynamics.tep.sync.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Orbit's pairing known-answer test (orbit/src/sync/pairing/kat.ts). */
class CpaceTest {
    private val sid = "000102030405060708090a0b0c0d0e0f".hexToBytes()
    private val prs = "QM3TZ".toByteArray()
    private val ya = "da3d23700a9e5699258aef94dc060dfda5ebb61f02a5ea77fad53f4ff0976d08".hexToBytes()
    private val yb = "d2316b454718c35362d83d69df6320f38578ed5984651435e2949762d900b80d".hexToBytes()

    @Test
    fun `generator, shares, ISK, tag and box match Orbit`() {
        val g = Cpace.generator(prs, sid)
        assertEquals("9282fbedc8b152c0276cddb4d94f20523dd428252167617bb3c4e8438eb07610", g.compress().toByteArray().toHex())
        val bigYa = Cpace.scalarMult(ya, g)
        val bigYb = Cpace.scalarMult(yb, g)
        assertEquals("BlplI2aSiCo0F7NEH90MH29JeH7ZOKQlgZZceo9UWBI", B64u.encode(bigYa))
        assertEquals("7PJK8BnzVRLK_a2S6p-58Z75r06LFa6ongRR9hbOXXo", B64u.encode(bigYb))
        val k = Cpace.scalarMultVfy(yb, bigYa)
        assertEquals("20d4e66546c1596d897199324f3afc31d41d42406fb3e51507753029f36e6e17", k.toHex())
        val isk = Cpace.isk(sid, k, bigYa, bigYb)
        assertEquals(
            "cd1aa569722eb3c6d2a271e9620f78f3eb9c45dc748d031cd443fd257d2fdbf60ec4fbdec5e385cb3a45999268df7e34cbac0a615c94a93b84043316466006a4",
            isk.toHex(),
        )
        assertEquals(
            "PRLsTsT4W_RaMV-vDYnvBv0ditsbFwgKn33Pyl3p22OGoq7AIrdYpZOReYB-fYj3UAloEeSqDfsOsZj_PMZILA",
            B64u.encode(Cpace.tagB(sid, isk, bigYb)),
        )
        val box = "1.AAECAwQFBgcICQoLdpvkU-Aoz6vZGzxfatA_A9ov-t0uUhfp82doEMJBEQfE6qSgZmx0Xy_pPYdLiQ8SmVTeY_sHTCEbsvZelYdni7nrZNyoLM8BKb7_3LCEXB9VDsdV-gAkpCtjlKte-YAKg_BwoEzvGD1iSqn-hCl3ikg4qwj9E7vT5WSAJx0"
        assertEquals(
            Cpace.BoxPayload("0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"),
            Cpace.openBox(isk, "K7P", box),
        )
        assertNull(Cpace.openBox(isk, "K7Q", box))
    }

    @Test(expected = Cpace.InvalidShare::class)
    fun `identity share is rejected`() {
        Cpace.scalarMultVfy(yb, ByteArray(32))
    }
}
