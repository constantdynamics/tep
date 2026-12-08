package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.domain.Racer
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Styles
import java.time.LocalDateTime
import kotlin.math.roundToInt

private val S = Styles.Racer

/** One habit big (a different one each time the screen comes by), the others as a quiet strip. */
@Composable
fun RacerScreen(docs: SourceDocs, now: LocalDateTime, turn: Int) {
    val habits = remember(docs, now.toLocalDate()) { Racer.habits(docs, now.toLocalDate()) }
    if (habits.isEmpty()) return EmptyFocus(S, "HabitRacer", "Nog geen gewoontes.")
    val focus = habits[Math.floorMod(turn, habits.size)]
    ScreenFrame(S, "HabitRacer", if (habits.size > 1) "${Math.floorMod(turn, habits.size) + 1} van ${habits.size}" else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (focus.icon.isNotBlank()) {
                Text(focus.icon, fontSize = 64.sp, modifier = Modifier.padding(end = 28.dp))
            }
            Column(Modifier.weight(1f)) {
                Big(focus.name, S.text, size = 60.sp, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                Small(
                    when {
                        focus.doneToday && focus.todayValue != null -> "vandaag gedaan  ·  ${num(focus.todayValue)} ${focus.unit ?: ""}".trim()
                        focus.doneToday -> "vandaag gedaan"
                        else -> "vandaag nog open"
                    },
                    if (focus.doneToday) S.accent2 else S.dim, size = 24.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${focus.currentStreak}", color = if (focus.currentStreak > 0) Styles.RaceGold.copy(alpha = 0.9f) else S.dim, fontSize = 96.sp, lineHeight = 96.sp)
                Small(if (focus.currentStreak == 1) "dag op rij" else "dagen op rij", S.dim, size = 20.sp)
            }
        }
        Spacer(Modifier.height(40.dp))
        val race = focus.race
        if (race != null && race.total > 1) {
            RaceStrip(race)
            Spacer(Modifier.height(14.dp))
            Small(
                buildString {
                    append(if (race.personalBest) "Persoonlijk record!" else "Plek ${race.position} van ${race.total}")
                    if (race.distanceToNext != null && race.distanceToNext > 0) append("  ·  nog ${num(race.distanceToNext)} ${focus.unit ?: ""} tot de volgende plek")
                },
                S.dim, size = 22.sp,
            )
        } else {
            Recent(focus.recent)
            Spacer(Modifier.height(14.dp))
            Small(trophyLine(focus), S.dim, size = 22.sp)
        }
        if (habits.size > 1) {
            Spacer(Modifier.height(44.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                habits.filter { it.id != focus.id }.take(4).forEach { h ->
                    Small("${h.icon} ${h.name}  ${h.currentStreak}", if (h.doneToday) S.accent2.copy(alpha = 0.8f) else S.dim.copy(alpha = 0.7f), size = 20.sp)
                }
            }
        }
    }
}

private fun trophyLine(h: Racer.Habit): String {
    val t = h.trophy
    val next = h.nextTrophy
    return listOfNotNull(
        t?.let { "${it.emoji} ${it.label}" },
        next?.let { "nog ${it.days - h.currentStreak} tot ${it.emoji}" },
        "record ${h.longestStreak}",
    ).joinToString("  ·  ")
}

/** Ten blocks: red = ahead of you, yellow = you, green = behind (HabitRacer's race colours, dimmed). */
@Composable
private fun RaceStrip(race: Racer.Race) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in 1..race.total) {
            val c = when {
                i < race.position -> Color(0xFFB8483F)
                i == race.position -> Styles.RaceGold
                else -> Color(0xFF3A9A52)
            }
            Box(Modifier.size(width = 56.dp, height = if (i == race.position) 44.dp else 28.dp).background(c.copy(alpha = if (i == race.position) 0.85f else 0.45f), RoundedCornerShape(6.dp)))
        }
    }
}

@Composable
private fun Recent(days: List<Boolean>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { i, done ->
            Box(
                Modifier.width(36.dp).height(if (i == days.lastIndex) 40.dp else 28.dp)
                    .background(if (done) S.accent.copy(alpha = 0.7f) else Color(0xFF221420), RoundedCornerShape(6.dp)),
            )
        }
    }
}

fun num(v: Double): String = if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else "%.1f".format(v).replace('.', ',')
