package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts

/** Minutes left until [until] for a line like "nog 7 min". */
fun minutesLeft(until: Long, now: Long): Int = ((until - now + 59_999) / 60_000).toInt().coerceAtLeast(1)

/**
 * A request to pair the apps again, as the phone shows it: the tablet's question (with Bevestig and Weiger),
 * "the tablet is pairing them", or how it went. [onAnswer] only runs after the phone's lock check for a yes.
 */
@Composable
fun RestoreCard(r: TepSpace.Restore, now: Long, check: UserCheck, onAnswer: (String, Boolean) -> Unit, onClose: () -> Unit) {
    Card {
        when {
            r.waiting(now) -> {
                Text("De tablet vraagt om apps terug te koppelen", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 19.sp)
                Body(TepSpace.names(r.apps))
                Hint(
                    "Bevestig alleen als jij dit net op de tablet hebt gevraagd. Je bevestigt met je vingerafdruk, gezicht of " +
                        "schermvergrendeling. De vraag vervalt over ${minutesLeft(r.at + TepSpace.RESTORE_TTL_MS, now)} min.",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(
                        "Bevestig",
                        { check.ask("Apps terugkoppelen", TepSpace.names(r.apps)) { onAnswer(r.id, true) } },
                        Modifier.weight(1f),
                    )
                    SecondaryButton("Weiger", { onAnswer(r.id, false) }, Modifier.weight(1f))
                }
            }
            r.approved(now) -> {
                Text("Terugkoppelen", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 19.sp)
                Body(TepSpace.names(r.apps))
                Hint(
                    if (r.fromPhone) "Verstuurd. De tablet koppelt ze zodra hij met Tep op zak gekoppeld is en internet heeft (binnen 10 minuten)."
                    else "Bevestigd. De tablet koppelt ze nu…",
                    Zak.Gold,
                )
            }
            else -> {
                Text("Terugkoppelen", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 19.sp)
                Body(r.result ?: "Klaar.")
                SecondaryButton("Sluit", onClose)
            }
        }
    }
}

/** "Koppel alles opnieuw": which kept apps the tablet should pair again (the ones it does not have yet are ticked). */
@Composable
fun RestorePicker(saved: List<SourceId>, paired: Set<SourceId>, onPick: (List<SourceId>) -> Unit, onDismiss: () -> Unit) {
    val chosen = remember(saved) { mutableStateListOf<SourceId>().apply { addAll(saved.filter { it !in paired }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zak.CardHi,
        title = { Text("Alles opnieuw koppelen", color = Tep.Text, fontFamily = TepFonts.Outfit) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "De tablet koppelt deze apps met de koppelingen die hij eerder versleuteld in Tep heeft bewaard. Je bevestigt met je vingerafdruk, gezicht of schermvergrendeling.",
                    color = Tep.Dim, fontSize = 15.sp, lineHeight = 21.sp,
                )
                saved.forEach { src ->
                    Row(
                        Modifier.fillMaxWidth().clickable { if (src in chosen) chosen.remove(src) else chosen.add(src) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = src in chosen, onCheckedChange = { v -> if (v) chosen.add(src) else chosen.remove(src) },
                            colors = CheckboxDefaults.colors(checkedColor = Tep.Blue, uncheckedColor = Tep.Dim),
                        )
                        Text(src.label + if (src in paired) " (al gekoppeld)" else "", color = Tep.Text, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(saved.filter { it in chosen }) }, enabled = chosen.isNotEmpty()) { Text("Koppel", color = Tep.Text) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleer", color = Tep.Dim) } },
    )
}
