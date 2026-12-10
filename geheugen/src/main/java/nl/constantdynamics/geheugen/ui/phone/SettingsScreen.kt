package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.constantdynamics.geheugen.ui.Mem
import nl.constantdynamics.geheugen.ui.Pill

@Composable
fun SettingsScreen(model: PhoneModel, actions: PhoneActions, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmUnpair by remember { mutableStateOf(false) }

    fun showCode() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                link = actions.pair()
            } catch (e: Exception) {
                error = e.message ?: "Koppelen lukte niet. Heb je internet?"
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Instellingen", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Section("Tep")
            Card {
                if (!model.paired && link == null) {
                    Title("Koppel met Tep", size = 20.sp)
                    Body(
                        "Tep laat je dan een paar keer per dag iets onthouden en vraagt het minuten later terug. Die resultaten zie je hier onder Voortgang, als 'Vasthouden'. Alles wordt versleuteld; alleen je telefoon en Tep hebben de sleutel.",
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Pill(if (busy) "Even geduld…" else "Toon QR-code", { showCode() }, enabled = !busy, primary = true, modifier = Modifier.padding(top = 14.dp))
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(if (model.syncError) Mem.Bad else Mem.Good, 10)
                        Text(
                            if (model.paired) "Gekoppeld met Tep" else "Klaar om te koppelen", color = Mem.Text, fontSize = 18.sp,
                            fontFamily = Mem.Font, modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    model.syncLine?.let { Body(it, color = if (model.syncError) Mem.Bad else Mem.Dim, size = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
                    link?.let { code ->
                        Box(
                            Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) { actions.qr(code, Modifier.size(240.dp)) }
                        Body(
                            "Op Tep: tik op het scherm → tandwiel → Koppelen met QR-code, en houd deze code voor de camera. Laat de code aan niemand anders zien: hij bevat de sleutel.",
                            color = Mem.Text, size = 15.sp, modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (link == null) Pill("Toon QR-code", { showCode() }, enabled = !busy, size = 15.sp)
                        else Pill("Verberg code", { link = null }, size = 15.sp)
                        if (model.paired) Pill("Nu bijwerken", actions.syncNow, size = 15.sp)
                    }
                    if (model.paired) {
                        if (!confirmUnpair) {
                            Pill("Ontkoppelen", { confirmUnpair = true }, size = 15.sp, modifier = Modifier.padding(top = 10.dp))
                        } else {
                            Body("Ontkoppelen? Je resultaten blijven op deze telefoon. Op Tep haal je Memorytrimmert daarna zelf weg.", color = Mem.Text, size = 14.sp, modifier = Modifier.padding(top = 12.dp))
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Pill("Annuleer", { confirmUnpair = false }, size = 15.sp)
                                Pill("Ontkoppel", { confirmUnpair = false; link = null; actions.unpair() }, primary = true, size = 15.sp)
                            }
                        }
                    }
                }
                error?.let { Body(it, color = Mem.Bad, size = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
            }

            Section("Hoe het werkt")
            Card {
                Body(
                    "Op je telefoon train je 'snel onthouden': iets zien en het een paar seconden later teruggeven. Elk spel past zich aan: twee keer goed is een stapje moeilijker, één keer fout een stapje terug. Zo oefen je steeds op je grens.",
                    color = Mem.Text, size = 15.sp,
                )
                Body(
                    "Op Tep train je 'vasthouden': Tep laat iets zien en vraagt het minuten later, met andere schermen ertussen. Gaat het goed, dan wordt de wachttijd langer en daarna komt er meer bij.",
                    color = Mem.Text, size = 15.sp, modifier = Modifier.padding(top = 10.dp),
                )
                Body(
                    "Eerlijk: je wordt vooral beter in deze taken en taken die erop lijken. De trucs uit de lessen neem je wel mee naar je dagelijks leven.",
                    size = 14.sp, modifier = Modifier.padding(top = 10.dp),
                )
            }

            Section("Over")
            Card {
                Text("Memorytrimmert ${model.version}", color = Mem.Text, fontSize = 17.sp, fontFamily = Mem.Font)
                val update = model.update
                if (update != null) {
                    Body("Versie ${update.version} staat klaar.", modifier = Modifier.padding(top = 4.dp))
                    Pill("Bijwerken", { actions.openUrl(update.url) }, primary = true, size = 15.sp, modifier = Modifier.padding(top = 10.dp))
                } else {
                    Body("Hoort bij Tep. Updates komen mee met Tep.", size = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
