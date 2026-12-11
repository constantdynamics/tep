package nl.constantdynamics.tep

import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.suspendCancellableCoroutine
import nl.constantdynamics.tep.data.TabletFeedback
import nl.constantdynamics.tep.feedback.MarkEditor
import nl.constantdynamics.tep.ui.VoiceNote
import nl.constantdynamics.tep.ui.RacerCheckInScreen
import nl.constantdynamics.tep.ui.CheckInActions
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.feedback.SendState
import nl.constantdynamics.tep.rotation.Screen
import kotlin.coroutines.resume
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.constantdynamics.tep.data.RestoreUi
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.data.TepStore
import nl.constantdynamics.tep.sync.LiveSignal
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.Scanned
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SyncException
import nl.constantdynamics.tep.sync.lan.PbHost
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.system.TepAdmin
import nl.constantdynamics.tep.system.InstallState
import nl.constantdynamics.tep.system.SelfUpdate
import nl.constantdynamics.tep.system.Update
import nl.constantdynamics.tep.system.Updates
import nl.constantdynamics.tep.system.Wake
import nl.constantdynamics.tep.system.rememberBattery
import nl.constantdynamics.tep.ui.Dashboard
import nl.constantdynamics.tep.ui.RestoreDialog
import nl.constantdynamics.tep.ui.DashboardActions
import nl.constantdynamics.tep.ui.SleepScreen
import nl.constantdynamics.tep.ui.TepTheme
import nl.constantdynamics.tep.ui.settings.PairUi
import nl.constantdynamics.tep.ui.settings.PinDialog
import nl.constantdynamics.tep.ui.settings.SettingsActions
import nl.constantdynamics.tep.ui.settings.SettingsScreen
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class TepApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: TepStore
    private lateinit var pbHost: PbHost

    /** Tep's address in the home network for Power Booster, to type on the phone if it is not found. */
    fun lanAddress(): String? = if (::pbHost.isInitialized) pbHost.address() else null

    override fun onCreate() {
        super.onCreate()
        store = TepStore(File(filesDir, "tep"), Rpc(), scope)
        store.load()
        // Power Booster: findable in the home network only while it is paired.
        pbHost = PbHost(this, store::handleLan)
        scope.launch {
            store.state.map { it.paired(SourceId.POWERBOOSTER) }.distinctUntilChanged().collect { on ->
                withContext(Dispatchers.IO) { pbHost.update(on) }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_WAKE = "nl.constantdynamics.tep.WAKE"
        private const val SYNC_EVERY_MS = 15 * 60_000L
        /** A fix from circling should reach the tablet soon: look every quarter (GitHub allows 60 an hour). */
        private const val UPDATE_EVERY_MS = 15 * 60_000L
    }

    private val store get() = (application as TepApp).store
    private val pairUi = MutableStateFlow<PairUi>(PairUi.Idle)
    private val update = MutableStateFlow<Update?>(null)
    /** A tap outside screen times, or the wake alarm, keeps Tep visible until this moment. */
    private val wakeUntil = MutableStateFlow(0L)
    private var lastUpdateCheck = 0L

    private val scan = registerForActivityResult(ScanContract()) { res -> res.contents?.let { pairText(it) } }
    private val feedback by lazy { TabletFeedback(store) }
    /** The screen the dashboard shows now (for circling). */
    @Volatile private var shownScreen: Screen? = null

    /** What is on the display right now, as a bitmap (PixelCopy, so the Compose drawing is captured as shown). */
    private suspend fun capture(): Bitmap? = suspendCancellableCoroutine { cont ->
        val v = window.decorView
        if (v.width <= 0 || v.height <= 0) return@suspendCancellableCoroutine cont.resume(null)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(window, bmp, { r -> if (cont.isActive) cont.resume(if (r == PixelCopy.SUCCESS) bmp else null) }, Handler(Looper.getMainLooper()))
        } catch (e: IllegalArgumentException) {
            cont.resume(null)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        handleIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Live signal: a change on the phone reaches Tep within seconds (PROTOCOL.md §4.4).
                val live = LiveSignal(this, store::liveTopics, store::onLive)
                live.start()
                launch {
                    store.state.map { it.links.keys }.distinctUntilChanged().drop(1).collect { live.refresh() }
                }
                // Tep op zak asked for a picture of the screen, to circle on the phone.
                launch { store.host.shot.collect { id -> store.host.answerShot(id, capture()) } }
                try {
                    while (true) {
                        store.syncAll()
                        if (System.currentTimeMillis() - lastUpdateCheck > UPDATE_EVERY_MS) checkUpdate()
                        // Between the full rounds: every half minute while the live signal is down, and every
                        // minute while a Habit Battle check is open (a safety net next to the signal).
                        val next = System.currentTimeMillis() + SYNC_EVERY_MS
                        var tick = 0
                        while (System.currentTimeMillis() < next) {
                            delay(30_000)
                            tick++
                            when {
                                !live.connected.value -> store.syncAll()
                                tick % 2 == 0 && store.battleCheckOpen() -> store.syncOne(SourceId.HABITBATTLE)
                            }
                        }
                    }
                } finally {
                    live.stop()
                }
            }
        }

        setContent { TepTheme { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_WAKE, false) == true) {
            // The alarm woke us: show Tep for at least a minute even if the clock is a hair early.
            wakeUntil.value = System.currentTimeMillis() + 60_000
            lifecycleScope.launch { store.syncAll() }
        }
    }

    private fun checkUpdate() {
        lastUpdateCheck = System.currentTimeMillis()
        lifecycleScope.launch {
            // Null is also "no network": then the banner stays as it was (an update that went in restarts Tep anyway).
            Updates.check(BuildConfig.VERSION_NAME)?.let { found ->
                if (found.version != update.value?.version) SelfUpdate.reset()
                update.value = found
            }
            SelfUpdate.whatsNew(this@MainActivity, BuildConfig.VERSION_NAME)
        }
    }

    /** Tep fetches the update and opens Android's install screen; after a failure the next tap uses the browser. */
    private fun openUpdate() {
        val u = update.value ?: return
        if (SelfUpdate.state.value is InstallState.Failed || !u.apkUrl.endsWith(".apk")) {
            SelfUpdate.reset()
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                // No browser: nothing more to do.
            }
            return
        }
        SelfUpdate.start(this, (application as TepApp).scope, u)
    }

    private fun pairText(text: String) {
        when (val s = Scanned.parse(text)) {
            is Scanned.Invalid -> pairUi.value = PairUi.Failed(s.why)
            is Scanned.AppLink -> lifecycleScope.launch {
                pairUi.value = PairUi.Busy("${s.source.label} koppelen…")
                pairUi.value = try {
                    store.pairApp(s)
                    PairUi.Done("${s.source.label} is gekoppeld. De gegevens komen er nu aan.")
                } catch (e: PairException) {
                    PairUi.Failed(e.message ?: "Koppelen mislukt")
                } catch (e: SyncException) {
                    PairUi.Failed(e.message ?: "Geen verbinding")
                }
            }
            is Scanned.LanLink -> lifecycleScope.launch {
                pairUi.value = PairUi.Busy("Power Booster koppelen…")
                store.pairLan(s)
                pairUi.value = PairUi.Done(
                    "Power Booster is gekoppeld. Houd de app op je telefoon even open: je dag verschijnt zodra je telefoon Tep in je wifi vindt.",
                )
            }
            is Scanned.OrbitCode -> lifecycleScope.launch {
                pairUi.value = PairUi.Busy("Verbinden met Orbit…")
                pairUi.value = try {
                    store.pairOrbit(s) { hint ->
                        pairUi.value = PairUi.Busy(if (hint) "Wacht op je telefoon… Houd daar het scherm met de code aan." else "Wacht op je telefoon…")
                    }
                    PairUi.Done("Orbit is gekoppeld. Je taken en agenda komen er nu aan.")
                } catch (e: PairException) {
                    PairUi.Failed(e.message ?: "Koppelen mislukt")
                } catch (e: SyncException) {
                    PairUi.Failed(e.message ?: "Geen verbinding")
                }
            }
        }
    }

    private fun requestAdmin() {
        startActivity(
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, TepAdmin.component(this))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Tep gebruikt dit alleen om het scherm op de eindtijd uit te zetten."),
        )
    }

    private fun requestExactAlarms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
    }

    private fun applyWindow(keepOn: Boolean, brightness: Float) {
        if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        if (lp.screenBrightness != brightness) {
            lp.screenBrightness = brightness
            window.attributes = lp
        }
    }

    @Composable
    private fun Root() {
        val state by store.state.collectAsStateWithLifecycle()
        val pair by pairUi.collectAsStateWithLifecycle()
        val upd by update.collectAsStateWithLifecycle()
        val install by SelfUpdate.state.collectAsStateWithLifecycle()
        val done by SelfUpdate.done.collectAsStateWithLifecycle()
        val wake by wakeUntil.collectAsStateWithLifecycle()
        val restore by store.host.restore.collectAsStateWithLifecycle()
        val battery by rememberBattery()
        val now by produceState(LocalDateTime.now()) {
            while (true) {
                value = LocalDateTime.now()
                delay(30_000L - System.currentTimeMillis() % 30_000L + 50)
            }
        }
        var showSettings by remember { mutableStateOf(false) }
        var askPin by remember { mutableStateOf(false) }
        var pinError by remember { mutableStateOf<String?>(null) }
        var adminRev by remember { mutableLongStateOf(0L) }
        var marking by remember { mutableStateOf<Pair<Bitmap, Screen?>?>(null) }
        var sendState by remember { mutableStateOf<SendState>(SendState.Idle) }
        var voice by remember { mutableStateOf(false) }
        var checkIn by remember { mutableStateOf(false) }
        val s = state.settings
        val nowMs = System.currentTimeMillis()
        val scheduled = s.awakeAt(now, nowMs)
        // Asking and waiting for the phone keep the screen on; an outcome the phone started does not wake it.
        val restoring = restore.let { it is RestoreUi.Offer || it is RestoreUi.Waiting || (it is RestoreUi.Busy && !it.fromPhone) }
        val awake = scheduled || wake > nowMs || showSettings || marking != null || voice || checkIn || restoring
        LaunchedEffect(awake, battery) { store.host.device(awake, battery) }

        // Window: keep the screen on only while Tep should be visible; dim to the minimum otherwise.
        LaunchedEffect(awake, s.brightness) {
            applyWindow(awake, if (awake) s.brightness.coerceIn(0.02f, 1f) else 0.01f)
        }
        // Optionally lock the tablet right when the screen time ends.
        var wasAwake by remember { mutableStateOf(awake) }
        LaunchedEffect(awake) {
            if (wasAwake && !awake && s.lockWhenOff) TepAdmin.lock(this@MainActivity)
            wasAwake = awake
        }
        // The tap-to-wake window ends by itself.
        LaunchedEffect(wake) {
            val left = wake - System.currentTimeMillis()
            if (left > 0) {
                delay(left + 100)
                wakeUntil.value = wakeUntil.value
            }
        }
        var nextWake by remember { mutableStateOf<LocalDateTime?>(null) }
        LaunchedEffect(s.autoWake, s.scheduleOn, s.onTime, s.weekendOff, s.pausedUntil, now.toLocalDate()) {
            nextWake = Wake.schedule(this@MainActivity, s)
        }

        BackHandler(enabled = showSettings) { showSettings = false }
        BackHandler(enabled = marking != null) { marking = null }
        BackHandler(enabled = voice) { voice = false }
        BackHandler(enabled = checkIn) { checkIn = false }

        when {
            marking != null -> {
                val (bmp, screen) = marking!!
                val image = remember(bmp) { bmp.asImageBitmap() }
                MarkEditor(
                    image = image, sendState = sendState, blocked = remember(state.links, state.docs) { feedback.blocked() },
                    onSend = { marks ->
                        sendState = SendState.Sending
                        lifecycleScope.launch { sendState = feedback.send(bmp, marks, screen) }
                    },
                    onClose = { marking = null },
                )
            }
            checkIn && state.paired(SourceId.HABITRACER) -> RacerCheckInScreen(
                state.docs[SourceId.HABITRACER] ?: SourceDocs(), now,
                CheckInActions(
                    checkIn = { item, value -> store.racerCheckIn(item, value) },
                    undo = { store.racerUndo(it) },
                    start = { store.racerStart(it) },
                    end = { store.racerEnd(it) },
                    close = { checkIn = false },
                ),
            )
            voice -> VoiceNote(
                onTidy = { store.tidyOrbit(it) },
                onSave = { kind, text, tidy -> store.saveOrbit(kind, text, tidy) },
                onClose = { voice = false },
            )
            showSettings -> SettingsScreen(
                state = state, pair = pair, onPairDismiss = { pairUi.value = PairUi.Idle }, battery = battery, update = upd,
                version = BuildConfig.VERSION_NAME, adminActive = remember(adminRev, showSettings) { TepAdmin.active(this) },
                canExactAlarm = Wake.canSchedule(this), nextWake = nextWake,
                a = SettingsActions(
                    update = { f -> store.updateSettings(f) },
                    scanQr = {
                        scan.launch(
                            ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
                                .setOrientationLocked(false).setPrompt("Scan de koppel-QR-code van de app"),
                        )
                    },
                    pairText = { pairText(it) },
                    unpair = { store.unpair(it) },
                    lanAddress = { (application as TepApp).lanAddress() },
                    restore = { store.host.offerRestore() },
                    syncNow = { lifecycleScope.launch { store.syncAll(forceFull = true) } },
                    checkUpdate = { checkUpdate() },
                    openUpdate = { openUpdate() },
                    requestAdmin = { requestAdmin(); adminRev++ },
                    requestExactAlarms = { requestExactAlarms() },
                    close = { showSettings = false },
                ),
            )
            awake -> Dashboard(
                state, now, battery, upd, install = install, done = done, actions =
                DashboardActions(
                    completeTask = { store.completeOrbitTask(it) },
                    pbAction = { type, id, minutes, choice -> store.pbAction(type, id, minutes, choice) },
                    pbUndo = { store.pbUndo(it) },
                    pbWake = { store.pbWake(it) },
                    answerBattle = { m, a -> store.answerBattle(m, a) },
                    imageFile = { store.imageFile(it) },
                    photoFile = { store.photoFile(it) },
                    openSettings = { if (s.pinHash != null) askPin = true else showSettings = true },
                    openUpdate = { openUpdate() },
                    openMark = {
                        lifecycleScope.launch {
                            delay(900) // let the pen and gear fade out first
                            capture()?.let { sendState = SendState.Idle; marking = it to shownScreen }
                        }
                    },
                    onScreen = { shownScreen = it; store.host.screenShown(it) },
                    show = store.host.show,
                    openVoice = if (state.paired(SourceId.ORBIT)) ({ voice = true }) else null,
                    openCheckIn = if (state.paired(SourceId.HABITRACER)) ({ checkIn = true }) else null,
                    memory = store.memory.memory,
                    memoryTick = { store.memory.tick() },
                    memoryAnswer = { store.memory.answer(it) },
                    ffeerderWrite = { store.write(SourceId.FFEERDER, it) },
                    dismissDone = { SelfUpdate.dismissDone(this) },
                ),
            )
            else -> SleepScreen(sleepMessage(s, nowMs)) { wakeUntil.value = System.currentTimeMillis() + 5 * 60_000 }
        }

        restore?.let { r ->
            if (awake || r is RestoreUi.Busy || r is RestoreUi.Done && !r.fromPhone) {
                RestoreDialog(r, onAsk = { store.host.askRestore(it) }, onClose = { store.host.closeRestore() })
            } else if (r is RestoreUi.Done) {
                LaunchedEffect(r) { store.host.closeRestore() }
            }
        }

        if (askPin) {
            PinDialog("Pincode", pinError, onDismiss = { askPin = false; pinError = null }) { pin ->
                if (TepSettings.hashPin(pin) == s.pinHash) {
                    askPin = false
                    pinError = null
                    showSettings = true
                } else {
                    pinError = "Dat is niet de goede pincode."
                }
            }
        }
    }

    private fun sleepMessage(s: TepSettings, nowMs: Long): String? = when {
        s.pausedUntil == Long.MAX_VALUE -> "Tep is gepauzeerd · tik om even te kijken"
        s.paused(nowMs) -> "Tep is gepauzeerd tot " + java.time.Instant.ofEpochMilli(s.pausedUntil).atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("nl")))
        else -> null
    }
}
