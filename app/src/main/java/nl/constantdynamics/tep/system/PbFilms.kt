package nl.constantdynamics.tep.system

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The films of Power Booster's exercises on Tep (1.16.0). The phone says per moment where its film is (`film`, a
 * GitHub release of Power Booster); Tep fetches it once, on wifi, and keeps it. Only that release is fetched from.
 */
object PbFilms {
    /** The only place films come from. */
    internal const val FROM = "https://github.com/constantdynamics/powerbooster/releases/download/"
    private const val DIR = "pb-films"
    private const val MAX_BYTES = 8L * 1024 * 1024
    /** After a failed try, wait this long before the next. */
    private const val RETRY_MS = 15 * 60_000L

    private val _ready = MutableStateFlow<Map<String, File>>(emptyMap())
    /** Films on the tablet, by address. */
    val ready: StateFlow<Map<String, File>> = _ready

    private val failedAt = HashMap<String, Long>()
    private val lock = Mutex()

    /** A film address Tep accepts: a WebP in a Power Booster release, nothing else. */
    fun allowed(url: String?): Boolean = url != null && url.startsWith(FROM) && url.endsWith(".webp") &&
        url.length < 300 && url.substring(FROM.length).let { rest -> rest.count { it == '/' } == 1 && ".." !in rest && rest.all { it.isLetterOrDigit() || it in "-._/" } }

    /** Where a film is kept: a name from its address, so a new release (another address) is fetched anew. */
    internal fun name(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(32) + ".webp"

    private fun file(context: Context, url: String) = File(File(context.filesDir, DIR), name(url))

    /** The film on the tablet, fetching it first if needed (on wifi). Null if it is not there (yet). */
    suspend fun get(context: Context, url: String?): File? {
        if (url == null || !allowed(url)) return null
        _ready.value[url]?.let { return it }
        return lock.withLock {
            _ready.value[url]?.let { return@withLock it }
            val f = file(context, url)
            if (f.isFile && f.length() > 0) return@withLock f.also { _ready.value = _ready.value + (url to it) }
            if (!onWifi(context)) return@withLock null
            if ((failedAt[url] ?: 0L) > System.currentTimeMillis() - RETRY_MS) return@withLock null
            try {
                withContext(Dispatchers.IO) { download(url, f) }
                f.also { _ready.value = _ready.value + (url to it) }
            } catch (e: IOException) {
                failedAt[url] = System.currentTimeMillis()
                null
            }
        }
    }

    /** Wifi or a cable, not mobile data. */
    private fun onWifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }

    private fun download(url: String, to: File) {
        to.parentFile?.mkdirs()
        val part = File(to.parentFile, to.name + ".part")
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            // GitHub sends a release file on from another https address; HttpURLConnection follows that itself.
            c.instanceFollowRedirects = true
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Tep")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            if (c.contentLengthLong > MAX_BYTES) throw IOException("te groot")
            var total = 0L
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw IOException("te groot")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (!isWebp(part)) throw IOException("geen WebP")
            if (!part.renameTo(to)) throw IOException("niet bewaard")
        } finally {
            c.disconnect()
            part.delete()
        }
    }

    /** RIFF....WEBP */
    internal fun isWebp(f: File): Boolean = f.length() >= 12 && f.inputStream().use { s ->
        val h = ByteArray(12)
        s.read(h) == 12 && String(h, 0, 4, Charsets.US_ASCII) == "RIFF" && String(h, 8, 4, Charsets.US_ASCII) == "WEBP"
    }
}
