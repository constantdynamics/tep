package nl.constantdynamics.tep.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where an update stands that Tep fetches and installs itself. */
sealed interface InstallState {
    data object Idle : InstallState
    /** [percent] is null while the size is not known yet. */
    data class Downloading(val percent: Int?) : InstallState
    /** Android's install screen is up (or about to be): the owner taps Installeren. */
    data object Confirm : InstallState
    data class Failed(val message: String) : InstallState
}

/** What came in with the version that runs now, from something the owner circled: a check by the pen until seen. */
data class Done(val version: String, val items: List<String>)

/**
 * Tep fetches its own update and opens Android's install screen, so the owner only taps Installeren (vanaf 1.15.0).
 * Android installs it over Tep only if it is signed with the same key; after the install Tep opens again by itself
 * ([BootReceiver], MY_PACKAGE_REPLACED). If anything fails, a second tap on the banner opens the download in the browser,
 * as before.
 */
object SelfUpdate {
    private const val PREFS = "self_update"
    private const val DONE_DAYS = 3L

    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)
    val state: StateFlow<InstallState> = _state

    private val _done = MutableStateFlow<Done?>(null)
    val done: StateFlow<Done?> = _done

    private var job: Job? = null

    fun start(context: Context, scope: CoroutineScope, u: Update) {
        // A tap while Android's screen was put away (not cancelled) starts over.
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            try {
                _state.value = InstallState.Downloading(null)
                val apk = download(app, u) { _state.value = InstallState.Downloading(it) }
                _state.value = InstallState.Confirm
                prefs(app).edit().putString("installing", u.version).putLong("installing_at", System.currentTimeMillis()).apply()
                withContext(Dispatchers.IO) { install(app, apk) }
            } catch (e: CancellationException) {
                _state.value = InstallState.Idle
                throw e
            } catch (e: Exception) {
                _state.value = InstallState.Failed(e.message?.takeIf { it.isNotBlank() } ?: "Downloaden lukte niet")
            }
        }
    }

    /** Back to the plain banner (after a failure the next tap goes to the browser). */
    fun reset() {
        job?.cancel()
        _state.value = InstallState.Idle
    }

    internal fun report(state: InstallState) {
        _state.value = state
    }

    /** True once, right after an update that Tep started itself has been installed: then Tep opens again. */
    fun justUpdated(context: Context): Boolean {
        val p = prefs(context)
        val at = p.getLong("installing_at", 0L)
        val fresh = p.getString("installing", null) != null && System.currentTimeMillis() - at in 0..30 * 60_000L
        p.edit().remove("installing").remove("installing_at").apply()
        return fresh
    }

    /**
     * What is new in [current], the version that runs now: once per version Tep reads its release. Items that came
     * from circling show as a check by the pen, for [DONE_DAYS] days or until the owner has seen them.
     */
    suspend fun whatsNew(context: Context, current: String) {
        val p = prefs(context)
        if (p.getString("seen", null) != current) {
            val release = Updates.of(current) ?: return showDone(context) // no network or no such release: next time
            val circled = release.news.filter { it.circled }.map { it.text }
            p.edit().apply {
                putString("seen", current)
                if (circled.isEmpty()) {
                    putLong("done_until", 0L)
                } else {
                    putString("done_version", current)
                    putString("done_items", circled.joinToString("\n"))
                    putLong("done_until", System.currentTimeMillis() + DONE_DAYS * 24 * 3_600_000L)
                }
            }.apply()
        }
        showDone(context)
    }

    fun dismissDone(context: Context) {
        prefs(context).edit().putLong("done_until", 0L).apply()
        _done.value = null
    }

    private fun showDone(context: Context) {
        val p = prefs(context)
        val version = p.getString("done_version", null)
        val items = p.getString("done_items", null)?.lines()?.filter { it.isNotBlank() }.orEmpty()
        _done.value = if (version != null && items.isNotEmpty() && p.getLong("done_until", 0L) > System.currentTimeMillis()) Done(version, items) else null
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private suspend fun download(context: Context, u: Update, progress: (Int?) -> Unit): File = withContext(Dispatchers.IO) {
        if (!u.apkUrl.endsWith(".apk")) throw IOException("Deze release heeft geen APK voor de tablet")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "tep-${u.version}.apk")
        // GitHub answers with a redirect to its file server (https to https, which HttpURLConnection follows).
        val conn = try {
            (URL(u.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
        } catch (e: IOException) {
            throw IOException("Geen verbinding")
        }
        try {
            val status = try { conn.responseCode } catch (e: IOException) { throw IOException("Geen verbinding") }
            if (status != 200) throw IOException("Downloaden lukte niet ($status)")
            val total = conn.contentLengthLong
            var got = 0L
            var shown = -1
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        if (total > 0) {
                            val pct = (got * 100 / total).toInt()
                            if (pct != shown) {
                                shown = pct
                                progress(pct)
                            }
                        }
                    }
                }
            }
            if (total > 0 && got != total) throw IOException("De download is niet compleet")
        } catch (e: IOException) {
            file.delete()
            throw e
        } finally {
            conn.disconnect()
        }
        file
    }

    /** Hands the APK to Android's package installer; [InstallReceiver] hears how it goes. */
    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            // Only an APK of Tep itself may go in this way.
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("tep.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable: the installer adds the outcome to this intent.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val done = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java).setPackage(context.packageName), flags,
                )
                session.commit(done.intentSender)
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw IOException("Installeren lukte niet")
        } finally {
            apk.delete()
        }
    }
}

/** The package installer's answer: show its install screen, or say why it did not work. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm == null) {
                    SelfUpdate.report(InstallState.Failed("Android liet geen installatiescherm zien"))
                    return
                }
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    SelfUpdate.report(InstallState.Failed("Het installatiescherm ging niet open"))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> SelfUpdate.report(InstallState.Idle)
            // The owner tapped Annuleren: the banner stays, a tap tries again.
            PackageInstaller.STATUS_FAILURE_ABORTED -> SelfUpdate.report(InstallState.Idle)
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                SelfUpdate.report(InstallState.Failed("Deze versie past niet over Tep heen"))
            PackageInstaller.STATUS_FAILURE_STORAGE -> SelfUpdate.report(InstallState.Failed("Te weinig ruimte op de tablet"))
            PackageInstaller.STATUS_FAILURE_BLOCKED -> SelfUpdate.report(InstallState.Failed("Android blokkeert het installeren"))
            else -> SelfUpdate.report(InstallState.Failed("Installeren lukte niet"))
        }
    }
}
