package nl.constantdynamics.tep.feedback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import nl.constantdynamics.tep.sync.B64u
import nl.constantdynamics.tep.sync.Rand
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.SyncException
import nl.constantdynamics.tep.sync.toHex
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64

/**
 * The Claude routine that "Stuur naar Claude" wakes (PROTOCOL.md §8). The owner makes a scheduled task with an API
 * trigger in Claude Code and pastes its URL (or only its id, `trig_…`) and token in Tep op zak; both devices get it
 * through the encrypted Tep space.
 */
@Serializable
data class Routine(val url: String, val token: String) {
    val valid get() = fireUrl(url) != null && token.isNotBlank()

    companion object {
        private val ID = Regex("^trig_[A-Za-z0-9]{6,64}$")
        private val URL_RE = Regex("^https://api\\.anthropic\\.com/v1/claude_code/routines/(trig_[A-Za-z0-9]{6,64})/fire$")

        /** The fire URL for what the owner pasted: the full URL or the bare id. Null when it is neither. */
        fun fireUrl(input: String): String? {
            val s = input.trim()
            if (ID.matches(s)) return "https://api.anthropic.com/v1/claude_code/routines/$s/fire"
            return if (URL_RE.matches(s)) s else null
        }
    }
}

class FeedbackException(message: String, val retry: Boolean) : Exception(message)

class FeedbackClient(private val rpc: Rpc = Rpc()) {
    data class Sent(val id: String, val token: String)

    /** Puts the picture with its circles in the inbox. Returns the item id and the read token for Claude. */
    suspend fun submit(space: String, auth: String, source: String, screen: String?, jpeg: ByteArray, marks: JsonObject): Sent {
        val token = B64u.encode(Rand.bytes(32))
        val hash = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)).toHex()
        val res = try {
            rpc.call("tep_feedback_submit", buildJsonObject {
                put("p_space", space)
                put("p_auth", auth)
                put("p_read_hash", hash)
                put("p_source", source)
                put("p_screen", screen)
                put("p_mime", "image/jpeg")
                put("p_image", Base64.getEncoder().encodeToString(jpeg))
                put("p_marks", marks)
            }).jsonObject
        } catch (e: SyncException) {
            throw FeedbackException(
                when (e.kind) {
                    SyncException.Kind.AUTH -> "Koppel Tep op zak opnieuw: deze koppeling werkt niet meer."
                    SyncException.Kind.RATE -> "Even te druk: probeer het later nog eens."
                    SyncException.Kind.TOO_LARGE -> "Het plaatje is te groot."
                    else -> e.message ?: "Versturen mislukt"
                },
                retry = e.kind == SyncException.Kind.NETWORK || e.kind == SyncException.Kind.RATE,
            )
        }
        val id = (res["id"] as? JsonPrimitive)?.content ?: throw FeedbackException("Versturen mislukt", true)
        return Sent(id, token)
    }

    /** Wakes the routine with [text]. */
    suspend fun fire(routine: Routine, text: String): Unit = withContext(Dispatchers.IO) {
        val url = Routine.fireUrl(routine.url) ?: throw FeedbackException("De Claude-koppeling klopt niet: controleer de URL.", false)
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${routine.token.trim()}")
                setRequestProperty("anthropic-version", "2023-06-01")
                setRequestProperty("anthropic-beta", "experimental-cc-routine-2026-04-01")
                setRequestProperty("Content-Type", "application/json")
            }
        } catch (e: IOException) {
            throw FeedbackException("Geen verbinding", true)
        }
        try {
            val body = Json.encodeToString(JsonObject.serializer(), buildJsonObject { put("text", text) })
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            if (status in 200..299) return@withContext
            throw when (status) {
                401, 403 -> FeedbackException("Claude weigert de token: maak in Claude een nieuwe en plak hem in Tep op zak.", false)
                404 -> FeedbackException("Claude kent deze taak niet (meer): controleer de URL.", false)
                429 -> FeedbackException("Claude is even druk: het gaat later vanzelf.", true)
                else -> FeedbackException("Claude gaf een fout ($status).", status >= 500)
            }
        } catch (e: IOException) {
            throw FeedbackException("Geen verbinding", true)
        } finally {
            conn.disconnect()
        }
    }
}
