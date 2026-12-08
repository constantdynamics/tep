package nl.constantdynamics.tep.feedback

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Speech to text by the device itself (Android's recogniser, Dutch). Only the text is used: no audio is kept or sent.
 * Use [rememberSpeechInput]; call [listen] from the main thread.
 */
class SpeechInput internal constructor(private val context: Context) {
    var listening by mutableStateOf(false)
        private set
    /** The words heard so far while listening. */
    var partial by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        internal set

    private var recognizer: SpeechRecognizer? = null
    internal var askPermission: (() -> Unit)? = null
    private var pending: ((String) -> Unit)? = null

    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun listen(onText: (String) -> Unit) {
        error = null
        if (!available) {
            error = "Spraakherkenning ontbreekt op dit toestel."
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pending = onText
            askPermission?.invoke()
            return
        }
        start(onText)
    }

    internal fun permissionResult(granted: Boolean) {
        val p = pending
        pending = null
        if (granted && p != null) start(p) else if (!granted) error = "Geef Tep toegang tot de microfoon om in te spreken."
    }

    private fun start(onText: (String) -> Unit) {
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        partial = ""
        listening = true
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial = it }
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                listening = false
                partial = ""
                if (text.isNotBlank()) onText(text.trim()) else error = "Niets verstaan. Probeer het nog eens."
                release()
            }

            override fun onError(code: Int) {
                listening = false
                partial = ""
                error = when (code) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Niets verstaan. Probeer het nog eens."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Spraakherkenning heeft internet nodig."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Geef Tep toegang tot de microfoon om in te spreken."
                    else -> "Inspreken lukte niet."
                }
                release()
            }
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "nl-NL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        })
    }

    /** Stop listening now; what was heard is still delivered. */
    fun stop() {
        recognizer?.stopListening()
    }

    private fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    internal fun dispose() {
        recognizer?.cancel()
        release()
        listening = false
    }
}

@Composable
fun rememberSpeechInput(): SpeechInput {
    val context = LocalContext.current
    val input = remember { SpeechInput(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { input.permissionResult(it) }
    input.askPermission = { launcher.launch(Manifest.permission.RECORD_AUDIO) }
    DisposableEffect(input) { onDispose { input.dispose() } }
    return input
}
