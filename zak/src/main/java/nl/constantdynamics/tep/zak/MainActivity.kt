package nl.constantdynamics.tep.zak

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.constantdynamics.tep.feedback.FeedbackClient
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.LiveSignal
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.zak.data.Net
import nl.constantdynamics.tep.zak.ocr.MlKitTextReader
import nl.constantdynamics.tep.zak.ui.CircleScreen
import nl.constantdynamics.tep.zak.ui.ClaudeScreen
import nl.constantdynamics.tep.zak.ui.HomeScreen
import nl.constantdynamics.tep.zak.ui.LinksScreen
import nl.constantdynamics.tep.zak.ui.PhotoScreen
import nl.constantdynamics.tep.zak.ui.PhotosScreen
import nl.constantdynamics.tep.zak.ui.Route
import nl.constantdynamics.tep.zak.ui.ShowScreen
import nl.constantdynamics.tep.zak.ui.TabletScreen
import nl.constantdynamics.tep.zak.ui.TabletSettingsScreen
import nl.constantdynamics.tep.zak.ui.WelcomeScreen
import nl.constantdynamics.tep.zak.ui.WisdomEditScreen
import nl.constantdynamics.tep.zak.ui.WisdomPasteScreen
import nl.constantdynamics.tep.zak.ui.WisdomPhotoScreen
import nl.constantdynamics.tep.zak.ui.WisdomScreen
import nl.constantdynamics.tep.zak.ui.ZakTheme

class MainActivity : ComponentActivity() {
    companion object {
        /** While the live signal is down: pull this often. */
        private const val POLL_DOWN_MS = 30_000L
        /** A safety net next to the live signal. */
        private const val POLL_UP_TICKS = 10
    }

    private val app get() = application as ZakApp
    private val store get() = app.store
    private val reader by lazy { MlKitTextReader() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Wifi or not: photos only go over an unmetered network.
                val unwatch = Net.watch(this@MainActivity) { store.setUnmetered(it) }
                // Live signal: a change on the tablet (a screenshot, its status) arrives within seconds.
                val live = LiveSignal(this, store::liveTopics, { _, rev -> store.onLive(rev) })
                live.start()
                launch { live.connected.collect { app.liveConnected.value = it } }
                launch { store.state.map { it.link?.space }.distinctUntilChanged().drop(1).collect { live.refresh() } }
                try {
                    store.setUnmetered(Net.unmetered(this@MainActivity))
                    store.sync()
                    var tick = 0
                    while (true) {
                        delay(POLL_DOWN_MS)
                        tick++
                        if (!live.connected.value || tick % POLL_UP_TICKS == 0) store.sync()
                    }
                } finally {
                    live.stop()
                    unwatch()
                    app.liveConnected.value = false
                    store.flushSettings()
                }
            }
        }

        setContent { ZakTheme { Root() } }
    }

    @Composable
    private fun Root() {
        val st by store.state.collectAsStateWithLifecycle()
        var justMade by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Tep.Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (!st.loaded) return@Box
            val link = st.link
            if (link == null) {
                // Pairing runs in the app's scope: the welcome screen leaves as soon as the link exists.
                WelcomeScreen(
                    onCreate = {
                        justMade = true
                        try {
                            app.scope.async { store.createSpace() }.await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            justMade = false
                            throw e
                        }
                    },
                    onJoin = { text ->
                        justMade = false
                        app.scope.async { store.join(text) }.await()
                    },
                )
                return@Box
            }
            key(link.space) { Paired(justMade) }
        }
    }

    @Composable
    private fun Paired(justMade: Boolean) {
        val st by store.state.collectAsStateWithLifecycle()
        val stack = remember { mutableStateListOf<Route>(Route.Home).apply { if (justMade) add(Route.Tablet(first = true)) } }
        val now by produceState(System.currentTimeMillis()) {
            while (true) {
                delay(5_000)
                value = System.currentTimeMillis()
            }
        }
        val go: (Route) -> Unit = { stack.add(it) }
        val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        BackHandler(enabled = stack.size > 1) { back() }
        val link = st.link ?: return

        when (val r = stack.last()) {
            Route.Home -> HomeScreen(
                st, now, BuildConfig.VERSION_NAME, go, onRefresh = { lifecycleScope.launch { store.sync() } }, onRestoreAnswer = store::answerRestore,
            )
            Route.Wisdom -> WisdomScreen(st.docs, back, go)
            is Route.WisdomEdit -> WisdomEditScreen(
                st.docs, r.id, back,
                onSave = { text -> if (r.id == null) store.addWisdom(listOf(text)) else store.editWisdom(r.id, text); back() },
                onDelete = { r.id?.let { store.deleteWisdom(it) }; back() },
            )
            Route.WisdomPaste -> WisdomPasteScreen(back) { texts -> store.addWisdom(texts); back() }
            Route.WisdomPhoto -> WisdomPhotoScreen(reader, back) { texts -> store.addWisdom(texts); back() }
            Route.Photos -> PhotosScreen(st, store::photoFile, { store.addPhoto(it) }, back, go)
            is Route.Photo -> PhotoScreen(r.id, st, store::photoFile, back) { store.deletePhoto(r.id); back() }
            Route.Show -> ShowScreen(st.docs, back) { store.command(TepSpace.Kind.SHOW, screen = it) }
            Route.Settings -> TabletSettingsScreen(st.tabletSettings(), st.sharedSettings() != null, back, store::editSettings) { store.flushSettings() }
            Route.Links -> LinksScreen(
                st.docs, now, back,
                onPair = { store.command(TepSpace.Kind.PAIR, text = it) },
                onUnpair = { store.command(TepSpace.Kind.UNPAIR, app = it.id) },
                onSyncAll = { store.command(TepSpace.Kind.SYNC) },
                onRestore = { store.requestRestore(it) },
                onRestoreAnswer = store::answerRestore,
            )
            Route.Claude -> ClaudeScreen(st.docs, back, store::saveRoutine) { routine, text -> FeedbackClient(app.rpc).fire(routine, text) }
            Route.Circle -> {
                val ui by app.circle.ui.collectAsStateWithLifecycle()
                val send by app.circle.send.collectAsStateWithLifecycle()
                val retry by app.circle.canRetry.collectAsStateWithLifecycle()
                val close = { app.circle.reset(); back() }
                BackHandler { close() }
                CircleScreen(
                    ui, send, retry, TepSpace.routine(st.docs) != null,
                    onStart = { app.circle.start() }, onSend = { app.circle.send(it) }, onRetry = { app.circle.retry() }, onClose = close,
                )
            }
            is Route.Tablet -> TabletScreen(link, r.first, back, onUnpair = { wipe -> app.scope.async { store.unpair(wipe) }.await() })
        }
    }
}
