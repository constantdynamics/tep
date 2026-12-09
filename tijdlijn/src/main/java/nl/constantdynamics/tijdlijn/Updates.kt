package nl.constantdynamics.tijdlijn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.geschiedenis.ui.phone.AppUpdate
import java.net.HttpURLConnection
import java.net.URL

/**
 * HistoRoads (formerly Tijdlijn) ships in Tep's GitHub release as `historoads-<version>.apk`, next to Tep and Tep op
 * zak; a copy as `tijdlijn-<version>.apk` is there for Tijdlijn 1.1.0 and older, which look for that name. The
 * release's tag is Tep's version, so the version to compare comes from the file name.
 */
object Updates {
    private const val REPO = "constantdynamics/tep"
    private val NAME = Regex("""(?:historoads|tijdlijn)-(\d+\.\d+\.\d+)\.apk""")

    suspend fun check(current: String): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                val o = Json.parseToJsonElement(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) as? JsonObject
                    ?: return@withContext null
                val assets = (o["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().mapNotNull { a ->
                    val name = (a["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                    val url = (a["browser_download_url"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                    name to url
                }
                pick(assets, current)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** The newest `historoads-x.y.z.apk` (or `tijdlijn-x.y.z.apk`) among a release's files, if newer than [current]. */
    fun pick(assets: List<Pair<String, String>>, current: String): AppUpdate? =
        assets.mapNotNull { (name, url) -> NAME.matchEntire(name)?.let { AppUpdate(it.groupValues[1], url) } }
            .filter { newer(it.version, current) }
            .maxWithOrNull { a, b -> if (newer(a.version, b.version)) 1 else if (newer(b.version, a.version)) -1 else 0 }

    /** Semantic version compare: "1.2.0" > "1.1.9"; a "-debug" suffix is ignored. */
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
