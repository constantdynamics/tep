package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.logic.Coach
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Period
import nl.constantdynamics.geheugen.logic.Progress
import nl.constantdynamics.geheugen.logic.Records
import nl.constantdynamics.geheugen.logic.Scope
import nl.constantdynamics.geheugen.ui.Mem
import nl.constantdynamics.geheugen.ui.Pill
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    model: PhoneModel,
    today: LocalDate,
    play: (Game, Boolean) -> Unit,
    openLesson: (String) -> Unit,
    openSettings: () -> Unit,
    openProgress: () -> Unit,
) {
    val entries = model.entries
    val daily = Records.dailyGame(today)
    val dailyDone = Records.dailyDone(entries, today)
    val progress = remember(entries, today) { Progress.of(entries, Period.DAY, Scope.ALL, today) }
    val lesson = remember(model.lessonsRead) { Coach.lessonDue(model.lessonsRead, System.currentTimeMillis()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("Memorytrimmert", size = 26.sp)
                Body(today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("nl"))), size = 15.sp)
            }
            Icon(
                Icons.Rounded.Settings, contentDescription = "Instellingen", tint = Mem.Dim,
                modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = openSettings).padding(12.dp),
            )
        }

        // The daily challenge: one game a day, another one every day.
        Card(fill = Mem.Card2) {
            Kicker("Uitdaging van vandaag")
            Spacer(Modifier.height(8.dp))
            Title(daily.title, size = 24.sp)
            Body(daily.how, modifier = Modifier.padding(top = 4.dp))
            val level = Records.level(entries, Ctx.PHONE, daily)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (dailyDone) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Mem.Good, modifier = Modifier.size(22.dp))
                    val day = entries.filter { it.ctx == Ctx.PHONE && it.date == today && it.r.dc }
                    Body(
                        "Gedaan · ${day.count { it.r.ok == true }} van ${day.size} goed · nu niveau $level",
                        color = Mem.Text, modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    Pill("Nog eens", { play(daily, false) })
                } else {
                    Body("Niveau $level · ${daily.amount(level)} · ongeveer 3 minuten", modifier = Modifier.weight(1f))
                    Pill("Start", { play(daily, true) }, primary = true)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        TepCard(model, today, openSettings)

        Spacer(Modifier.height(12.dp))
        Card(onClick = openProgress) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker("Geheugenscore", color = Mem.Dim)
                    val s = progress.latestScore
                    Text(
                        s?.let { dec(it, 0) } ?: "–", color = Mem.Text, fontSize = 44.sp, fontFamily = Mem.Font,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp),
                    )
                    Body(
                        progress.scoreChange?.let { "${signed(it, 0)} in twee weken" } ?: if (s == null) "Speel een ronde om te beginnen" else "100 is waar je begon",
                        size = 14.sp,
                    )
                }
                Sparkline(progress.score, Modifier.width(120.dp).height(56.dp))
            }
        }

        lesson?.let { l ->
            Spacer(Modifier.height(12.dp))
            Card(onClick = { openLesson(l.id) }) {
                Kicker("Mini-les", color = Mem.Accent2)
                Spacer(Modifier.height(6.dp))
                Title(l.title, size = 20.sp)
                Body(l.line, modifier = Modifier.padding(top = 2.dp))
            }
        }

        Section("Vrij spelen")
        Game.PHONE.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { g ->
                    Card(Modifier.weight(1f), onClick = { play(g, false) }) {
                        Text(g.title, color = Mem.Text, fontSize = 17.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium, minLines = 2, lineHeight = 21.sp)
                        Body("Niveau ${Records.level(entries, Ctx.PHONE, g)}", size = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TepCard(model: PhoneModel, today: LocalDate, openSettings: () -> Unit) {
    if (!model.paired) {
        Card(onClick = openSettings) {
            Kicker("Vasthouden op Tep", color = Mem.Dim)
            Spacer(Modifier.height(6.dp))
            Body("Koppel met Tep: dan vraagt de tablet een paar keer per dag iets te onthouden, en een paar minuten later wat het was.", color = Mem.Text)
        }
        return
    }
    val day = Records.tepDay(model.entries, today)
    Card {
        Kicker("Vasthouden op Tep · vandaag", color = Mem.Dim)
        Spacer(Modifier.height(6.dp))
        if (day.asked == 0) {
            Body("Nog niets gevraagd vandaag. Tep vraagt het een paar keer per dag, tijdens de schermtijd.", color = Mem.Text)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${day.right}", color = Mem.Text, fontSize = 34.sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold)
                Body(" van ${day.asked - day.missed} goed" + if (day.missed > 0) " · ${day.missed} gemist" else "", color = Mem.Text, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            }
        }
        model.syncLine?.let { Body(it, color = if (model.syncError) Mem.Bad else Mem.Dim, size = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}
