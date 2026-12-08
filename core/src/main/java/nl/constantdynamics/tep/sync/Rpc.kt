package nl.constantdynamics.tep.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Errors the sync layer distinguishes (SQLSTATE contract of both servers). */
class SyncException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { NETWORK, AUTH, RATE, TOO_LARGE, SERVER }
}

data class PulledDoc(val wire: WireDoc, val rev: Long)
data class PullPage(val docs: List<PulledDoc>, val rev: Long, val more: Boolean)

/** PostgREST RPC transport (HttpURLConnection; no extra dependencies). The anon key is public by design. */
open class Rpc(
    private val baseUrl: String = SUPABASE_URL,
    private val anonKey: String = SUPABASE_ANON_KEY,
) {
    companion object {
        const val SUPABASE_URL = "https://wmdopfocqufsquzvemka.supabase.co"
        const val SUPABASE_ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6IndtZG9wZm9jcXVmc3F1enZlbWthIiwicm9sZSI6ImFub24iLCJpYXQiOjE3Nzg4NTQ0NDcsImV4cCI6MjA5NDQzMDQ0N30.-NlpzYaBBQajFcwEQODxMj2vkUYOqWoFX4AkMng9_30"
    }

    open suspend fun call(fn: String, args: JsonObject): JsonElement = withContext(Dispatchers.IO) {
        val conn = try {
            (URL("$baseUrl/rest/v1/rpc/$fn").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $anonKey")
                setRequestProperty("Content-Type", "application/json")
            }
        } catch (e: IOException) {
            throw SyncException(SyncException.Kind.NETWORK, "Geen verbinding")
        }
        try {
            conn.outputStream.use { it.write(Json.encodeToString(JsonObject.serializer(), args).toByteArray()) }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val body = try {
                if (text.isBlank()) JsonNull else Json.parseToJsonElement(text)
            } catch (e: Exception) {
                JsonNull
            }
            if (status in 200..299) return@withContext body
            val code = (body as? JsonObject)?.get("code")?.jsonPrimitive?.contentOrNull
            throw when {
                code == "28000" -> SyncException(SyncException.Kind.AUTH, "Deze koppeling werkt niet meer")
                code == "OR429" || status == 429 -> SyncException(SyncException.Kind.RATE, "Even te druk")
                code == "OR413" -> SyncException(SyncException.Kind.TOO_LARGE, "Te groot")
                status >= 500 -> SyncException(SyncException.Kind.NETWORK, "Server niet bereikbaar")
                else -> SyncException(SyncException.Kind.SERVER, "Serverfout (${code ?: status})")
            }
        } catch (e: IOException) {
            throw SyncException(SyncException.Kind.NETWORK, "Geen verbinding")
        } finally {
            conn.disconnect()
        }
    }

    // ---- spaces (appsync; only an app makes one, Tep op zak for Tep's own space) ----

    /** Makes a space for [app] with the auth derived from a fresh master key; returns its id. */
    suspend fun createSpace(auth: String, app: String): String {
        val res = call("appsync_create_space", args("p_auth" to auth, "p_app" to app)).jsonObject
        return res.str("space") ?: throw SyncException(SyncException.Kind.SERVER, "Serverfout (geen ruimte)")
    }

    /** Wipes the cloud copy of a space (everything in it, for every device). */
    suspend fun deleteSpace(space: String, auth: String) {
        call("appsync_delete_space", args("p_space" to space, "p_auth" to auth))
    }

    // ---- documents (both protocols) ----

    suspend fun check(p: Protocol, space: String, auth: String): JsonObject =
        call("${p.rpcPrefix}check", args("p_space" to space, "p_auth" to auth)).jsonObject

    suspend fun push(p: Protocol, space: String, auth: String, docs: List<WireDoc>): List<String> {
        val arr = buildJsonArray {
            docs.forEach { d ->
                add(buildJsonObject {
                    put("k", JsonPrimitive(d.k))
                    put("updated_at", JsonPrimitive(d.updatedAt))
                    put("blob", JsonPrimitive(d.blob))
                })
            }
        }
        val res = call("${p.rpcPrefix}push", buildJsonObject {
            put("p_space", JsonPrimitive(space))
            put("p_auth", JsonPrimitive(auth))
            put("p_docs", arr)
        }).jsonObject
        return res["results"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
    }

    suspend fun pull(p: Protocol, space: String, auth: String, since: Long, limit: Int = 500): PullPage {
        val res = call("${p.rpcPrefix}pull", buildJsonObject {
            put("p_space", JsonPrimitive(space))
            put("p_auth", JsonPrimitive(auth))
            put("p_since", JsonPrimitive(since))
            put("p_limit", JsonPrimitive(limit))
        }).jsonObject
        val docs = (res["docs"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val k = o["k"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val u = o["updated_at"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val b = o["blob"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            PulledDoc(WireDoc(k, u, b), o["rev"]?.jsonPrimitive?.longOrNull ?: 0)
        }
        return PullPage(docs, res["rev"]?.jsonPrimitive?.longOrNull ?: since, res["more"]?.jsonPrimitive?.booleanOrNull ?: false)
    }

    // ---- Orbit pairing relay (Tep is responder B) ----

    data class Peek(val state: String, val nonce: String?, val msgA: String?, val expiresIn: Int?)
    data class PairState(val state: String, val box: String?, val expiresIn: Int?)

    suspend fun orbitPairPeek(lookup: String): Peek {
        val o = call("orbit2_pair_peek", args("p_lookup" to lookup)).jsonObject
        return Peek(o.str("state") ?: "gone", o.str("nonce"), o.str("msg_a"), o["expires_in"]?.jsonPrimitive?.intOrNull)
    }

    suspend fun orbitPairJoin(lookup: String, nonce: String, msgB: String, tagB: String): PairState {
        val o = call("orbit2_pair_join", args("p_lookup" to lookup, "p_nonce" to nonce, "p_msg_b" to msgB, "p_tag_b" to tagB)).jsonObject
        return PairState(o.str("state") ?: "gone", null, o["expires_in"]?.jsonPrimitive?.intOrNull)
    }

    suspend fun orbitPairFetch(lookup: String, msgB: String): PairState {
        val o = call("orbit2_pair_fetch", args("p_lookup" to lookup, "p_msg_b" to msgB)).jsonObject
        return PairState(o.str("state") ?: "gone", o.str("box"), o["expires_in"]?.jsonPrimitive?.intOrNull)
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun args(vararg kv: Pair<String, String>) = buildJsonObject { kv.forEach { (k, v) -> put(k, JsonPrimitive(v)) } }
}
