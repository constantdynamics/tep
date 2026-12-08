package nl.constantdynamics.tep.zak.data

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.feedback.Composite
import nl.constantdynamics.tep.feedback.FeedbackClient
import nl.constantdynamics.tep.feedback.FeedbackException
import nl.constantdynamics.tep.feedback.Mark
import nl.constantdynamics.tep.feedback.Marks
import nl.constantdynamics.tep.feedback.SendState
import nl.constantdynamics.tep.space.TepSpace
import java.io.File

/**
 * "Omcirkel": ask the tablet for a picture of its screen (SHOT), wait for it, let the owner circle things on it, and
 * send it to Claude (PROTOCOL.md §8): put it in the feedback inbox, then wake the Claude routine.
 */
class CircleFlow(
    private val store: ZakStore,
    private val client: FeedbackClient,
    private val scope: CoroutineScope,
    private val liveConnected: () -> Boolean,
    private val decode: (File) -> Bitmap?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    sealed interface Ui {
        data object Idle : Ui
        data class Waiting(val progress: Float, val slow: Boolean) : Ui
        data class Ready(val shot: TepSpace.Shot, val image: Bitmap) : Ui
        data object TimedOut : Ui
        data class Failed(val message: String) : Ui
    }

    private val _ui = MutableStateFlow<Ui>(Ui.Idle)
    val ui: StateFlow<Ui> = _ui
    private val _send = MutableStateFlow<SendState>(SendState.Idle)
    val send: StateFlow<SendState> = _send
    /** The picture is in the inbox but waking Claude failed in a way that may work later: offer "Opnieuw". */
    private val _canRetry = MutableStateFlow(false)
    val canRetry: StateFlow<Boolean> = _canRetry

    private var job: Job? = null
    private var sent: FeedbackClient.Sent? = null
    private var sentMarks: List<Mark>? = null

    /** Sends SHOT and waits for the screenshot (at most [ShotWait.TIMEOUT_MS]). */
    fun start() {
        reset()
        val id = store.command(TepSpace.Kind.SHOT) ?: return
        val started = clock()
        _ui.value = Ui.Waiting(0f, false)
        job = scope.launch {
            var lastPull = started
            var pulling: Job? = null
            while (isActive) {
                when (val p = ShotWait.phase(store.state.value.docs, id, started, clock()) { store.shotFile(it) != null }) {
                    is ShotWait.Phase.Ready -> {
                        val bmp = withContext(Dispatchers.IO) { store.shotFile(p.shot.id)?.let(decode) }
                        _ui.value = if (bmp != null) Ui.Ready(p.shot, bmp) else Ui.Failed("Tep op zak kan de schermafbeelding niet openen. Probeer het nog eens.")
                        return@launch
                    }
                    ShotWait.Phase.TimedOut -> {
                        _ui.value = Ui.TimedOut
                        return@launch
                    }
                    is ShotWait.Phase.Waiting -> _ui.value = Ui.Waiting(p.progress, p.slow)
                }
                if (clock() - lastPull >= ShotWait.pollDelay(liveConnected()) && pulling?.isActive != true) {
                    lastPull = clock()
                    pulling = launch { store.sync() }
                }
                delay(250)
            }
        }
    }

    /** Puts the circled picture in the inbox (once) and wakes Claude. A second tap after a failed wake only wakes. */
    fun send(marks: List<Mark>) {
        val ready = _ui.value as? Ui.Ready ?: return
        val st = store.state.value
        val link = st.link ?: return
        val auth = store.auth() ?: return
        val routine = TepSpace.routine(st.docs) ?: return
        if (_send.value == SendState.Sending) return
        _send.value = SendState.Sending
        _canRetry.value = false
        scope.launch {
            try {
                val item = sent?.takeIf { sentMarks == marks } ?: run {
                    val screen = ready.shot.screen?.name
                    val (jpeg, w, h) = withContext(Dispatchers.Default) {
                        val c = Composite.render(ready.image, marks)
                        Triple(Composite.jpeg(c), c.width, c.height)
                    }
                    client.submit(link.space, auth, "phone", screen, jpeg, Marks.json(marks, w, h, screen)).also {
                        sent = it
                        sentMarks = marks
                    }
                }
                client.fire(routine, Marks.fireText(item.id, item.token, "phone", ready.shot.screen?.label, marks))
                sent = null
                sentMarks = null
                _send.value = SendState.Sent
            } catch (e: FeedbackException) {
                _send.value = SendState.Failed(failText(e))
                _canRetry.value = sent != null && e.retry
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _send.value = SendState.Failed("Versturen mislukt")
            }
        }
    }

    /** "Opnieuw": wake Claude again for the picture that is already in the inbox. */
    fun retry() {
        sentMarks?.let { send(it) }
    }

    companion object {
        /** The phone does not try again by itself (the tablet does), so a busy Claude gets a plain "tap again". */
        fun failText(e: FeedbackException): String {
            val m = e.message ?: return "Versturen mislukt"
            return if (m.startsWith("Claude is even druk")) "Claude is even druk. Tik over een minuut op Opnieuw." else m
        }
    }

    fun reset() {
        job?.cancel()
        job = null
        sent = null
        sentMarks = null
        _ui.value = Ui.Idle
        _send.value = SendState.Idle
        _canRetry.value = false
    }
}
