package nl.constantdynamics.tep.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * The two end-to-end encrypted sync protocols Tep speaks. They share the document codec and differ only in
 * the HKDF salt (also the AAD prefix), the blob limit and the server function prefix:
 * - [ORBIT]: Orbit's PROTOCOL v2 (schema orbit2), see orbit/src/sync/codec.ts.
 * - [APPSYNC]: tep/docs/PROTOCOL.md (schema appsync) for HabitRacer, HabitBattle and Daily Happy Drawing.
 */
enum class Protocol(val salt: String, val maxBlob: Int, val rpcPrefix: String) {
    ORBIT("orbit2/v1", 65_536, "orbit2_"),
    APPSYNC("appsync/v1", 262_144, "appsync_"),
    /** Power Booster: no server; the phone talks to Tep directly in the home network (sync/lan/, docs/PROTOCOL.md §8). */
    LAN("powerbooster/lan/v1", 0, ""),
}

/** Keys derived from the master M (32 bytes). Only [auth] ever leaves the device. */
class SpaceKeys(val protocol: Protocol, val auth: String, internal val enc: ByteArray, internal val name: ByteArray) {
    companion object {
        fun derive(protocol: Protocol, master: String): SpaceKeys {
            val m = B64u.decode(master, 32) ?: throw IllegalArgumentException("invalid master")
            val salt = protocol.salt.toByteArray()
            fun bits(label: String) = Crypto.hkdfSha256(m, salt, label.toByteArray(), 32)
            return SpaceKeys(protocol, B64u.encode(bits("auth")), bits("data"), bits("name"))
        }
    }
}

data class WireDoc(val k: String, val updatedAt: String, val blob: String)

sealed interface Opened {
    data class Ok(val coll: String, val doc: JsonObject) : Opened
    data class Fail(val why: String) : Opened
}

object DocCodec {
    private val TS_RE = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$""")
    private val BLOB_RE = Regex("""^1\.[A-Za-z0-9_-]+$""")
    private val PREFIX_RE = Regex("""^(\d+)\.""")
    val COLL_RE = Regex("""^[a-z][A-Za-z0-9]{0,39}$""")
    private val json = Json { encodeDefaults = true }

    private val ISO: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT

    fun isCanonicalTs(s: String?): Boolean {
        if (s == null || !TS_RE.matches(s) || s.startsWith("0000")) return false
        return try {
            formatTs(Instant.parse(s)) == s
        } catch (e: Exception) {
            false
        }
    }

    /** Exactly what JavaScript's toISOString() gives (always 3 fraction digits). */
    fun formatTs(i: Instant): String {
        val t = i.truncatedTo(ChronoUnit.MILLIS)
        val s = ISO.format(t)
        // ISO_INSTANT drops a zero fraction ("…:00Z") and keeps 3 or more digits otherwise.
        return if (s.length == 20) s.dropLast(1) + ".000Z" else s
    }

    /** A canonical timestamp >= now and strictly after [prev]. */
    fun stamp(prev: String? = null, now: Instant = Instant.now()): String {
        var t = now.truncatedTo(ChronoUnit.MILLIS)
        if (prev != null && isCanonicalTs(prev)) {
            val after = Instant.parse(prev).plusMillis(1)
            if (after.isAfter(t)) t = after
        }
        return formatTs(t)
    }

    fun opaqueKey(keys: SpaceKeys, coll: String, id: String): String =
        B64u.encode(Crypto.hmacSha256(keys.name, "$coll\u0000$id".toByteArray())).substring(0, 32)

    fun aad(keys: SpaceKeys, k: String, updatedAt: String) = "${keys.protocol.salt}|1|$k|$updatedAt"

    /** Encrypt one doc ({"c": coll, "d": doc}). [iv] is for known-answer tests only. */
    fun seal(keys: SpaceKeys, coll: String, doc: JsonObject, iv: ByteArray? = null): WireDoc {
        require(COLL_RE.matches(coll)) { "invalid collection" }
        val id = doc["id"]?.jsonPrimitive?.contentOrNull
        require(!id.isNullOrEmpty() && id.length <= 200) { "invalid id" }
        val updatedAt = doc["updatedAt"]?.jsonPrimitive?.contentOrNull
        require(isCanonicalTs(updatedAt)) { "non-canonical updatedAt" }
        val k = opaqueKey(keys, coll, id!!)
        val nonce = iv ?: Rand.bytes(12)
        val payload = buildJsonObject {
            put("c", JsonPrimitive(coll))
            put("d", doc)
        }
        val plain = json.encodeToString(JsonObject.serializer(), payload).toByteArray()
        val ct = Crypto.aesGcmEncrypt(keys.enc, nonce, plain, aad(keys, k, updatedAt!!).toByteArray())
        val blob = "1." + B64u.encode(nonce + ct)
        require(blob.length <= keys.protocol.maxBlob) { "document too large" }
        return WireDoc(k, updatedAt, blob)
    }

    /** Decrypt one pulled doc. Never throws. */
    fun open(keys: SpaceKeys, w: WireDoc): Opened {
        try {
            val prefix = PREFIX_RE.find(w.blob)
            if (prefix != null && prefix.groupValues[1].toInt() > 1) return Opened.Fail("newer-format")
            if (!BLOB_RE.matches(w.blob)) return Opened.Fail("bad-format")
            val raw = B64u.decode(w.blob.substring(2)) ?: return Opened.Fail("bad-format")
            if (raw.size < 12 + 16) return Opened.Fail("bad-format")
            val plain = Crypto.aesGcmDecrypt(keys.enc, raw.copyOfRange(0, 12), raw.copyOfRange(12, raw.size), aad(keys, w.k, w.updatedAt).toByteArray())
                ?: return Opened.Fail("tag")
            val parsed = json.parseToJsonElement(plain.toString(Charsets.UTF_8)) as? JsonObject ?: return Opened.Fail("shape")
            val c = (parsed["c"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Opened.Fail("shape")
            val d = parsed["d"] as? JsonObject ?: return Opened.Fail("shape")
            if (!COLL_RE.matches(c)) return Opened.Fail("shape")
            val id = (d["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val upd = (d["updatedAt"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (id.isNullOrEmpty() || upd != w.updatedAt) return Opened.Fail("shape")
            return Opened.Ok(c, d)
        } catch (e: Exception) {
            return Opened.Fail("shape")
        }
    }

    fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject
    fun stringify(o: JsonObject): String = json.encodeToString(JsonObject.serializer(), o)
}
