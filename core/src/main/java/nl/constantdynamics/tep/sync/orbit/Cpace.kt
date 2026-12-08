package nl.constantdynamics.tep.sync.orbit

import cafe.cryptography.curve25519.CompressedRistretto
import cafe.cryptography.curve25519.RistrettoElement
import cafe.cryptography.curve25519.Scalar
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.Crypto
import nl.constantdynamics.tep.sync.Rand
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull

/**
 * CPace as Orbit uses it for code pairing (orbit/src/sync/pairing/cpace.ts, PROTOCOL v2 §6.2):
 * draft-irtf-cfrg-cpace, suite CPACE-RISTR255-SHA512, initiator-responder transcript, DSI "CPaceRistretto255",
 * CI "orbit2/pair/v1", PRS = ASCII of code symbols 4–8, sid = A's 16-byte nonce, ADa "A", ADb "B".
 * Tep is always the responder B (the device that types or scans the code).
 * Verified against Orbit's known-answer vectors in CpaceTest.
 */
object Cpace {
    val DSI = "CPaceRistretto255".toByteArray()
    val DSI_ISK = "CPaceRistretto255_ISK".toByteArray()
    val CI = "orbit2/pair/v1".toByteArray()
    val AD_A = "A".toByteArray()
    val AD_B = "B".toByteArray()
    private const val S_IN_BYTES = 128

    class InvalidShare : Exception("CPace: invalid share")

    fun prependLen(data: ByteArray): ByteArray {
        val prefix = ArrayList<Byte>()
        var n = data.size
        do {
            val low = n and 0x7f
            n = n ushr 7
            prefix.add((if (n > 0) low or 0x80 else low).toByte())
        } while (n > 0)
        return prefix.toByteArray() + data
    }

    fun lvCat(vararg parts: ByteArray): ByteArray = parts.fold(ByteArray(0)) { acc, p -> acc + prependLen(p) }

    fun generatorString(prs: ByteArray, sid: ByteArray): ByteArray {
        val lenZpad = maxOf(0, S_IN_BYTES - 1 - prependLen(prs).size - prependLen(DSI).size)
        return lvCat(DSI, prs, ByteArray(lenZpad), CI, sid)
    }

    /** RFC 9496 element derivation ("from uniform bytes") of SHA-512(generator_string). Secret: never log. */
    fun generator(prs: ByteArray, sid: ByteArray): RistrettoElement =
        RistrettoElement.fromUniformBytes(Crypto.sha512(generatorString(prs, sid)))

    /** 32 random bytes with the bits above 252 cleared, little endian; never zero. */
    fun sampleScalar(): ByteArray {
        while (true) {
            val b = Rand.bytes(32)
            b[31] = (b[31].toInt() and 0x0f).toByte()
            if (b.any { it.toInt() != 0 }) return b
        }
    }

    fun scalarMult(y: ByteArray, g: RistrettoElement): ByteArray = g.multiply(Scalar.fromBytesModOrder(y)).compress().toByteArray()

    /** K = y·X, aborting on an invalid encoding or the identity. */
    fun scalarMultVfy(y: ByteArray, x: ByteArray): ByteArray {
        val p = try {
            CompressedRistretto(x).decompress()
        } catch (e: Exception) {
            throw InvalidShare()
        }
        val k = p.multiply(Scalar.fromBytesModOrder(y)).compress().toByteArray()
        if (k.all { it.toInt() == 0 }) throw InvalidShare()
        return k
    }

    fun isk(sid: ByteArray, k: ByteArray, ya: ByteArray, yb: ByteArray): ByteArray =
        Crypto.sha512(lvCat(DSI_ISK, sid, k) + lvCat(ya, AD_A) + lvCat(yb, AD_B))

    fun macKey(sid: ByteArray, isk: ByteArray): ByteArray = Crypto.sha512("CPaceMac".toByteArray() + sid + isk)

    /** tag_b = HMAC-SHA-512(mac_key, lv_cat(Yb, "B")). */
    fun tagB(sid: ByteArray, isk: ByteArray, yb: ByteArray): ByteArray = Crypto.hmacSha512(macKey(sid, isk), lvCat(yb, AD_B))

    private fun boxKey(isk: ByteArray) = Crypto.hkdfSha256(isk, CI, "box".toByteArray(), 32)
    private fun boxAad(lookup: String) = "orbit2/pair/v1|box|$lookup".toByteArray()

    data class BoxPayload(val space: String, val master: String)

    private val SPACE_RE = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    /** Open A's box {v:1, space, master}; null for anything else. */
    fun openBox(isk: ByteArray, lookup: String, box: String): BoxPayload? {
        if (box.length > 512 || !Regex("^1\\.[A-Za-z0-9_-]+$").matches(box)) return null
        val raw = B64u.decode(box.substring(2)) ?: return null
        if (raw.size < 28) return null
        val plain = Crypto.aesGcmDecrypt(boxKey(isk), raw.copyOfRange(0, 12), raw.copyOfRange(12, raw.size), boxAad(lookup)) ?: return null
        return try {
            val o = Json.parseToJsonElement(plain.toString(Charsets.UTF_8)) as? JsonObject ?: return null
            val v = (o["v"] as? JsonPrimitive)?.intOrNull
            val space = (o["space"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val master = (o["master"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (v != 1 || space == null || !SPACE_RE.matches(space) || master == null || B64u.decode(master, 32) == null) null
            else BoxPayload(space, master)
        } catch (e: Exception) {
            null
        } finally {
            plain.fill(0)
        }
    }

    /** For tests: what A does (Tep never plays A). */
    fun sealBoxForTest(isk: ByteArray, lookup: String, space: String, master: String, iv: ByteArray): String {
        val plain = """{"v":1,"space":"$space","master":"$master"}""".toByteArray()
        return "1." + B64u.encode(iv + Crypto.aesGcmEncrypt(boxKey(isk), iv, plain, boxAad(lookup)))
    }
}
