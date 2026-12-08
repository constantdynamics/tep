package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.feedback.Mark
import nl.constantdynamics.tep.feedback.MarkEditor
import nl.constantdynamics.tep.feedback.SendState
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.zak.data.CircleFlow

const val NO_ROUTINE = "Stel eerst de Claude-koppeling in (Claude in het menu)."

/** "Omcirkel": ask the tablet for its screen, then circle and send with core's [MarkEditor]. */
@Composable
fun CircleScreen(
    ui: CircleFlow.Ui,
    send: SendState,
    canRetry: Boolean,
    hasRoutine: Boolean,
    onStart: () -> Unit,
    onSend: (List<Mark>) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    when (ui) {
        is CircleFlow.Ui.Ready -> {
            val image = remember(ui.image) { ui.image.asImageBitmap() }
            Column(Modifier.fillMaxSize().background(Tep.Bg)) {
                MarkEditor(
                    image = image, sendState = send, blocked = if (hasRoutine) null else NO_ROUTINE,
                    onSend = onSend, onClose = onClose, modifier = Modifier.weight(1f),
                )
                if (canRetry && send is SendState.Failed) {
                    Row(Modifier.fillMaxWidth().background(Zak.CardHi).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Het plaatje staat klaar; alleen Claude wekken lukte nog niet.", color = Tep.Dim, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        PrimaryButton("Opnieuw", onRetry, Modifier.width(140.dp))
                    }
                }
            }
        }
        else -> Page("Omcirkel", onClose) {
            Body("De tablet maakt een foto van wat hij nu laat zien. Daarop omcirkel je met je vinger wat je bedoelt, met een notitie per cirkel, en je stuurt het naar Claude.", Tep.Dim)
            if (!hasRoutine) Hint(NO_ROUTINE, Zak.Gold)
            when (ui) {
                is CircleFlow.Ui.Waiting -> {
                    Text(if (ui.slow) "Even geduld, de tablet is nog bezig…" else "De tablet maakt een schermafbeelding…", color = Tep.Text, fontSize = 17.sp)
                    LinearProgressIndicator(progress = { ui.progress }, color = Tep.Blue, trackColor = Zak.CardHi, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    SecondaryButton("Stop", onClose)
                }
                CircleFlow.Ui.TimedOut -> {
                    Body("De tablet antwoordt niet. Staat hij aan en heeft hij internet?", Tep.Red)
                    PrimaryButton("Probeer opnieuw", onStart, icon = Icons.Rounded.Draw)
                }
                is CircleFlow.Ui.Failed -> {
                    ErrorText(ui.message)
                    PrimaryButton("Probeer opnieuw", onStart, icon = Icons.Rounded.Draw)
                }
                else -> PrimaryButton("Omcirkel wat de tablet nu laat zien", onStart, icon = Icons.Rounded.Draw)
            }
        }
    }
}
