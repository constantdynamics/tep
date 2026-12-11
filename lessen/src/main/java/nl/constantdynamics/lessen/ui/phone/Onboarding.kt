package nl.constantdynamics.lessen.ui.phone

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.lessen.logic.Look
import nl.constantdynamics.lessen.logic.Profile
import nl.constantdynamics.lessen.ui.Body
import nl.constantdynamics.lessen.ui.Card
import nl.constantdynamics.lessen.ui.IconPill
import nl.constantdynamics.lessen.ui.Les
import nl.constantdynamics.lessen.ui.Pill
import nl.constantdynamics.lessen.ui.TipCard
import nl.constantdynamics.lessen.ui.Title

/** The first start: what Ffeerder is, which subjects, which look, and the reminder on working days. */
@Composable
fun Onboarding(model: PhoneModel, actions: PhoneActions, startStep: Int = 0) {
    var step by rememberSaveable { mutableStateOf(startStep) }
    var chosen by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var look by rememberSaveable { mutableStateOf(Look.DEFAULT) }
    var notifyOn by rememberSaveable { mutableStateOf(true) }
    var time by rememberSaveable { mutableStateOf("08:00") }
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0) { step-- }

    fun finish() {
        val all = model.catalog.categories.map { it.id }
        actions.setProfile(Profile(categories = all.filter { it in chosen }, notifyOn = notifyOn, notifyTime = time, look = look))
        if (notifyOn) actions.allowNotifications()
    }

    Column(Modifier.fillMaxSize()) {
        Dots(step, 4)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            when (step) {
                0 -> Welcome()
                1 -> {
                    Title("Waar wil je tips over?", size = 26.sp, modifier = Modifier.padding(top = 18.dp))
                    Body("Kies er minstens drie. Je kunt dit later in je profiel aanpassen.", modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                    CategoryGrid(model.catalog, chosen.toSet()) { id -> chosen = if (id in chosen) chosen - id else chosen + id }
                    Row(Modifier.padding(top = 14.dp)) {
                        Pill(
                            if (chosen.size == model.catalog.categories.size) "Niets" else "Alles",
                            { chosen = if (chosen.size == model.catalog.categories.size) emptyList() else model.catalog.categories.map { it.id } },
                            size = 15.sp,
                        )
                    }
                }
                2 -> {
                    Title("Kies je stijl", size = 26.sp, modifier = Modifier.padding(top = 18.dp))
                    Body("Drie ontwerpen; Tep gebruikt dezelfde. Je kunt later wisselen.", modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                    LookChooser(model.catalog, look) { look = it }
                    val sample = model.catalog.tips.firstOrNull { it.categoryId in chosen } ?: model.catalog.tips.firstOrNull()
                    if (sample != null) {
                        Spacer(Modifier.height(18.dp))
                        TipCard(sample, model.catalog.categoryOf(sample), look, kicker = "Voorbeeld", expanded = false, onToggle = {})
                    }
                    Body(look.about + ".", size = 14.sp, modifier = Modifier.padding(top = 10.dp))
                }
                else -> {
                    Title("Een tip per werkdag", size = 26.sp, modifier = Modifier.padding(top = 18.dp))
                    Body(
                        "Ffeerder kan je van maandag tot en met vrijdag een melding sturen met je tip van de dag. In het weekend laat het je met rust.",
                        modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
                    )
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Stuur me een melding", color = Les.Text, fontSize = 17.sp, fontFamily = Les.Font, modifier = Modifier.weight(1f))
                            Switch(
                                checked = notifyOn, onCheckedChange = { notifyOn = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF14100C), checkedTrackColor = Les.Accent,
                                    uncheckedThumbColor = Les.Dim, uncheckedTrackColor = Les.Key, uncheckedBorderColor = Les.Line,
                                ),
                            )
                        }
                        if (notifyOn) IconPill(Icons.Rounded.Schedule, "Om $time", { picking = true }, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) Pill("Terug", { step-- })
            when (step) {
                0 -> Pill("Begin", { step = 1 }, primary = true)
                1 -> Pill(if (chosen.size < 3) "Kies er nog ${3 - chosen.size}" else "Verder", { step = 2 }, primary = true, enabled = chosen.size >= 3)
                2 -> Pill("Verder", { step = 3 }, primary = true)
                else -> Pill("Klaar", { finish() }, primary = true)
            }
        }
    }
    if (picking) TimeDialog(time, onPick = { time = it; picking = false }, onDismiss = { picking = false })
}

@Composable
private fun Welcome() {
    Column(Modifier.padding(top = 36.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Les.tint(Les.Accent, 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Les.Accent, modifier = Modifier.size(36.dp))
        }
        Title("Ffeerder", size = 34.sp, modifier = Modifier.padding(top = 20.dp))
        Body("Lessen die je liever niet te laat leert.", color = Les.Text, size = 19.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(26.dp))
        Point(Icons.Rounded.Lightbulb, "Elke werkdag één tip", "Over geld, je huis, gezondheid, werk en meer. Met waarom het ertoe doet, hoe je het doet en waar je op let.")
        Point(Icons.Rounded.Favorite, "Bewaar en doe", "Bewaar wat je wilt onthouden en zet wat je wilt regelen op je actielijst.")
        Point(Icons.Rounded.ThumbDown, "Het leert van je", "Tik op Niet interessant en je krijgt minder van dat soort tips. Zo wordt het steeds meer van jou.")
        Point(Icons.Rounded.Tv, "Ook op Tep", "Gekoppeld met Tep zie je tussen de andere schermen door tips uit jouw onderwerpen.")
        Body("Wat je doet blijft op je telefoon, tenzij je zelf koppelt met Tep. Dan gaat het versleuteld heen en weer.", size = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(bottom = 18.dp)) {
        Icon(icon, contentDescription = null, tint = Les.Accent, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, color = Les.Text, fontSize = 17.sp, fontFamily = Les.Font)
            Body(text, size = 15.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun Dots(step: Int, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            Box(
                Modifier.padding(horizontal = 4.dp).height(6.dp).width(if (i == step) 22.dp else 6.dp).clip(CircleShape)
                    .background(if (i <= step) Les.Accent else Les.Key),
            )
        }
    }
}
