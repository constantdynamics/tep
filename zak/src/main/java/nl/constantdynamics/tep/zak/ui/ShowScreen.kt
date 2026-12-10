package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts

/** "Toon nu": the tablet shows the chosen screen right away (command SHOW). */
@Composable
fun ShowScreen(docs: SourceDocs, onBack: () -> Unit, onShow: (Screen) -> Unit) {
    val status = remember(docs) { TepSpace.status(docs) }
    val settings = remember(docs) { TepSpace.settings(docs, TepSettings()) }
    var sent by remember { mutableStateOf<Screen?>(null) }
    Page("Toon nu", onBack) {
        Hint("Tik op een scherm: de tablet laat het binnen een paar seconden zien en gaat daarna gewoon verder met de rij.")
        sent?.let { Hint("Verstuurd: de tablet toont zo ${it.label}.", Tep.Green) }
        // Memorytrimmert's screens come up by themselves, with a challenge; they cannot be shown on request.
        Screen.entries.filterNot { it.momentOnly }.forEach { s ->
            val now = status?.screen == s
            val off = settings?.screenOn(s) == false || settings?.weight(s.weightKey) == 0
            Row(
                Modifier.fillMaxWidth().background(Zak.Card, RoundedCornerShape(16.dp)).clickable { sent = s; onShow(s) }
                    .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(Styles.of(s).accent)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(s.label, color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 18.sp)
                    when {
                        now -> Text("nu te zien", color = Tep.Green, fontSize = 13.sp)
                        off -> Text("staat uit in de rij", color = Tep.Faint, fontSize = 13.sp)
                    }
                }
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Toon", tint = Tep.Faint)
            }
        }
    }
}
