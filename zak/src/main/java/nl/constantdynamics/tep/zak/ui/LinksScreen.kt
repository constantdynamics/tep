package nl.constantdynamics.tep.zak.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import nl.constantdynamics.tep.zak.data.PairLink

/** A pairing or unpairing sent to the tablet and not yet seen in its status. */
data class LinkPending(val pair: Boolean, val at: Long)

/** What a pending (un)pairing looks like now, given what the tablet last reported; null when it is done. */
fun pendingText(p: LinkPending, a: TepSpace.AppStatus?, statusAt: Long, now: Long): String? {
    val answered = statusAt >= p.at
    return when {
        p.pair && a?.paired == true && answered -> null
        !p.pair && a?.paired != true && answered -> null
        p.pair && answered && a?.error != null -> a.error
        now - p.at > 60_000 -> "De tablet heeft nog niet gereageerd. Staat hij aan en heeft hij internet?"
        p.pair -> "Verstuurd. De tablet koppelt…"
        else -> "Verstuurd. De tablet ontkoppelt…"
    }
}

/** "Koppelingen": the apps on the tablet. The tablet does the (un)pairing; the phone only passes the code on. */
@Composable
fun LinksScreen(
    docs: SourceDocs,
    now: Long,
    onBack: () -> Unit,
    onPair: (String) -> Unit,
    onUnpair: (SourceId) -> Unit,
    onSyncAll: () -> Unit,
    onRestore: (List<SourceId>) -> Unit,
    onRestoreAnswer: (String, Boolean) -> Unit,
) {
    val status = remember(docs) { TepSpace.status(docs) }
    val saved = remember(docs) { TepSpace.links(docs).keys.let { k -> TABLET_APPS.filter { it in k } } }
    val restore = remember(docs, now) { TepSpace.currentRestore(docs, now) }
    val check = rememberUserCheck()
    var pickRestore by remember { mutableStateOf(false) }
    var closedRestore by remember { mutableStateOf<String?>(null) }
    val pending = remember { mutableStateMapOf<SourceId, LinkPending>() }
    var pairFor by remember { mutableStateOf<SourceId?>(null) }
    var askUnpair by remember { mutableStateOf<SourceId?>(null) }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var synced by remember { mutableLongStateOf(0L) }

    fun submit(text: String) {
        when (val p = PairLink.parseForTablet(text)) {
            is PairLink.ForTablet.Bad -> error = p.why
            is PairLink.ForTablet.Ok -> {
                onPair(p.text)
                pending[p.app] = LinkPending(true, System.currentTimeMillis())
                pairFor = null
                code = ""
                error = null
            }
        }
    }

    val scan = rememberLauncherForActivityResult(ScanContract()) { res -> res.contents?.let { submit(it) } }

    Page("Koppelingen", onBack) {
        Hint("De tablet koppelt de apps zelf. Scan hier de koppelcode van een app; je telefoon geeft hem versleuteld door, en binnen een paar seconden zie je hier of het gelukt is.")
        if (status == null) Hint("De tablet heeft nog niets laten weten, dus de stand hieronder is onbekend.", Zak.Gold)
        TABLET_APPS.forEach { src ->
            val a = status?.apps?.firstOrNull { it.id == src.id }
            val p = pending[src]
            val pText = p?.let { pendingText(it, a, status?.at ?: 0, now) }
            LaunchedEffect(p, pText) { if (p != null && pText == null) pending.remove(src) }
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(if (a?.paired == true) Styles.of(src).accent else Tep.Faint)
                    Text(src.label, color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 19.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
                }
                Text(
                    pText ?: appLine(a, now).replaceFirstChar { it.uppercase() },
                    color = if (pText == null && a?.error != null) Tep.Red else if (pText != null) Zak.Gold else Tep.Dim, fontSize = 14.sp,
                )
                if (a?.paired == true) {
                    SecondaryButton("Ontkoppel", { askUnpair = src }, enabled = p == null, color = Tep.Red)
                } else {
                    PrimaryButton("Koppel", { pairFor = src; code = ""; error = null }, enabled = p == null)
                }
            }
        }
        Section("Alles opnieuw koppelen")
        if (saved.isEmpty()) {
            Hint("Nog geen koppelingen bewaard. De tablet bewaart ze versleuteld in Tep (vanaf Tep 1.5.0) zodra hij met Tep op zak gekoppeld is.")
        } else {
            Hint(
                "Is de tablet opnieuw geïnstalleerd? Koppel eerst de tablet met Tep op zak; daarna koppel je hier ${TepSpace.names(saved)} " +
                    "in één keer terug. De tablet bewaart die koppelingen versleuteld in Tep.",
            )
            restore?.takeIf { it.id != closedRestore }?.let { r -> RestoreCard(r, now, check, onRestoreAnswer) { closedRestore = r.id } }
            PrimaryButton("Koppel alles opnieuw", { pickRestore = true }, enabled = restore?.let { it.waiting(now) || it.approved(now) } != true, icon = Icons.Rounded.Restore)
        }

        Section("Alles bijwerken")
        Hint("Laat de tablet nu bij alle apps kijken of er iets nieuws is.")
        SecondaryButton("Laat de tablet alles bijwerken", { onSyncAll(); synced = System.currentTimeMillis() }, icon = Icons.Rounded.Sync)
        if (synced > 0) Hint("Verstuurd.", Tep.Green)
    }

    pairFor?.let { src ->
        AlertDialog(
            onDismissRequest = { pairFor = null },
            containerColor = Zak.CardHi,
            title = { Text("${src.label} koppelen", color = Tep.Text, fontFamily = TepFonts.Outfit) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(howTo(src), color = Tep.Dim, fontSize = 15.sp, lineHeight = 21.sp)
                    PrimaryButton("Scan de QR-code", { scan.launch(scanOptions("Scan de koppelcode van ${src.label}")) }, icon = Icons.Rounded.QrCodeScanner)
                    Field(code, { code = it }, if (src == SourceId.ORBIT) "Of typ de code (XXXX-XXXX)" else "Of plak de koppellink", singleLine = true)
                    ErrorText(error)
                }
            },
            confirmButton = { TextButton(onClick = { submit(code) }, enabled = code.isNotBlank()) { Text("Stuur naar de tablet", color = Tep.Text) } },
            dismissButton = { TextButton(onClick = { pairFor = null }) { Text("Annuleer", color = Tep.Dim) } },
        )
    }
    if (pickRestore) {
        val paired = status?.apps?.filter { it.paired }?.mapNotNull { SourceId.byId(it.id) }?.toSet() ?: emptySet()
        RestorePicker(saved, paired, onPick = { apps ->
            pickRestore = false
            check.ask("Apps terugkoppelen", TepSpace.names(apps)) { onRestore(apps) }
        }, onDismiss = { pickRestore = false })
    }
    askUnpair?.let { src ->
        Confirm(
            "${src.label} ontkoppelen?",
            "De tablet stopt met ${src.label} en vergeet wat hij ervan weet. In de app zelf verandert niets.",
            "Ontkoppel",
            {
                onUnpair(src)
                pending[src] = LinkPending(false, System.currentTimeMillis())
                askUnpair = null
            },
            { askUnpair = null },
        )
    }
}

/** Where each app shows its pairing code. */
fun howTo(src: SourceId): String = when (src) {
    SourceId.ORBIT -> "Open Orbit: Meer → Apparaten koppelen → Toon mijn QR-code. Scan die, of typ de code van 8 tekens. De code werkt maar even, dus doe het meteen."
    SourceId.HABITRACER -> "Open HabitRacer: Instellingen → blok Tep → Koppel met Tep → Zet in de cloud → Toon QR-code, en scan hem."
    SourceId.HABITBATTLE -> "Open Habit Battle: Instellingen → Tep-dashboard → Koppelen met Tep → Toon QR-code, en scan hem."
    SourceId.DHD -> "Open Daily Happy Drawing: Instellingen → Tep-dashboard → Delen met Tep → Toon QR-code, en scan hem."
    SourceId.POWERBOOSTER -> "Open Power Booster: Instellingen → Tablet (Tep) → Koppel met Tep → Toon QR-code. Staat Power Booster op deze telefoon, scan de code dan met de tablet zelf: tandwiel → Koppelen met QR-code."
    SourceId.MEMORYTRIMMERT -> "Open Memorytrimmert: tandwiel → Koppel met Tep → Toon QR-code. Staat Memorytrimmert op deze telefoon, scan de code dan met de tablet zelf: tandwiel → Koppelen met QR-code."
    SourceId.FFEERDER -> "Open Ffeerder: Profiel → Tep → Toon QR-code. Staat Ffeerder op deze telefoon, scan de code dan met de tablet zelf: tandwiel → Koppelen met QR-code."
    SourceId.TEP -> ""
}

