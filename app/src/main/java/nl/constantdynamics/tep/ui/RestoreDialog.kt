package nl.constantdynamics.tep.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.data.RestoreUi
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceId

/**
 * "Apps terugkoppelen": the tablet asks, Tep op zak confirms (fingerprint, face or screen lock), then the tablet
 * pairs the apps with the links it kept in Tep's own space.
 */
@Composable
fun RestoreDialog(ui: RestoreUi, onAsk: (List<SourceId>) -> Unit, onClose: () -> Unit) {
    when (ui) {
        is RestoreUi.Offer -> {
            val chosen = remember(ui.apps) { mutableStateListOf<SourceId>().apply { addAll(ui.apps) } }
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(if (ui.apps.size == 1) "${ui.apps[0].label} terugkoppelen?" else "${ui.apps.size} apps terugkoppelen?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Tep op zak heeft de koppelingen bewaard van de apps die je eerder op de tablet had. Kies welke terug moeten; " +
                                "daarna bevestig je het op je telefoon.",
                            color = Tep.Dim, fontSize = 15.sp,
                        )
                        ui.apps.forEach { src ->
                            Row(
                                Modifier.fillMaxWidth().clickable { if (src in chosen) chosen.remove(src) else chosen.add(src) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = src in chosen, onCheckedChange = { v -> if (v) chosen.add(src) else chosen.remove(src) })
                                Text(src.label, color = Tep.Text, fontSize = 17.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onAsk(ui.apps.filter { it in chosen }) }, enabled = chosen.isNotEmpty()) { Text("Terugkoppelen") }
                },
                dismissButton = { TextButton(onClick = onClose) { Text("Niet nu") } },
            )
        }
        is RestoreUi.Waiting -> {
            val now by produceState(System.currentTimeMillis(), ui.id) {
                while (true) {
                    value = System.currentTimeMillis()
                    delay(1_000)
                }
            }
            val left = ui.until - now
            AlertDialog(
                onDismissRequest = {},
                title = { Text(if (left > 0) "Open Tep op zak om te bevestigen" else "Niet op tijd bevestigd") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(TepSpace.names(ui.apps), color = Tep.Text, fontSize = 17.sp)
                        if (left > 0) {
                            Text(
                                "Op je telefoon staat de vraag bovenaan in Tep op zak. Bevestig met je vingerafdruk, gezicht of schermvergrendeling.",
                                color = Tep.Dim, fontSize = 15.sp,
                            )
                            Text("Nog %d:%02d".format(left / 60_000, left / 1000 % 60), color = Tep.Faint, fontSize = 14.sp)
                        } else {
                            Text("De vraag is na 10 minuten vervallen. Probeer het opnieuw.", color = Tep.Dim, fontSize = 15.sp)
                        }
                    }
                },
                confirmButton = {
                    if (left <= 0) TextButton(onClick = { onClose(); onAsk(ui.apps) }) { Text("Opnieuw") }
                },
                dismissButton = { TextButton(onClick = onClose) { Text(if (left > 0) "Annuleer" else "Sluit") } },
            )
        }
        is RestoreUi.Busy -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Terugkoppelen…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(TepSpace.names(ui.apps), color = Tep.Dim, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp))
                }
            },
            confirmButton = {},
        )
        is RestoreUi.Done -> {
            // Started on the phone: the tablet only shows the outcome for a while.
            if (ui.fromPhone) LaunchedEffect(ui) {
                delay(30_000)
                onClose()
            }
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(if (ui.ok) "Teruggekoppeld" else "Terugkoppelen") },
                text = { Text(ui.text, color = if (ui.ok) Tep.Text else Tep.Dim, fontSize = 16.sp) },
                confirmButton = { TextButton(onClick = onClose) { Text("OK") } },
            )
        }
    }
}
