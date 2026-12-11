package nl.constantdynamics.lessen.ui.phone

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.logic.Taste
import nl.constantdynamics.lessen.ui.Body
import nl.constantdynamics.lessen.ui.Card
import nl.constantdynamics.lessen.ui.Dot
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Pill
import nl.constantdynamics.lessen.ui.Section
import nl.constantdynamics.lessen.ui.Title

/** What you read and kept, what Ffeerder learned, and the settings: categories, reminder, look, Tep, Claude. */
@Composable
fun ProfileScreen(model: PhoneModel, actions: PhoneActions) {
    val profile = model.book.profile ?: Profile()
    fun update(p: Profile) = actions.setProfile(p)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
            Title("Profiel", size = 26.sp)
        }

        Stats(model)

        Section("Wat Ffeerder van je leert")
        Learned(model, actions)

        Section("Onderwerpen")
        Card {
            val all = model.catalog.categories.map { it.id }
            val chosen = profile.categories.ifEmpty { all }.toSet()
            Body("Tips komen alleen uit wat je hier kiest. Kies er minstens één.", size = 14.sp, modifier = Modifier.padding(bottom = 12.dp))
            CategoryGrid(model.catalog, chosen) { id ->
                val next = if (id in chosen) chosen - id else chosen + id
                if (next.isNotEmpty()) update(profile.copy(categories = all.filter { it in next }))
            }
        }

        Section("Herinnering")
        Reminder(model, profile, actions, ::update)

        Section("Stijl")
        Card {
            LookChooser(model.catalog, profile.look) { update(profile.copy(look = it)) }
            Body(profile.look.about + ". Tep neemt deze stijl over.", size = 14.sp, modifier = Modifier.padding(top = 10.dp))
        }

        Section("Tep")
        TepCard(model, actions)

        Section("Claude")
        ClaudeCard(model, actions)

        Section("Over")
        Card {
            Body("Ffeerder ${model.version}".trim(), color = Les.Text, size = 15.sp)
            Body(
                "${model.catalog.tips.size} lessen die je liever niet te laat leert, in ${model.catalog.categories.size} onderwerpen. Alles blijft op je telefoon; alleen met Tep gekoppeld gaat het versleuteld heen en weer.",
                size = 14.sp, modifier = Modifier.padding(top = 4.dp),
            )
            model.update?.let { u ->
                Pill("Download versie ${u.version}", { actions.openUrl(u.url) }, primary = true, size = 15.sp, modifier = Modifier.padding(top = 12.dp))
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Stats(model: PhoneModel) {
    val s = model.book.stats()
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("${s.read}", "gelezen", Modifier.weight(1f))
        Stat("${s.saved}", "bewaard", Modifier.weight(1f))
        Stat(if (s.actions == 0) "0" else "${s.actionsDone}/${s.actions}", "acties", Modifier.weight(1f))
        Stat("${s.days}", if (s.days == 1) "dag" else "dagen", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Les.Card).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Les.Text, fontSize = 24.sp, fontFamily = Les.Font, fontWeight = FontWeight.Medium)
        Text(label, color = Les.Dim, fontSize = 13.sp, fontFamily = Les.Font)
    }
}

@Composable
private fun Learned(model: PhoneModel, actions: PhoneActions) {
    var confirm by remember { mutableStateOf(false) }
    val liked = model.taste.liked().take(8).map { Taste.name(it.feature, model.catalog) }.distinct()
    val disliked = model.taste.disliked().take(8).map { Taste.name(it.feature, model.catalog) }.distinct()
    val hidden = model.book.marks.values.count { it.feedback == nl.constantdynamics.lessen.logic.Feedback.NOT_INTERESTING }
    Card {
        if (liked.isEmpty() && disliked.isEmpty() && hidden == 0) {
            Body(
                "Bewaar tips, zet ze op je actielijst of tik op Niet interessant. Daar leert Ffeerder van: je krijgt vaker tips over wat je raakt en minder over de rest.",
                color = Les.Text, size = 15.sp,
            )
            return@Card
        }
        if (liked.isNotEmpty()) {
            Body("Meer over", color = Les.Text, size = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
            Chips(liked, Les.Good)
        }
        if (disliked.isNotEmpty()) {
            Body("Minder over", color = Les.Text, size = 15.sp, modifier = Modifier.padding(top = if (liked.isEmpty()) 0.dp else 14.dp, bottom = 8.dp))
            Chips(disliked, Les.Bad)
        }
        if (hidden > 0) {
            Body(
                if (hidden == 1) "1 tip komt niet meer terug." else "$hidden tips komen niet meer terug.",
                size = 14.sp, modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (!confirm) {
            Pill("Begin opnieuw", { confirm = true }, size = 15.sp, modifier = Modifier.padding(top = 12.dp))
        } else {
            Body(
                "Alles wat Ffeerder over je smaak weet vergeten? Duimpjes en Niet interessant gaan weg; je bewaarde tips en acties blijven.",
                color = Les.Text, size = 14.sp, modifier = Modifier.padding(top = 12.dp),
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Annuleer", { confirm = false }, size = 15.sp)
                Pill("Vergeet", { confirm = false; actions.forgetTaste() }, primary = true, size = 15.sp)
            }
        }
    }
}

@Composable
private fun Reminder(model: PhoneModel, profile: Profile, actions: PhoneActions, update: (Profile) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tip van de dag als melding", color = Les.Text, fontSize = 17.sp, fontFamily = Les.Font)
                Body("Maandag tot en met vrijdag", size = 14.sp)
            }
            Switch(
                checked = profile.notifyOn, onCheckedChange = { update(profile.copy(notifyOn = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF14100C), checkedTrackColor = Les.Accent,
                    uncheckedThumbColor = Les.Dim, uncheckedTrackColor = Les.Key, uncheckedBorderColor = Les.Line,
                ),
            )
        }
        if (profile.notifyOn) {
            nl.constantdynamics.lessen.ui.IconPill(
                Icons.Rounded.Schedule, "Om ${profile.notifyTime}", { picking = true }, modifier = Modifier.padding(top = 12.dp),
            )
            if (!model.notificationsAllowed) {
                Body("Android laat Ffeerder nog geen meldingen sturen.", color = Les.Bad, size = 14.sp, modifier = Modifier.padding(top = 12.dp))
                Pill("Sta meldingen toe", actions.allowNotifications, primary = true, size = 15.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (picking) {
        TimeDialog(profile.notifyTime, onPick = { picking = false; update(profile.copy(notifyTime = it)) }, onDismiss = { picking = false })
    }
}

@Composable
private fun TepCard(model: PhoneModel, actions: PhoneActions) {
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

    Card {
        if (!model.paired && link == null) {
            Title("Koppel met Tep", size = 20.sp)
            Body(
                "Tep laat dan tussen de andere schermen door tips uit jouw onderwerpen zien, elke keer een andere. Wat je daar bewaart of niet interessant vindt, komt hier terug. Alles wordt versleuteld; alleen je telefoon en Tep hebben de sleutel.",
                modifier = Modifier.padding(top = 6.dp),
            )
            Pill(if (busy) "Even geduld…" else "Toon QR-code", { showCode() }, enabled = !busy, primary = true, modifier = Modifier.padding(top = 14.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (model.syncError) Les.Bad else Les.Good, 10)
                Text(
                    if (model.paired) "Gekoppeld met Tep" else "Klaar om te koppelen", color = Les.Text, fontSize = 18.sp,
                    fontFamily = Les.Font, modifier = Modifier.padding(start = 10.dp),
                )
            }
            model.syncLine?.let { Body(it, color = if (model.syncError) Les.Bad else Les.Dim, size = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
            link?.let { code ->
                // The code needs a light background to scan; the only light surface in the app.
                Box(
                    Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF4F1EA)).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) { actions.qr(code, Modifier.size(240.dp)) }
                Body(
                    "Op Tep: tik op het scherm, dan op het tandwiel en kies Koppelen met QR-code. Houd deze code voor de camera. Laat hem aan niemand anders zien: hij bevat de sleutel.",
                    color = Les.Text, size = 15.sp, modifier = Modifier.padding(top = 12.dp),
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
                    Body(
                        "Ontkoppelen? Alles blijft op deze telefoon. Op Tep haal je Ffeerder daarna zelf weg.",
                        color = Les.Text, size = 14.sp, modifier = Modifier.padding(top = 12.dp),
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Annuleer", { confirmUnpair = false }, size = 15.sp)
                        Pill("Ontkoppel", { confirmUnpair = false; link = null; actions.unpair() }, primary = true, size = 15.sp)
                    }
                }
            }
        }
        error?.let { Body(it, color = Les.Bad, size = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
    }
}

@Composable
private fun ClaudeCard(model: PhoneModel, actions: PhoneActions) {
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmForget by remember { mutableStateOf(false) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Les.Accent2, modifier = Modifier.size(22.dp))
            Text(
                if (model.claude) "Vraag Claude staat aan" else "Vraag Claude (optioneel)", color = Les.Text, fontSize = 18.sp,
                fontFamily = Les.Font, modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (model.claude) {
            Body(
                "Onder elke tip staat nu Vraag Claude hoe dit voor jou werkt. Claude Opus 5.5 beantwoordt het; weigert dat model een vraag, dan neemt een ander Claude-model het vanzelf over. Je betaalt Anthropic per vraag, meestal een paar cent.",
                size = 14.sp, modifier = Modifier.padding(top = 6.dp),
            )
            if (!confirmForget) {
                Pill("Sleutel wissen", { confirmForget = true }, size = 15.sp, modifier = Modifier.padding(top = 12.dp))
            } else {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Annuleer", { confirmForget = false }, size = 15.sp)
                    Pill("Wis sleutel", { confirmForget = false; actions.setClaudeKey(null) }, primary = true, size = 15.sp)
                }
            }
        } else {
            Body(
                "Met een eigen API-sleutel van Anthropic vraag je bij elke tip hoe die in jouw situatie uitpakt. Een sleutel maak je op console.anthropic.com; je betaalt per vraag, meestal een paar cent. De sleutel blijft versleuteld op deze telefoon en gaat niet naar Tep.",
                size = 14.sp, modifier = Modifier.padding(top = 6.dp),
            )
            OutlinedTextField(
                value = key, onValueChange = { key = it.trim(); error = null },
                placeholder = { Text("sk-ant-…", color = Les.Faint, fontFamily = Les.Font) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textStyle = TextStyle(fontFamily = Les.Font, fontSize = 16.sp, color = Les.Text),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Bewaar sleutel", {
                    if (!key.startsWith("sk-ant-") || key.length < 20) {
                        error = "Dit lijkt geen API-sleutel van Anthropic; die begint met sk-ant-."
                    } else {
                        actions.setClaudeKey(key)
                        key = ""
                    }
                }, primary = true, enabled = key.isNotEmpty(), size = 15.sp)
                Pill("Sleutel maken op console.anthropic.com", { actions.openUrl("https://console.anthropic.com/settings/keys") }, size = 15.sp)
            }
            error?.let { Body(it, color = Les.Bad, size = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
}
