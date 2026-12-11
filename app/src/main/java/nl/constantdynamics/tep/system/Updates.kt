package nl.constantdynamics.tep.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/** One line of "Nieuw in Tep x.y.z" in a release; [circled] when it came from circling something ("omcirkeld"). */
data class News(val text: String, val circled: Boolean)

data class Update(val version: String, val apkUrl: String, val pageUrl: String, val news: List<News> = emptyList()) {
    /** Something the owner circled is in this version. */
    val circled get() = news.any { it.circled }
}

/** Looks for a newer release on GitHub (public repo, no key needed). */
object Updates {
    const val REPO = "constantdynamics/tep"

    /** The newest release, if it is newer than [current]. */
    suspend fun check(current: String): Update? = release("latest")?.takeIf { newer(it.version, current) }

    /** The release of [version] (to see what is new in the version that runs now). */
    suspend fun of(version: String): Update? = release("tags/v$version")

    private suspend fun release(path: String): Update? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/$REPO/releases/$path").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                val o = Json.parseToJsonElement(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) as? JsonObject ?: return@withContext null
                val tag = (o["tag_name"] as? JsonPrimitive)?.content?.removePrefix("v") ?: return@withContext null
                val page = (o["html_url"] as? JsonPrimitive)?.content ?: "https://github.com/$REPO/releases/latest"
                val assets = (o["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
                    .mapNotNull { a -> ((a["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null) to ((a["browser_download_url"] as? JsonPrimitive)?.content ?: return@mapNotNull null) }
                val apk = pickApk(assets.map { it.first }, tag)?.let { n -> assets.first { it.first == n }.second } ?: page
                Update(tag, apk, page, news((o["body"] as? JsonPrimitive)?.content.orEmpty()))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * What is new, from a release's notes: the "- " lines under the line that starts with "Nieuw", up to the first
     * empty line. The release workflow writes them from the merged pull requests; one that came from circling ends
     * in "(omcirkeld)".
     */
    fun news(body: String): List<News> {
        val lines = body.replace("\r", "").lines()
        val start = lines.indexOfFirst { it.trim().startsWith("Nieuw") }
        if (start < 0) return emptyList()
        return lines.drop(start + 1).takeWhile { it.isNotBlank() }
            .map { it.trim() }.filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").trim() }
            .map { t ->
                val circled = t.endsWith(CIRCLED)
                News(if (circled) t.removeSuffix(CIRCLED).trim() else t, circled)
            }
            .filter { it.text.isNotBlank() }
    }

    private const val CIRCLED = "(omcirkeld)"

    /**
     * The tablet's APK among a release's files: `tep-<version>.apk`, else any APK that is not one of the phone apps
     * that share the release (Tep op zak: `tep-op-zak-<version>.apk`, HistoRoads: `historoads-<version>.apk`, and as
     * `tijdlijn-<version>.apk` for its older versions).
     */
    fun pickApk(names: List<String>, version: String): String? =
        names.firstOrNull { it == "tep-$version.apk" }
            ?: names.firstOrNull { it.endsWith(".apk") && !it.startsWith("tep-op-zak") && !it.startsWith("tijdlijn") && !it.startsWith("historoads") && !it.startsWith("memorytrimmert") && !it.startsWith("ffeerder") }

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
