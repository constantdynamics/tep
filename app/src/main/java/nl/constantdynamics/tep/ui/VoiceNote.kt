package nl.constantdynamics.tep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.data.OrbitTidy
import nl.constantdynamics.tep.domain.OrbitPlus
import nl.constantdynamics.tep.feedback.SpeechInput
import nl.constantdynamics.tep.feedback.rememberSpeechInput
import java.time.LocalDate

private sealed interface Phase {
    object Listening : Phase
    data class Tidying(val raw: String) : Phase
    data class Review(val tidy: OrbitPlus.Tidy?, val note: String?) : Phase
    data class Saved(val kind: OrbitPlus.Kind) : Phase
}

/**
 * The microphone on Tep: speak a note for Orbit. The tablet turns speech into text itself; Orbit's "Opruimen"
 * (Claude, via the orbit-tidy function) tidies it and suggests a note, task or appointment. You choose what is saved,
 * and can still change the text first.
 */
@Composable
fun VoiceNote(
    onTidy: suspend (String) -> OrbitTidy.Result,
    onSave: (OrbitPlus.Kind, String, OrbitPlus.Tidy?) -> Boolean,
    onClose: () -> Unit,
    /** For a preview: start on the review with this text and suggestion, without listening. */
    preview: Pair<String, OrbitPlus.Tidy?>? = null,
) {
    val accent = Styles.Orbit.accent
    val speech = rememberSpeechInput()
    var phase by remember { mutableStateOf<Phase>(if (preview != null) Phase.Review(preview.second, null) else Phase.Listening) }
    var text by remember { mutableStateOf(preview?.first ?: "") }
    var saveError by remember { mutableStateOf<String?>(null) }

    fun listen() {
        phase = Phase.Listening
        speech.listen { heard -> phase = Phase.Tidying(heard) }
    }
    LaunchedEffect(Unit) { if (preview == null) listen() }

    LaunchedEffect(phase) {
        when (val p = phase) {
            is Phase.Tidying -> {
                text = p.raw
                phase = when (val r = onTidy(p.raw)) {
                    is OrbitTidy.Result.Ok -> {
                        text = r.tidy.text
                        Phase.Review(r.tidy, null)
                    }
                    is OrbitTidy.Result.Failed -> Phase.Review(null, r.message)
                }
            }
            is Phase.Saved -> {
                delay(1_800)
                onClose()
            }
            else -> {}
        }
    }

    fun save(kind: OrbitPlus.Kind, tidy: OrbitPlus.Tidy?) {
        if (onSave(kind, text, tidy)) phase = Phase.Saved(kind) else saveError = "Bewaren lukte niet: is Orbit nog gekoppeld?"
    }

    Box(Modifier.fillMaxSize().background(Tep.Bg)) {
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).size(64.dp)) {
            Icon(Icons.Filled.Close, "Sluiten", tint = Tep.Dim, modifier = Modifier.size(36.dp))
        }
        Column(
            Modifier.align(Alignment.Center).widthIn(max = 1100.dp).fillMaxWidth().padding(horizontal = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Inspreken voor Orbit", color = Tep.Dim, fontSize = 22.sp, fontFamily = TepFonts.Outfit)
            Spacer(Modifier.height(28.dp))
            when (val p = phase) {
                Phase.Listening -> Listening(speech, accent) { if (speech.listening) speech.stop() else listen() }
                is Phase.Tidying -> {
                    Text(p.raw, color = Tep.Text, fontSize = 30.sp, lineHeight = 40.sp, textAlign = TextAlign.Center, fontFamily = TepFonts.Outfit)
                    Spacer(Modifier.height(32.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                        Text("Opruimen met Claude…", color = Tep.Dim, fontSize = 20.sp)
                    }
                }
                is Phase.Review -> Review(p, text, { text = it.take(OrbitPlus.NOTE_MAX) }, accent, saveError, ::save) { listen() }
                is Phase.Saved -> {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Tep.Green, modifier = Modifier.size(96.dp))
                    Spacer(Modifier.height(18.dp))
                    val what = when (p.kind) {
                        OrbitPlus.Kind.NOTE -> "als notitie"
                        OrbitPlus.Kind.TASK -> "als taak"
                        OrbitPlus.Kind.APPOINTMENT -> "in de agenda"
                    }
                    Text("Bewaard in Orbit $what", color = Tep.Text, fontSize = 28.sp, fontFamily = TepFonts.Outfit)
                }
            }
        }
    }
}

@Composable
private fun Listening(speech: SpeechInput, accent: Color, onMic: () -> Unit) {
    val on = speech.listening
    Box(
        Modifier.size(170.dp).background(if (on) accent.copy(alpha = 0.16f) else Color(0xFF12141C), CircleShape)
            .border(3.dp, if (on) accent else Tep.Line, CircleShape).clickable(onClick = onMic),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (on) Icons.Filled.Stop else Icons.Filled.Mic, if (on) "Klaar met inspreken" else "Inspreken", tint = if (on) accent else Tep.Text, modifier = Modifier.size(72.dp))
    }
    Spacer(Modifier.height(32.dp))
    val shown = when {
        speech.partial.isNotEmpty() -> speech.partial
        on -> "Zeg wat je wilt onthouden…"
        else -> ""
    }
    Text(
        shown, color = if (speech.partial.isNotEmpty()) Tep.Text else Tep.Dim, fontSize = 30.sp, lineHeight = 40.sp,
        textAlign = TextAlign.Center, fontFamily = TepFonts.Outfit, modifier = Modifier.heightIn(min = 80.dp),
    )
    Spacer(Modifier.height(16.dp))
    val hint = speech.error ?: if (on) "Tik op de knop als je klaar bent." else "Tik op de microfoon om in te spreken."
    Text(hint, color = if (speech.error != null) Tep.Red else Tep.Faint, fontSize = 18.sp)
}

@Composable
private fun Review(
    p: Phase.Review,
    text: String,
    onText: (String) -> Unit,
    accent: Color,
    saveError: String?,
    save: (OrbitPlus.Kind, OrbitPlus.Tidy?) -> Unit,
    again: () -> Unit,
) {
    OutlinedTextField(
        value = text, onValueChange = onText,
        textStyle = TextStyle(color = Tep.Text, fontSize = 26.sp, lineHeight = 36.sp, fontFamily = TepFonts.Outfit),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent, unfocusedBorderColor = Tep.Line, cursorColor = accent),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp),
    )
    Spacer(Modifier.height(18.dp))
    val tidy = p.tidy
    val kind = tidy?.kind ?: OrbitPlus.Kind.NOTE
    if (tidy != null && kind != OrbitPlus.Kind.NOTE) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.fillMaxWidth().background(accent.copy(alpha = 0.10f), shape).border(1.dp, accent.copy(alpha = 0.45f), shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(if (kind == OrbitPlus.Kind.TASK) "Claude: dit lijkt een taak" else "Claude: dit lijkt een afspraak", color = accent, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            val wanneer = OrbitPlus.whenLabel(tidy.date, tidy.time, LocalDate.now())
            Text(listOfNotNull(tidy.title, wanneer).joinToString(" · "), color = Tep.Text, fontSize = 24.sp, fontFamily = TepFonts.Outfit)
        }
        Spacer(Modifier.height(18.dp))
    } else if (tidy != null) {
        Text("Claude: dit is een notitie.", color = Tep.Dim, fontSize = 17.sp)
        Spacer(Modifier.height(18.dp))
    }
    p.note?.let {
        Text("$it De tekst wordt gewoon als notitie bewaard.", color = Tep.Dim, fontSize = 17.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
    }
    val blank = text.isBlank()
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val primary = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B3A55), contentColor = Tep.Text)
        when (kind) {
            OrbitPlus.Kind.TASK -> Button({ save(OrbitPlus.Kind.TASK, tidy) }, enabled = !blank, colors = primary, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(60.dp)) {
                Text("Maak taak", fontSize = 20.sp)
            }
            OrbitPlus.Kind.APPOINTMENT -> Button({ save(OrbitPlus.Kind.APPOINTMENT, tidy) }, enabled = !blank, colors = primary, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(60.dp)) {
                Text("Zet in agenda", fontSize = 20.sp)
            }
            OrbitPlus.Kind.NOTE -> {}
        }
        val noteButton: @Composable () -> Unit = { Text("Bewaar als notitie", fontSize = 20.sp) }
        if (kind == OrbitPlus.Kind.NOTE) {
            Button({ save(OrbitPlus.Kind.NOTE, tidy) }, enabled = !blank, colors = primary, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(60.dp)) { noteButton() }
        } else {
            OutlinedButton({ save(OrbitPlus.Kind.NOTE, tidy) }, enabled = !blank, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(60.dp)) {
                Text("Bewaar als notitie", fontSize = 20.sp, color = Tep.Text)
            }
        }
        TextButton(onClick = again, modifier = Modifier.height(60.dp)) { Text("Opnieuw inspreken", fontSize = 18.sp, color = Tep.Dim) }
    }
    saveError?.let {
        Spacer(Modifier.height(12.dp))
        Text(it, color = Tep.Red, fontSize = 16.sp)
    }
}
