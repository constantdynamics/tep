package nl.constantdynamics.memorytrimmert

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.ui.phone.AppUpdate
import nl.constantdynamics.geheugen.ui.phone.MemorytrimmertApp
import nl.constantdynamics.geheugen.ui.phone.PhoneActions
import nl.constantdynamics.geheugen.ui.phone.PhoneModel
import nl.constantdynamics.tep.sync.Rpc
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    companion object {
        /** While the app is open, Tep's newest answers come in this often. */
        private const val SYNC_EVERY_MS = 5 * 60_000L
    }

    private lateinit var store: TrimmertStore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        store = TrimmertStore(File(filesDir, "memorytrimmert"), Rpc(), lifecycleScope).also { it.load() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    store.sync()
                    delay(SYNC_EVERY_MS)
                }
            }
        }

        val actions = PhoneActions(
            save = store::save,
            roundDone = store::roundDone,
            readLesson = store::readLesson,
            pair = { store.pairText() },
            unpair = store::unpair,
            syncNow = { lifecycleScope.launch { store.sync(forceFull = true) } },
            openUrl = ::open,
            qr = { text, modifier -> QrCode(text, modifier) },
        )

        setContent {
            val st by store.state.collectAsStateWithLifecycle()
            val update by produceState<AppUpdate?>(null) { value = Updates.check(BuildConfig.VERSION_NAME) }
            val entries = remember(st.docs) { Records.entries(st.docs) }
            val model = PhoneModel(
                entries = entries,
                paired = st.tepJoined,
                pairLink = st.link?.let { TrimmertStore.pairText(it) },
                syncLine = syncLine(st),
                syncError = st.error != null,
                lessonsRead = st.prefs.lessonsRead,
                rounds = st.prefs.rounds,
                version = BuildConfig.VERSION_NAME,
                update = update,
            )
            MemorytrimmertApp(model, actions)
        }
    }

    private fun syncLine(st: TrimmertState): String? = when {
        st.link == null -> null
        st.error != null -> st.error
        !st.tepJoined -> "Wacht tot Tep de code scant."
        st.syncing && st.lastOk == null -> "Bijwerken…"
        st.lastOk != null -> "Bijgewerkt om " + SimpleDateFormat("HH:mm", Locale("nl")).format(Date(st.lastOk))
        else -> null
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Geen app om deze link te openen", Toast.LENGTH_SHORT).show()
        }
    }
}
