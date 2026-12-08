package nl.constantdynamics.tep.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

data class Update(val version: String, val apkUrl: String, val pageUrl: String)

/** Looks for a newer release on GitHub (public repo, no key needed). */
object Updates {
    const val REPO = "constantdynamics/tep"

    suspend fun check(current: String): Update? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                val o = Json.parseToJsonElement(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) as? JsonObject ?: return@withContext null
                val tag = (o["tag_name"] as? JsonPrimitive)?.content?.removePrefix("v") ?: return@withContext null
                val page = (o["html_url"] as? JsonPrimitive)?.content ?: "https://github.com/$REPO/releases/latest"
                val apk = (o["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull { (it["name"] as? JsonPrimitive)?.content?.endsWith(".apk") == true }
                    ?.let { (it["browser_download_url"] as? JsonPrimitive)?.content } ?: page
                if (newer(tag, current)) Update(tag, apk, page) else null
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Semantic version compare: "1.2.0" > "1.1.9". */
    fun newer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
