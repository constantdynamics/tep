package nl.constantdynamics.tep.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.data.SourceStatus
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.data.TepState
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.domain.hm
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.system.BatteryState
import nl.constantdynamics.tep.system.Update
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

sealed interface PairUi {
    data object Idle : PairUi
    data class Busy(val text: String) : PairUi
    data class Failed(val text: String) : PairUi
    data class Done(val text: String) : PairUi
}

class SettingsActions(
    val update: ((TepSettings) -> TepSettings) -> Unit,
    val scanQr: () -> Unit,
    val pairText: (String) -> Unit,
    val unpair: (SourceId) -> Unit,
    val lanAddress: () -> String? = { null },
    /** Opens "apps terugkoppelen" (links kept in Tep's own space). */
    val restore: () -> Unit,
    val syncNow: () -> Unit,
    val checkUpdate: () -> Unit,
    val openUpdate: () -> Unit,
    val requestAdmin: () -> Unit,
    val requestExactAlarms: () -> Unit,
    val close: () -> Unit,
)

@Composable
fun SettingsScreen(
    state: TepState,
    pair: PairUi,
    onPairDismiss: () -> Unit,
    battery: BatteryState?,
    update: Update?,
    version: String,
    adminActive: Boolean,
    canExactAlarm: Boolean,
    nextWake: LocalDateTime?,
    a: SettingsActions,
) {
    val s = state.settings
    Column(Modifier.fillMaxSize().background(Tep.Bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = a.close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Terug", tint = Tep.Text) }
            Text("Instellingen", color = Tep.Text, fontSize = 28.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 40.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                Section("Apps")
                SourceId.entries.forEach { src -> AppCard(src, state, a) }
                TijdlijnCard(state, a)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = a.scanQr) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("  Koppelen met QR-code")
                    }
                    OutlinedButton(onClick = a.syncNow) { Text("Nu bijwerken") }
                }
                OrbitCodeField(a.pairText)
                val restorable = remember(state.links, state.docs) {
                    if (!state.paired(SourceId.TEP)) emptyList()
                    else TepSpace.links(state.docs[SourceId.TEP] ?: SourceDocs()).keys.filter { !state.paired(it) }.sortedBy { it.ordinal }
                }
                if (restorable.isNotEmpty()) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Tep op zak bewaart de koppeling van ${TepSpace.names(restorable)}.",
                            color = Tep.Dim, fontSize = 14.sp, modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(onClick = a.restore) { Text("Terugkoppelen") }
                    }
                }
                Hint("Toon in de app op je telefoon de koppel-QR-code (zie de README) en scan hem hier. Orbit: Meer → Apparaten koppelen → Toon mijn QR-code; scan die of typ de code van 8 tekens. Power Booster: Instellingen → Tablet (Tep) → Koppel met Tep; dat werkt alleen in je wifi thuis.")

                Section("Rotatie")
                LabeledSlider("Tijd per scherm", intervalLabel(s.intervalSec), INTERVALS.indexOfClosest(s.intervalSec).toFloat(), 0f..(INTERVALS.size - 1).toFloat(), INTERVALS.size - 2) { v ->
                    a.update { it.copy(intervalSec = INTERVALS[v.toInt()]) }
                }
                LabeledSlider("Overvloeien", "%.1f s".format(s.fadeSec).replace('.', ','), s.fadeSec, 1f..4f, 5) { v -> a.update { it.copy(fadeSec = v) } }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                Section("Schermtijden")
                Toggle("Scherm volgens tijden aan en uit", null, s.scheduleOn) { v -> a.update { it.copy(scheduleOn = v) } }
                if (s.scheduleOn) {
                    TimeStepper("Aan om", s.onMin) { m -> a.update { it.copy(onTime = hm(m)) } }
                    TimeStepper("Uit om", s.offMin) { m -> a.update { it.copy(offTime = hm(m)) } }
                    Toggle("Weekend uit", null, s.weekendOff) { v -> a.update { it.copy(weekendOff = v) } }
                    Toggle("Vanzelf aangaan op de begintijd", if (s.autoWake && !canExactAlarm) "Geef Tep toestemming voor wekkers (tik hier)" else nextWake?.let { "Volgende keer: ${it.format(DateTimeFormatter.ofPattern("EEEE d MMM HH:mm", java.util.Locale("nl")))}" }, s.autoWake) { v ->
                        a.update { it.copy(autoWake = v) }
                        if (v && !canExactAlarm) a.requestExactAlarms()
                    }
                    Toggle(
                        "Scherm vergrendelen op de eindtijd",
                        if (s.lockWhenOff && !adminActive) "Tep heeft hiervoor apparaatbeheer nodig (tik hier)" else "Anders gaat het scherm uit na de time-out van de tablet",
                        s.lockWhenOff,
                    ) { v ->
                        a.update { it.copy(lockWhenOff = v) }
                        if (v && !adminActive) a.requestAdmin()
                    }
                }
                PauseRow(s, a)

                Section("Scherm")
                LabeledSlider("Helderheid", "${(s.brightness * 100).toInt()}%", s.brightness, 0.02f..1f, 0) { v -> a.update { it.copy(brightness = v) } }
                Toggle("Pixelverschuiving", "Het beeld schuift elke twee minuten een paar pixels; zo staat niets uren stil", s.pixelShift) { v -> a.update { it.copy(pixelShift = v) } }

                Section("Accu")
                LabeledSlider("Waarschuwen vanaf", "${s.batteryThreshold}%", s.batteryThreshold.toFloat(), 5f..50f, 8) { v -> a.update { it.copy(batteryThreshold = v.toInt()) } }
                Hint(battery?.let { "Nu ${it.percent}%" + if (it.charging) ", laadt op" else "" } ?: "")

                Section("Overig")
                Toggle("Demo", "Voorbeeldgegevens voor apps die nog niet gekoppeld zijn", s.demo) { v -> a.update { it.copy(demo = v) } }
                PinRow(s, a)
                Section("Over Tep")
                Hint("Versie $version")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (update != null) Button(onClick = a.openUpdate) { Text("Download versie ${update.version}") }
                    else OutlinedButton(onClick = a.checkUpdate) { Text("Zoek naar update") }
                }
            }
        }
    }
    when (pair) {
        PairUi.Idle -> {}
        is PairUi.Busy -> AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text("Koppelen") }, text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Text(pair.text, modifier = Modifier.padding(start = 16.dp))
            }
        })
        is PairUi.Failed -> AlertDialog(onDismissRequest = onPairDismiss, confirmButton = { TextButton(onClick = onPairDismiss) { Text("OK") } }, title = { Text("Niet gelukt") }, text = { Text(pair.text) })
        is PairUi.Done -> AlertDialog(onDismissRequest = onPairDismiss, confirmButton = { TextButton(onClick = onPairDismiss) { Text("Fijn") } }, title = { Text("Gekoppeld") }, text = { Text(pair.text) })
    }
}

private val INTERVALS = listOf(15, 30, 45, 60, 90, 120, 180, 240, 300, 420, 600, 900, 1200, 1800)

private fun List<Int>.indexOfClosest(v: Int) = indices.minByOrNull { kotlin.math.abs(this[it] - v) } ?: 0

private fun intervalLabel(sec: Int) = when {
    sec < 60 -> "$sec s"
    sec % 60 == 0 -> "${sec / 60} min"
    else -> "${sec / 60} min ${sec % 60} s"
}

@Composable
private fun Section(title: String) {
    Text(title, color = Tep.Blue, fontSize = 18.sp, modifier = Modifier.padding(top = 28.dp, bottom = 8.dp))
}

@Composable
private fun Hint(text: String) {
    if (text.isNotEmpty()) Text(text, color = Tep.Dim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Tep.Text, fontSize = 17.sp)
            if (sub != null) Text(sub, color = Tep.Dim, fontSize = 13.sp)
        }
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun LabeledSlider(title: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(title, color = Tep.Text, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(value, color = Tep.Dim, fontSize = 17.sp)
        }
        Slider(value = v.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun TimeStepper(title: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Tep.Text, fontSize = 17.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onChange(Math.floorMod(minutes - 15, 1440)) }) { Text("−") }
        Text(hm(minutes), color = Tep.Text, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 16.dp))
        OutlinedButton(onClick = { onChange(Math.floorMod(minutes + 15, 1440)) }) { Text("+") }
    }
}

@Composable
private fun AppCard(src: SourceId, state: TepState, a: SettingsActions) {
    val s = state.settings
    val style = Styles.of(src)
    val paired = state.paired(src)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).background(style.card, RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(style.accent, RoundedCornerShape(5.dp)))
            Text(src.label, color = Tep.Text, fontSize = 19.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
            if (paired) TextButton(onClick = { a.unpair(src) }) { Text("Ontkoppelen", color = Tep.Dim) }
        }
        Text(statusLine(paired, state.status[src], s.demo), color = if (state.status[src]?.error != null) Tep.Red else Tep.Dim, fontSize = 13.sp)
        if (src == SourceId.POWERBOOSTER && paired) {
            val address = remember { a.lanAddress() }
            Text(
                if (address != null) "Adres in je wifi: $address. Vindt je telefoon Tep niet vanzelf, typ dit dan in Power Booster bij Instellingen → Tablet (Tep)."
                else "Tep is nu niet verbonden met wifi.",
                color = Tep.Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (src == SourceId.TEP) {
            // Tep op zak brings two screens of its own, each with its own "how often" (0 = off).
            Text(
                if (paired) "Teksten, foto's, instellingen en omcirkelen vanaf je telefoon." else "Koppel de telefoon-app Tep op zak: scan de QR-code die hij laat zien.",
                color = Tep.Dim, fontSize = 13.sp,
            )
            Screen.entries.filter { it.source == src && it != Screen.TIJDLIJN }.forEach { sc ->
                LabeledSlider(sc.label, WEIGHT_LABELS[s.weight(sc.weightKey)], s.weight(sc.weightKey).toFloat(), 0f..5f, 4) { v ->
                    a.update { it.withWeight(sc.weightKey, v.toInt()) }
                }
            }
            return@Column
        }
        if (src == SourceId.MEMORYTRIMMERT) {
            // Not in the rotation: a number of challenges a day, each "Onthoud dit" and minutes later "Wat was het?".
            Text(
                if (paired) "Een paar keer per dag iets onthouden en het minuten later teruggeven. Je voortgang zie je in de app."
                else "Koppel de telefoon-app Memorytrimmert: daar staat bij Instellingen → Koppel met Tep een QR-code.",
                color = Tep.Dim, fontSize = 13.sp,
            )
            LabeledSlider("Uitdagingen per dag", if (s.memoryPerDay == 0) "uit" else "${s.memoryPerDay}", s.memoryPerDay.toFloat(), 0f..16f, 15) { v ->
                a.update { it.copy(memoryPerDay = Math.round(v)) }
            }
            return@Column
        }
        if (src == SourceId.FFEERDER) {
            Text(
                if (paired) "Elke keer een andere tip uit je onderwerpen; de eerste van de dag is je tip van vandaag. Bewaar en Niet interessant gaan naar je telefoon."
                else "Laat tips zien uit alle onderwerpen. Koppel de telefoon-app Ffeerder (Profiel → Tep → Toon QR-code) voor jouw onderwerpen en wat je bewaart.",
                color = Tep.Dim, fontSize = 13.sp,
            )
        }
        LabeledSlider("Hoe vaak", WEIGHT_LABELS[s.weight(src)], s.weight(src).toFloat(), 0f..5f, 4) { v -> a.update { it.withWeight(src, v.toInt()) } }
        val screens = Screen.entries.filter { it.source == src }
        if (screens.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                screens.forEach { sc ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = s.screenOn(sc), onCheckedChange = { v -> a.update { it.withScreen(sc, v) } })
                        Text(sc.label.substringAfter("· "), color = Tep.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        if (src == SourceId.ORBIT || src == SourceId.HABITRACER || src == SourceId.HABITBATTLE || src == SourceId.POWERBOOSTER) {
            Toggle(
                when (src) {
                    SourceId.ORBIT -> "Afspraak of taak over 10 min naar voren"
                    SourceId.HABITRACER -> "Racescherm naar voren als een spookauto je inhaalt"
                    SourceId.HABITBATTLE -> "Verrassingscheck naar voren"
                    else -> "Moment als banner linksboven, van vlak ervoor tot je het afvinkt"
                },
                null, s.momentsFor(src),
            ) { v -> a.update { it.withMoments(src, v) } }
        }
    }
}

/** HistoRoads (the Tijdlijn) needs no app or phone: only its own "how often". Its filters are set on the screen itself. */
@Composable
private fun TijdlijnCard(state: TepState, a: SettingsActions) {
    val s = state.settings
    val style = Styles.of(Screen.TIJDLIJN)
    val key = Screen.TIJDLIJN.weightKey
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).background(style.card, RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(style.accent, RoundedCornerShape(5.dp)))
            Text(Screen.TIJDLIJN.label, color = Tep.Text, fontSize = 19.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
        }
        Text(
            "Elke keer een stukje geschiedenis om in rond te kijken. Zit in Tep zelf, zonder koppeling. Filters zet je op het scherm met de knop Filters. Iconen: game-icons.net (CC BY 3.0).",
            color = Tep.Dim, fontSize = 13.sp,
        )
        LabeledSlider("Hoe vaak", WEIGHT_LABELS[s.weight(key)], s.weight(key).toFloat(), 0f..5f, 4) { v -> a.update { it.withWeight(key, v.toInt()) } }
    }
}

private val WEIGHT_LABELS = listOf("nooit", "zelden", "af en toe", "gewoon", "vaak", "heel vaak")

private fun statusLine(paired: Boolean, st: SourceStatus?, demo: Boolean): String = when {
    !paired -> if (demo) "Niet gekoppeld · demo" else "Niet gekoppeld"
    st?.syncing == true -> "Bijwerken…"
    st?.error != null -> st.error
    st?.lastOk != null && st.lastOk > 0 -> "Gekoppeld · bijgewerkt om " +
        Instant.ofEpochMilli(st.lastOk).atZone(ZoneId.systemDefault()).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }
    else -> "Gekoppeld"
}

@Composable
private fun OrbitCodeField(onPair: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = code, onValueChange = { code = it.take(12) }, singleLine = true,
            label = { Text("Of typ een Orbit-code (XXXX-XXXX)") },
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = { onPair(code); code = "" }, enabled = code.isNotBlank()) { Text("Koppel") }
    }
}

@Composable
private fun ColumnScope.PauseRow(s: TepSettings, a: SettingsActions) {
    val now = System.currentTimeMillis()
    Section("Pauze / vakantie")
    if (s.paused(now)) {
        Hint(
            if (s.pausedUntil == Long.MAX_VALUE) "Tep is gepauzeerd tot je hem weer aanzet."
            else "Tep is gepauzeerd tot " + Instant.ofEpochMilli(s.pausedUntil).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("EEEE d MMMM HH:mm", java.util.Locale("nl"))) + ".",
        )
        Button(onClick = { a.update { it.copy(pausedUntil = 0) } }) { Text("Pauze stoppen") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val day = 24 * 3_600_000L
            OutlinedButton(onClick = { a.update { it.copy(pausedUntil = tomorrowMorning(it)) } }) { Text("Tot morgen") }
            OutlinedButton(onClick = { a.update { it.copy(pausedUntil = tomorrowMorning(it) + 6 * day) } }) { Text("Een week") }
            OutlinedButton(onClick = { a.update { it.copy(pausedUntil = Long.MAX_VALUE) } }) { Text("Tot ik hem aanzet") }
        }
    }
}

/** The start of tomorrow's screen time (or 06:00 tomorrow without a schedule). */
private fun tomorrowMorning(s: TepSettings): Long {
    val d = java.time.LocalDate.now().plusDays(1)
    val m = if (s.scheduleOn) s.onMin else 6 * 60
    return d.atStartOfDay().plusMinutes(m.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - 60_000
}

@Composable
private fun PinRow(s: TepSettings, a: SettingsActions) {
    var editing by remember { mutableStateOf(false) }
    Toggle("Pincode voor instellingen", "Zodat niemand anders de instellingen verandert", s.pinHash != null) { v ->
        if (v) editing = true else a.update { it.copy(pinHash = null) }
    }
    if (editing) {
        PinDialog("Kies een pincode", onDismiss = { editing = false }) { pin ->
            a.update { it.copy(pinHash = TepSettings.hashPin(pin)) }
            editing = false
        }
    }
}

@Composable
fun PinDialog(title: String, error: String? = null, onDismiss: () -> Unit, onPin: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                if (error != null) Text(error, color = Tep.Red, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { if (pin.length >= 4) onPin(pin) }, enabled = pin.length >= 4) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleer") } },
    )
}
