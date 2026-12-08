package nl.constantdynamics.tep.sync

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CodecTest {
    private val master = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    private val iv = ByteArray(12) { it.toByte() }

    @Test
    fun `appsync known-answer values (PROTOCOL md section 7)`() {
        val keys = SpaceKeys.derive(Protocol.APPSYNC, master)
        assertEquals("yJHoijrBa6_h7tTv2fJqaL-Wwl5WFyuU-4wLaiXAWVs", keys.auth)
        assertEquals("2oUdDqqvYPF-uV96KrLiCdWaIATsdoXa", DocCodec.opaqueKey(keys, "habits", "h1"))
        val doc = buildJsonObject {
            put("id", JsonPrimitive("h1"))
            put("updatedAt", JsonPrimitive("2026-12-08T09:30:00.000Z"))
            put("deletedAt", JsonNull)
            put("name", JsonPrimitive("Hardlopen"))
        }
        val wire = DocCodec.seal(keys, "habits", doc, iv)
        assertEquals(
            "1.AAECAwQFBgcICQoLpNQhM5d3QAVFax68YBYS1lRMW2fovcIrqmD3CMLvNgnACHgf449ypjhVZlUZ6GiFfa2DyYCm0sSOrMGHbWgPrpXNktQ5eh0ogOHo5rQ28qdiceHfQ4WdXfy9nIAV4a3mUUq9659FvIe7hbnG6npLcyWDvxSzBk-OeQ",
            wire.blob,
        )
        val opened = DocCodec.open(keys, wire) as Opened.Ok
        assertEquals("habits", opened.coll)
        assertEquals(doc, opened.doc)
        assertEquals(Opened.Fail("tag"), DocCodec.open(keys, wire.copy(updatedAt = "2026-12-08T09:30:00.001Z")))
    }

    @Test
    fun `orbit known-answer values (orbit src sync kat ts)`() {
        val keys = SpaceKeys.derive(Protocol.ORBIT, master)
        assertEquals("n6MR4hGZpSsZGJ1wjrW4QxRMg8wi1YFftC6xnlLwp8A", keys.auth)
        assertEquals("WFBB7ssCAUtjCMz3zvXvFSxUNe4pLQRy", DocCodec.opaqueKey(keys, "tasks", "t-1"))
        val blob = "1.AAECAwQFBgcICQoL4gGrpi4ZRny4UUs7J1SXfTaFHIHLRq-Mt9q29o60z3oOVQ4lbpTDkdLiuKY7kiMQOBD5RIoKrGKVGIK9hgESt5oftMtEFIHWE9L_8-m5cbcHWrFO0ZmdMVMFZ2oHOQQg2HtrLz3Ojr3yI4DWuyfRZGEJJJXWktCaXyOsvGJZUuYloIhs-ANIcERWRu0zAzallyWTYkBkqoqkxha4QSULIY6C-9r4kIxicgaPJmZdxFeRRxuOnvPzWGNlCvSnbhSFB8vZBiXjwCP7tyMHbE2n2qoUFjFzY_1Q272fG_jF4nGf4WGnI1a1JFNsgog0eb40iVcHLHDX83P1cOwK_NgocV-tNoks94me3kM9mWvx2XgoOjkPHgIqe32sIEucIjV_MyCR2TX9UcsSz8ap0iZe8XLWkckGx9S-8VKs_91G4aR_Df-v6ElO2AP82sZwjvJcNI6Jbn4xxjtqBYMXww"
        val opened = DocCodec.open(keys, WireDoc("WFBB7ssCAUtjCMz3zvXvFSxUNe4pLQRy", "2026-12-04T09:30:00.250Z", blob)) as Opened.Ok
        assertEquals("tasks", opened.coll)
        assertEquals("Taak één: crème brûlée", opened.doc["title"]!!.jsonPrimitive.content)
        // Re-sealing the parsed doc with the same IV reproduces Orbit's blob byte for byte (same JSON order).
        assertEquals(blob, DocCodec.seal(keys, "tasks", opened.doc, iv).blob)
    }

    @Test
    fun `base64url is strict`() {
        assertEquals(2, B64u.decode("AAE", 2)!!.size)
        assertNull(B64u.decode("AAF"))
        assertNull(B64u.decode("AA=="))
        assertEquals("__4", B64u.encode(byteArrayOf(-1, -2)))
    }

    @Test
    fun `timestamps are canonical and monotonic`() {
        assertEquals("2026-12-08T09:30:00.000Z", DocCodec.formatTs(Instant.parse("2026-12-08T09:30:00Z")))
        assertEquals("2026-12-08T09:30:00.120Z", DocCodec.formatTs(Instant.parse("2026-12-08T09:30:00.12Z")))
        assertTrue(DocCodec.isCanonicalTs("2026-12-08T09:30:00.000Z"))
        val later = DocCodec.stamp("2999-01-01T00:00:00.000Z")
        assertEquals("2999-01-01T00:00:00.001Z", later)
    }
}
