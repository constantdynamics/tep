package nl.constantdynamics.ffeerder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.logic.Tip
import nl.constantdynamics.lessen.ui.phone.AppUpdate
import nl.constantdynamics.lessen.ui.phone.FfeerderApp as FfeerderScreens
import nl.constantdynamics.lessen.ui.phone.PhoneActions
import nl.constantdynamics.lessen.ui.phone.PhoneModel
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    companion object {
        /** While the app is open, what was done on Tep comes in this often (and at once when the app opens). */
        private const val SYNC_EVERY_MS = 5 * 60_000L
    }

    private val app get() = application as FfeerderApp
    private var today by mutableStateOf(LocalDate.now())
    private var notificationsAllowed by mutableStateOf(true)
    private var claudeKey by mutableStateOf<String?>(null)

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = Reminders.allowed(this)
        if (!granted && Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val store = app.store
        claudeKey = app.vault.read()
        Reminders.channel(this)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    today = LocalDate.now()
                    notificationsAllowed = Reminders.allowed(this@MainActivity)
                    store.ensureToday(today)
                    store.sync()
                    delay(SYNC_EVERY_MS)
                }
            }
        }

        val actions = PhoneActions(
            setProfile = { p ->
                store.setProfile(p)
                store.ensureToday(LocalDate.now())
                Reminders.schedule(this, p)
            },
            save = store::save,
            feedback = store::feedback,
            addAction = store::addAction,
            completeAction = store::completeAction,
            deleteAction = store::deleteAction,
            another = { store.another(LocalDate.now()) },
            share = ::share,
            forgetTaste = store::forgetTaste,
            pair = { store.pairText() },
            unpair = store::unpair,
            syncNow = { lifecycleScope.launch { store.sync(forceFull = true) } },
            openUrl = ::open,
            qr = { text, modifier -> QrCode(text, modifier) },
            setClaudeKey = { key ->
                app.vault.write(key)
                claudeKey = app.vault.read()
            },
            askClaude = { tip, question -> askClaude(tip, question) },
            allowNotifications = ::allowNotifications,
        )

        setContent {
            val st by store.state.collectAsStateWithLifecycle()
            val update by produceState<AppUpdate?>(null) { value = Updates.check(BuildConfig.VERSION_NAME) }
            // A profile made or changed on this phone sets the reminder; so does one that came from a backup.
            LaunchedEffect(st.book.profile) { Reminders.schedule(this@MainActivity, st.book.profile) }
            val model = PhoneModel(
                catalog = app.catalog,
                book = st.book,
                today = today,
                paired = st.tepJoined,
                linked = st.link != null,
                syncLine = syncLine(st),
                syncError = st.error != null,
                claude = claudeKey != null,
                notificationsAllowed = notificationsAllowed,
                version = BuildConfig.VERSION_NAME,
                update = update,
            )
            FfeerderScreens(model, actions)
        }
    }

    override fun onResume() {
        super.onResume()
        notificationsAllowed = Reminders.allowed(this)
    }

    private fun syncLine(st: FfeerderState): String? = when {
        st.link == null -> null
        st.error != null -> st.error
        !st.tepJoined -> "Wacht tot Tep de code scant."
        st.syncing && st.lastOk == null -> "Bijwerken…"
        st.lastOk != null -> "Bijgewerkt om " + SimpleDateFormat("HH:mm", Locale("nl")).format(Date(st.lastOk))
        else -> null
    }

    private suspend fun askClaude(tip: Tip, question: String?): String {
        val key = claudeKey ?: throw ClaudeException("Zet eerst je API-sleutel in je profiel.")
        val catalog = app.catalog
        val taste = Taste.of(catalog, app.store.state.value.book)
        val liked = taste.liked().take(6).map { Taste.name(it.feature, catalog) }.distinct()
        return Claude(key).ask(tip, catalog, liked, question)
    }

    private fun allowNotifications() {
        if (Reminders.allowed(this)) {
            notificationsAllowed = true
            return
        }
        if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
    }

    private fun openNotificationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Zet meldingen voor Ffeerder aan in de instellingen van je telefoon.", Toast.LENGTH_LONG).show()
        }
    }

    /** A tip as plain text: the title, the short version and the steps, for any app that takes text. */
    private fun share(tip: Tip) {
        val text = buildString {
            appendLine(tip.title)
            appendLine()
            appendLine(tip.shortText)
            if (tip.how.isNotEmpty()) {
                appendLine()
                tip.how.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
            }
            appendLine()
            append("Uit Ffeerder")
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, tip.title).putExtra(Intent.EXTRA_TEXT, text)
        try {
            startActivity(Intent.createChooser(send, "Deel tip"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Geen app om mee te delen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Geen app om deze link te openen", Toast.LENGTH_SHORT).show()
        }
    }
}
