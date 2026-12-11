package nl.constantdynamics.tep.zak.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.data.TepSettings
import nl.constantdynamics.tep.domain.hm
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The same choices, labels and ranges as the tablet's own settings screen. */
object TabletChoices {
    val INTERVALS = listOf(15, 30, 45, 60, 90, 120, 180, 240, 300, 420, 600, 900, 1200, 1800)
    val WEIGHT_LABELS = listOf("nooit", "zelden", "af en toe", "gewoon", "vaak", "heel vaak")

    fun indexOfClosest(v: Int) = INTERVALS.indices.minByOrNull { kotlin.math.abs(INTERVALS[it] - v) } ?: 0

    fun intervalLabel(sec: Int) = when {
        sec < 60 -> "$sec s"
        sec % 60 == 0 -> "${sec / 60} min"
        else -> "${sec / 60} min ${sec % 60} s"
    }

    /** The "how often" sliders: one per app, and Words of Wisdom, the photo frame and the Tijdlijn each their own. */
    data class Weight(val key: String, val label: String, val source: SourceId, val screen: Screen? = null) {
        val style get() = screen?.let { Styles.of(it) } ?: Styles.of(source)
    }

    val WEIGHTS = listOf(
        Weight(SourceId.ORBIT.id, SourceId.ORBIT.label, SourceId.ORBIT),
        Weight(SourceId.HABITRACER.id, SourceId.HABITRACER.label, SourceId.HABITRACER),
        Weight(SourceId.HABITBATTLE.id, SourceId.HABITBATTLE.label, SourceId.HABITBATTLE),
        Weight(SourceId.DHD.id, SourceId.DHD.label, SourceId.DHD),
        Weight(SourceId.POWERBOOSTER.id, SourceId.POWERBOOSTER.label, SourceId.POWERBOOSTER),
        Weight(SourceId.FFEERDER.id, SourceId.FFEERDER.label, SourceId.FFEERDER),
        Weight(Screen.WISDOM.weightKey, Screen.WISDOM.label, SourceId.TEP, Screen.WISDOM),
        Weight(Screen.PHOTOS.weightKey, Screen.PHOTOS.label, SourceId.TEP, Screen.PHOTOS),
        Weight(Screen.TIJDLIJN.weightKey, Screen.TIJDLIJN.label, SourceId.TEP, Screen.TIJDLIJN),
    )

    /** The start of tomorrow's screen time (or 06:00 tomorrow without a schedule), as the tablet does it. */
    fun tomorrowMorning(s: TepSettings, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Long {
        val m = if (s.scheduleOn) s.onMin else 6 * 60
        return today.plusDays(1).atStartOfDay().plusMinutes(m.toLong()).atZone(zone).toInstant().toEpochMilli() - 60_000
    }
}

/** "Instellingen" of the tablet, edited here and written ~1 s after the last change. No PIN on the phone. */
@Composable
fun TabletSettingsScreen(s: TepSettings, shared: Boolean, onBack: () -> Unit, update: ((TepSettings) -> TepSettings) -> Unit, onLeave: () -> Unit) {
    DisposableEffect(Unit) { onDispose { onLeave() } }
    Page("Instellingen", onBack) {
        Hint(
            if (shared) "Dit zijn de instellingen van je tablet. Wat je verandert, neemt de tablet binnen een paar seconden over."
            else "De tablet heeft zijn instellingen nog niet gedeeld; je ziet de standaardwaarden. Wat je hier verandert, neemt de tablet over.",
            if (shared) Tep.Dim else Zak.Gold,
        )

        Section("Rotatie")
        LabeledSlider("Tijd per scherm", TabletChoices.intervalLabel(s.intervalSec), TabletChoices.indexOfClosest(s.intervalSec).toFloat(), 0f..(TabletChoices.INTERVALS.size - 1).toFloat(), TabletChoices.INTERVALS.size - 2) { v ->
            update { it.copy(intervalSec = TabletChoices.INTERVALS[v.toInt()]) }
        }
        LabeledSlider("Overvloeien", "%.1f s".format(s.fadeSec).replace('.', ','), s.fadeSec, 1f..4f, 5) { v -> update { it.copy(fadeSec = v) } }

        Section("Hoe vaak")
        TabletChoices.WEIGHTS.forEach { w ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(w.style.accent)
                    Text(w.label, color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 18.sp, modifier = Modifier.padding(start = 10.dp))
                }
                LabeledSlider("Hoe vaak", TabletChoices.WEIGHT_LABELS[s.weight(w.key)], s.weight(w.key).toFloat(), 0f..5f, 4) { v ->
                    update { it.withWeight(w.key, v.toInt()) }
                }
                if (w.source != SourceId.TEP) {
                    val screens = Screen.entries.filter { it.source == w.source }
                    if (screens.size > 1) screens.forEach { sc ->
                        Toggle(sc.label.substringAfter("· "), null, s.screenOn(sc)) { v -> update { it.withScreen(sc, v) } }
                    }
                    if (w.source == SourceId.ORBIT || w.source == SourceId.HABITBATTLE || w.source == SourceId.POWERBOOSTER) {
                        Toggle(
                            when (w.source) {
                                SourceId.ORBIT -> "Afspraak of taak over 10 min naar voren"
                                SourceId.HABITBATTLE -> "Verrassingscheck naar voren"
                                else -> "Moment als banner linksboven, van vlak ervoor tot je het afvinkt"
                            },
                            null, s.momentsFor(w.source),
                        ) { v -> update { it.withMoments(w.source, v) } }
                    }
                }
            }
        }

        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(Styles.of(SourceId.MEMORYTRIMMERT).accent)
                Text(SourceId.MEMORYTRIMMERT.label, color = Tep.Text, fontFamily = TepFonts.Outfit, fontSize = 18.sp, modifier = Modifier.padding(start = 10.dp))
            }
            Hint("Niet in de rij: een paar keer per dag \"Onthoud dit\", en minuten later \"Wat was het?\", verspreid over de schermtijd.")
            LabeledSlider("Uitdagingen per dag", if (s.memoryPerDay == 0) "uit" else "${s.memoryPerDay}", s.memoryPerDay.toFloat(), 0f..16f, 15) { v ->
                update { it.copy(memoryPerDay = Math.round(v)) }
            }
        }

        Section("Schermtijden")
        Toggle("Scherm volgens tijden aan en uit", null, s.scheduleOn) { v -> update { it.copy(scheduleOn = v) } }
        if (s.scheduleOn) {
            TimeStepper("Aan om", s.onMin) { m -> update { it.copy(onTime = hm(m)) } }
            TimeStepper("Uit om", s.offMin) { m -> update { it.copy(offTime = hm(m)) } }
            Toggle("Weekend uit", null, s.weekendOff) { v -> update { it.copy(weekendOff = v) } }
            Toggle("Vanzelf aangaan op de begintijd", "De tablet heeft hiervoor toestemming voor wekkers nodig", s.autoWake) { v -> update { it.copy(autoWake = v) } }
            Toggle("Scherm vergrendelen op de eindtijd", "Werkt als je dit één keer op de tablet zelf hebt toegestaan", s.lockWhenOff) { v -> update { it.copy(lockWhenOff = v) } }
        }

        Section("Pauze / vakantie")
        val now = System.currentTimeMillis()
        if (s.paused(now)) {
            Hint(
                if (s.pausedUntil == Long.MAX_VALUE) "Tep is gepauzeerd tot je hem weer aanzet."
                else "Tep is gepauzeerd tot " + Instant.ofEpochMilli(s.pausedUntil).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEEE d MMMM HH:mm", Locale("nl"))) + ".",
            )
            PrimaryButton("Pauze stoppen", { update { it.copy(pausedUntil = 0) } })
        } else {
            val day = 24 * 3_600_000L
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Tot morgen", { update { it.copy(pausedUntil = TabletChoices.tomorrowMorning(it)) } })
                SecondaryButton("Een week", { update { it.copy(pausedUntil = TabletChoices.tomorrowMorning(it) + 6 * day) } })
                SecondaryButton("Tot ik hem aanzet", { update { it.copy(pausedUntil = Long.MAX_VALUE) } })
            }
        }

        Section("Scherm")
        LabeledSlider("Helderheid", "${(s.brightness * 100).toInt()}%", s.brightness, 0.02f..1f, 0) { v -> update { it.copy(brightness = v) } }
        Toggle("Pixelverschuiving", "Het beeld schuift elke twee minuten een paar pixels; zo staat niets uren stil", s.pixelShift) { v -> update { it.copy(pixelShift = v) } }

        Section("Accu")
        LabeledSlider("Waarschuwen vanaf", "${s.batteryThreshold}%", s.batteryThreshold.toFloat(), 5f..50f, 8) { v -> update { it.copy(batteryThreshold = v.toInt()) } }
        Hint("De pincode en de demo stel je op de tablet zelf in.", Tep.Faint)
    }
}

@Composable
fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Tep.Text, fontSize = 17.sp)
            if (sub != null) Text(sub, color = Tep.Dim, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Tep.Blue, checkedThumbColor = Tep.Text, uncheckedTrackColor = Zak.CardHi, uncheckedThumbColor = Tep.Faint, uncheckedBorderColor = Tep.Faint),
        )
    }
}

@Composable
fun LabeledSlider(title: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row {
            Text(title, color = Tep.Text, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(value, color = Tep.Dim, fontSize = 17.sp)
        }
        Slider(
            value = v.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = Tep.Text, activeTrackColor = Tep.Blue, inactiveTrackColor = Zak.CardHi, activeTickColor = Tep.Text.copy(alpha = 0.4f), inactiveTickColor = Tep.Faint),
        )
    }
}

@Composable
private fun TimeStepper(title: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Tep.Text, fontSize = 17.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onChange(Math.floorMod(minutes - 15, 1440)) }, modifier = Modifier.size(52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("−", color = Tep.Text, fontSize = 22.sp)
        }
        Text(hm(minutes), color = Tep.Text, fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 92.dp))
        OutlinedButton(onClick = { onChange(Math.floorMod(minutes + 15, 1440)) }, modifier = Modifier.size(52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("+", color = Tep.Text, fontSize = 22.sp)
        }
    }
}
