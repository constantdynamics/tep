package nl.constantdynamics.tep.zak

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.constantdynamics.tep.feedback.FeedbackClient
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.zak.data.CircleFlow
import nl.constantdynamics.tep.zak.data.Net
import nl.constantdynamics.tep.zak.data.SyncWorker
import nl.constantdynamics.tep.zak.data.ZakStore
import nl.constantdynamics.tep.zak.image.PhotoDecoder
import java.io.File

class ZakApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val rpc = Rpc()
    lateinit var store: ZakStore

    /** Whether the live signal is connected (set by the activity while it is in the foreground). */
    val liveConnected = MutableStateFlow(false)

    val circle: CircleFlow by lazy {
        CircleFlow(store, FeedbackClient(rpc), scope, { liveConnected.value }, PhotoDecoder::full)
    }

    override fun onCreate() {
        super.onCreate()
        store = ZakStore(File(filesDir, "zak"), rpc, scope, unmeteredNow = { Net.unmetered(this) })
        store.onRound = { photosWaiting -> if (photosWaiting) SyncWorker.whenWifi(this) }
        store.load()
        // Background sync only while paired.
        scope.launch {
            store.state.map { it.link != null }.distinctUntilChanged().collect { paired ->
                if (paired) SyncWorker.schedule(this@ZakApp) else SyncWorker.cancel(this@ZakApp)
            }
        }
    }
}
