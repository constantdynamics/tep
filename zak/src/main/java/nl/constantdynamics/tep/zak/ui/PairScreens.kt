package nl.constantdynamics.tep.zak.ui

import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.constantdynamics.tep.sync.Link
import nl.constantdynamics.tep.sync.PairException
import nl.constantdynamics.tep.sync.SyncException
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import nl.constantdynamics.tep.zak.data.PairLink

/** How long the pairing QR code stays on screen (PROTOCOL.md §5). */
private const val QR_SECONDS = 120

fun scanOptions(prompt: String): ScanOptions = ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
    .setOrientationLocked(false).setPrompt(prompt)

/** First run: make the Tep space ("Koppel met je tablet") or join an existing one ("Ik heb al een koppeling"). */
@Composable
fun WelcomeScreen(onCreate: suspend () -> Unit, onJoin: suspend (String) -> Unit) {
    var joining by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var linkText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun run(label: String, block: suspend () -> Unit) {
        error = null
        busy = label
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: PairException) {
                error = e.message
            } catch (e: SyncException) {
                error = e.message ?: "Geen verbinding"
            } catch (e: Exception) {
                error = "Dat lukte niet. Heb je internet?"
            } finally {
                busy = null
            }
        }
    }

    val scan = rememberLauncherForActivityResult(ScanContract()) { res ->
        res.contents?.let { text ->
            linkText = text
            run("Koppelen…") { onJoin(text) }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Tep.Bg).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(64.dp).background(Zak.Gold.copy(alpha = 0.16f), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Rounded.TabletAndroid, null, tint = Zak.Gold, modifier = Modifier.size(34.dp))
        }
        Text("Tep op zak", color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 34.sp)
        Body("Met Tep op zak regel je Tep op je tablet vanaf je telefoon: teksten, foto's, instellingen en feedback aan Claude.", Tep.Dim)
        Spacer(Modifier.height(12.dp))
        if (!joining) {
            PrimaryButton("Koppel met je tablet", { run("Even een plek maken…") { onCreate() } }, enabled = busy == null, icon = Icons.Rounded.QrCode2)
            Hint("Je telefoon maakt een versleutelde plek in de cloud. Daarna scant je tablet een QR-code, en zijn ze gekoppeld.")
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Ik heb al een koppeling", { joining = true; error = null }, enabled = busy == null)
            Hint("Bijvoorbeeld als je een nieuwe telefoon hebt.")
        } else {
            Section("Ik heb al een koppeling")
            Body("Toon op je oude telefoon de QR-code (Je tablet → Toon de QR-code) en scan hem hier. Of plak de koppellink.", Tep.Dim)
            PrimaryButton("Scan de QR-code", { scan.launch(scanOptions("Scan de QR-code van Tep op zak")) }, enabled = busy == null, icon = Icons.Rounded.QrCodeScanner)
            Field(linkText, { linkText = it.trim() }, "Of plak de link (tep://koppel?…)", singleLine = true)
            SecondaryButton("Koppel", { run("Koppelen…") { onJoin(linkText) } }, enabled = busy == null && linkText.isNotBlank())
            TextButton(onClick = { joining = false; error = null }) { Text("Terug", color = Tep.Dim) }
        }
        busy?.let { BusyRow(it) }
        ErrorText(error)
    }
}

@Composable
fun BusyRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        CircularProgressIndicator(Modifier.size(22.dp), color = Tep.Dim, strokeWidth = 2.dp)
        Text(text, color = Tep.Dim, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp))
    }
}

/**
 * "Je tablet": the pairing QR code (only after a deliberate tap, for two minutes, never in screenshots) and
 * unpairing this phone.
 */
@Composable
fun TabletScreen(link: Link, first: Boolean, onBack: () -> Unit, onUnpair: suspend (wipeCloud: Boolean) -> Unit, startShown: Boolean = false) {
    var shown by remember { mutableStateOf(startShown) }
    var left by remember { mutableIntStateOf(QR_SECONDS) }
    var askUnpair by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // While the code is on screen: no screenshots or screen recording, and it hides itself after two minutes.
    DisposableEffect(shown) {
        val window = context.findActivity()?.window
        if (shown) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        left = QR_SECONDS
        while (left > 0) {
            delay(1_000)
            left--
        }
        shown = false
    }
    // Leaving the app hides it too.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) shown = false }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    Page(if (first) "Nu je tablet nog" else "Je tablet", onBack) {
        if (first) Body("Gelukt: Tep op zak heeft een versleutelde plek. Laat je tablet nu deze QR-code scannen.", Tep.Dim)
        Card {
            Text("Koppel met je tablet", color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 19.sp)
            Hint("Tik op de tablet op het tandwiel → Koppelen met QR-code, en houd de camera van de tablet boven deze code.")
            if (shown) {
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    QrCode(PairLink.build(link.space, link.master), Modifier.widthIn(max = 320.dp).fillMaxWidth())
                }
                Text(
                    "Laat alleen je eigen tablet deze code scannen.", color = Zak.Gold, fontSize = 15.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Hint("Verdwijnt over ${left / 60}:${"%02d".format(left % 60)}.")
                SecondaryButton("Verberg de code", { shown = false })
            } else {
                PrimaryButton("Toon de QR-code", { shown = true }, icon = Icons.Rounded.QrCode2)
                Hint("In de code zit de sleutel van je gegevens. Hij staat twee minuten in beeld.")
            }
        }
        Hint("Nieuwe telefoon? Kies daar \"Ik heb al een koppeling\" en scan deze code.")

        Section("Ontkoppelen")
        Hint("Haalt de koppeling van deze telefoon. Je kiest of de gegevens in de cloud blijven staan.")
        SecondaryButton("Ontkoppel", { askUnpair = true }, icon = Icons.Rounded.LinkOff, color = Tep.Red, enabled = !busy)
        if (busy) BusyRow("Ontkoppelen…")
        ErrorText(error)
    }

    if (askUnpair) {
        AlertDialog(
            onDismissRequest = { askUnpair = false },
            containerColor = Zak.CardHi,
            title = { Text("Ontkoppelen", color = Tep.Text, fontFamily = TepFonts.Outfit) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Alleen op deze telefoon: de tablet houdt je teksten en foto's.", color = Tep.Dim, fontSize = 15.sp)
                    Text(
                        "Ook de cloudkopie wissen: alles verdwijnt uit de cloud. De tablet laat zien wat hij al had en meldt dat de koppeling niet meer werkt; ontkoppel hem daar ook om het te wissen.",
                        color = Tep.Dim, fontSize = 15.sp,
                    )
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        askUnpair = false
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                onUnpair(false)
                            } catch (e: Exception) {
                                error = "Ontkoppelen lukte niet."
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text("Alleen op deze telefoon", color = Tep.Text) }
                    TextButton(onClick = {
                        askUnpair = false
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                onUnpair(true)
                            } catch (e: SyncException) {
                                error = (e.message ?: "Geen verbinding") + ". De cloudkopie is niet gewist; er is niets veranderd."
                            } catch (e: Exception) {
                                error = "Ontkoppelen lukte niet."
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text("Ook de cloudkopie wissen", color = Tep.Red) }
                    TextButton(onClick = { askUnpair = false }) { Text("Annuleer", color = Tep.Dim) }
                }
            },
        )
    }
}
