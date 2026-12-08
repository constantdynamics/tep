package nl.constantdynamics.tep.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import nl.constantdynamics.tep.domain.OrbitPlus
import nl.constantdynamics.tep.domain.s
import nl.constantdynamics.tep.sync.Rpc
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime

/**
 * Orbit's "Opruimen" for a note spoken on Tep: the Supabase Edge Function orbit-tidy (orbit/docs/TEP.md) tidies the
 * text with Claude and says whether it looks like a note, a task or an appointment. The API key lives only in that
 * function; Tep sends the Orbit space and auth (the same as for the sync) and the text, nothing else.
 */
class OrbitTidy(
    private val baseUrl: String = Rpc.SUPABASE_URL,
    private val anonKey: String = Rpc.SUPABASE_ANON_KEY,
) {
    sealed interface Result {
        data class Ok(val tidy: OrbitPlus.Tidy) : Result
        data class Failed(val message: String) : Result
    }

    suspend fun tidy(space: String, auth: String, text: String, now: LocalDateTime): Result = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("space", JsonPrimitive(space))
            put("auth", JsonPrimitive(auth))
            put("text", JsonPrimitive(text.trim().take(2000)))
            put("today", JsonPrimitive(now.toLocalDate().toString()))
            put("now", JsonPrimitive("%02d:%02d".format(now.hour, now.minute)))
        }
        try {
            val conn = (URL("$baseUrl/functions/v1/orbit-tidy").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $anonKey")
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val status = conn.responseCode
                val raw = (if (status in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                val json = try {
                    Json.parseToJsonElement(raw) as? JsonObject
                } catch (e: Exception) {
                    null
                }
                if (status == 200) {
                    val tidy = json?.let { OrbitPlus.parseTidy(it) } ?: return@withContext Result.Failed("Opruimen gaf geen bruikbaar antwoord.")
                    Result.Ok(tidy)
                } else {
                    Result.Failed(message(status, json?.s("error")))
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: IOException) {
            Result.Failed("Geen verbinding om op te ruimen.")
        }
    }

    companion object {
        fun message(status: Int, error: String?): String = when {
            error == "auth" || status == 401 -> "Opruimen kan alleen met een gekoppelde Orbit."
            error == "rate" || status == 429 -> "Even te vaak opgeruimd. Probeer het straks nog eens."
            error == "refusal" || status == 422 -> "Claude wilde deze tekst niet opruimen."
            error == "unavailable" || status == 503 || status == 404 -> "Opruimen met Claude staat nog niet aan."
            else -> "Opruimen lukt nu niet."
        }
    }
}
