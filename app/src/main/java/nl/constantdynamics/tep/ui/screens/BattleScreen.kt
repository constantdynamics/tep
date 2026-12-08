package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.domain.Battle
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.Styles
import java.time.LocalDateTime

private val S = Styles.Battle

/**
 * Habit Battle: when a surprise check is open, its questions one by one (ja / nee / sla over);
 * otherwise today's score per habit and the day's check dots (never the secret times of coming checks).
 */
@Composable
fun BattleScreen(docs: SourceDocs, now: LocalDateTime, onAnswer: (minute: Int, answers: Map<String, String>) -> Unit, onBusy: (Boolean) -> Unit) {
    val today = remember(docs, now) { Battle.today(docs, now) }
    if (today.habits.isEmpty()) return EmptyFocus(S, "Habit Battle", "Nog geen gewoontes.")
    val due = today.dueMinute
    var answeredMinute by remember { mutableStateOf<Int?>(null) }
    val asking = due != null && answeredMinute != due
    DisposableEffect(asking) {
        onBusy(asking)
        onDispose { onBusy(false) }
    }
    if (asking && due != null) {
        CheckFlow(today, due) { answers ->
            answeredMinute = due
            onAnswer(due, answers)
        }
        return
    }
    ScreenFrame(S, "Habit Battle", if (answeredMinute != null) "opgeslagen, dank je" else null) {
        Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
            today.habits.take(3).forEach { h -> HabitScore(h) }
        }
        Spacer(Modifier.height(56.dp))
        SlotDots(today.slots)
        Spacer(Modifier.height(14.dp))
        val done = today.slots.count { it.state == Battle.SlotState.DONE }
        val left = today.slots.count { it.state == Battle.SlotState.UPCOMING }
        Small(
            when {
                !today.hasSchedule -> "Vandaag nog geen checks gepland"
                left > 0 -> "$done van ${today.slots.size} checks gedaan  ·  nog $left verrassingsmoment${if (left == 1) "" else "en"}"
                else -> "$done van ${today.slots.size} checks gedaan"
            },
            S.dim, size = 22.sp,
        )
    }
}

@Composable
private fun HabitScore(h: Battle.HabitStat) {
    Column {
        Small(h.name, S.dim, size = 24.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${h.yes}", color = S.good.copy(alpha = 0.9f), fontSize = 80.sp, lineHeight = 80.sp, fontWeight = FontWeight.Medium)
            Text(" – ", color = S.dim, fontSize = 48.sp)
            Text("${h.no}", color = S.bad.copy(alpha = 0.85f), fontSize = 80.sp, lineHeight = 80.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(6.dp))
        Small(if (h.streak > 0) "🔥 ${h.streak} ${if (h.streak == 1) "dag" else "dagen"} gewonnen op rij" else "nog geen reeks", S.dim.copy(alpha = 0.8f), size = 20.sp)
    }
}

@Composable
private fun SlotDots(slots: List<Battle.Slot>) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        slots.forEach { s ->
            val c = when (s.state) {
                Battle.SlotState.DONE -> S.accent
                Battle.SlotState.MISSED -> S.bad.copy(alpha = 0.6f)
                Battle.SlotState.OPEN -> S.accent2
                Battle.SlotState.UPCOMING -> Color(0xFF26224A)
            }
            Box(Modifier.size(22.dp).background(c, CircleShape))
        }
    }
}

@Composable
private fun CheckFlow(today: Battle.Today, minute: Int, onDone: (Map<String, String>) -> Unit) {
    val answers = remember(minute) { mutableStateMapOf<String, String>() }
    var index by remember(minute) { mutableIntStateOf(0) }
    val habit = today.habits.getOrNull(index)
    ScreenFrame(S, "Habit Battle", "verrassingscheck  ·  ${index + 1} van ${today.habits.size}") {
        if (habit == null) return@ScreenFrame
        Big(habit.question, S.text, size = 56.sp, maxLines = 3)
        Spacer(Modifier.height(56.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
            fun pick(v: String) {
                answers[habit.id] = v
                if (index + 1 >= today.habits.size) onDone(answers.toMap()) else index++
            }
            AnswerButton("Ja", S.good) { pick("yes") }
            AnswerButton("Nee", S.bad) { pick("no") }
            Text("Sla over", color = S.dim, fontSize = 22.sp, modifier = Modifier.clickable { pick("skip") }.padding(24.dp))
        }
    }
}

@Composable
private fun AnswerButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.width(220.dp).height(96.dp)
            .background(color.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
            .border(2.dp, color.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color.copy(alpha = 0.95f), fontSize = 36.sp, fontWeight = FontWeight.Medium)
    }
}
