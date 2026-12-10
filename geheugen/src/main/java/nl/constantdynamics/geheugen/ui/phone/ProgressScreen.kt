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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Line
import nl.constantdynamics.geheugen.logic.Period
import nl.constantdynamics.geheugen.logic.Progress
import nl.constantdynamics.geheugen.logic.Scope
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.geheugen.ui.Mem
import java.time.LocalDate
import kotlin.math.roundToInt

/** The dashboard: the memory score and every game, per day, week, month or year; the phone and Tep apart or together. */
@Composable
fun ProgressScreen(model: PhoneModel, today: LocalDate) {
    var period by rememberSaveable { mutableStateOf(Period.DAY) }
    var scope by rememberSaveable { mutableStateOf(Scope.ALL) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val p = remember(model.entries, period, scope, today) { Progress.of(model.entries, period, scope, today) }
    val labels = p.buckets.map { it.label }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Title("Voortgang", size = 26.sp, modifier = Modifier.padding(top = 14.dp, bottom = 12.dp))
        Segmented(Period.entries, period, { it.label }, { period = it })
        Spacer(Modifier.height(8.dp))
        Segmented(Scope.entries, scope, { it.label }, { scope = it })

        if (p.lines.isEmpty()) {
            Card(Modifier.padding(top = 18.dp)) {
                Title("Nog niets te zien", size = 20.sp)
                Body(
                    when (scope) {
                        Scope.TEP -> "Zodra Tep je vragen stelt en je ze beantwoordt, zie je hier hoe lang en hoeveel je vasthoudt."
                        else -> "Speel een paar rondes. Na tien pogingen per spel weet de app waar je begint; vanaf dan zie je hier of je beter wordt."
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        // The memory score: one number, where it is now and how it moved in this range.
        Card(Modifier.padding(top = 18.dp)) {
            Kicker("Geheugenscore")
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    p.latestScore?.roundToInt()?.toString() ?: "–", color = Mem.Text, fontSize = 52.sp,
                    fontFamily = Mem.Font, fontWeight = FontWeight.Medium,
                )
                p.scoreChange?.let {
                    Text(
                        "${signed(it, 0)} in deze periode", color = Mem.Dim, fontSize = 15.sp, fontFamily = Mem.Font,
                        modifier = Modifier.padding(start = 10.dp, bottom = 10.dp),
                    )
                }
            }
            TimeChart(
                p.score, labels, Modifier.padding(top = 8.dp), trend = p.trend, baseline = 100.0, baselineLabel = "start",
                format = { dec(it, 0) }, describe = "Geheugenscore per ${period.label.lowercase()}",
            )
            Body(
                "100 is waar je begon. Elk niveau hoger dan je start telt 10 punten, gemiddeld over je spellen. De stippellijn is de trend.",
                size = 13.sp, modifier = Modifier.padding(top = 10.dp),
            )
        }

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("${p.trials}", "pogingen", Modifier.weight(1f))
            Stat(if (p.trials > 0) "${(100.0 * p.right / p.trials).roundToInt()}%" else "–", "goed", Modifier.weight(1f))
            if (scope != Scope.PHONE) Stat("${p.missed}", "gemist op Tep", Modifier.weight(1f))
        }

        Ctx.entries.forEach { ctx ->
            val lines = p.lines.filter { it.ctx == ctx }
            if (lines.isEmpty()) return@forEach
            Section(if (ctx == Ctx.PHONE) "Snel onthouden · telefoon" else "Vasthouden · Tep")
            Card(Modifier) {
                lines.forEachIndexed { i, line ->
                    val key = "${ctx.id}/${line.game.id}"
                    GameRow(line, open == key, labels) { open = if (open == key) null else key }
                    if (i < lines.lastIndex) Spacer(Modifier.height(6.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Card(modifier) {
        Text(value, color = Mem.Text, fontSize = 24.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
        Body(label, size = 13.sp)
    }
}

@Composable
private fun GameRow(line: Line, expanded: Boolean, labels: List<String>, toggle: () -> Unit) {
    val tep = line.ctx == Ctx.TEP
    Column(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.game.title, color = Mem.Text, fontSize = 17.sp, fontFamily = Mem.Font)
                Body(
                    buildString {
                        append("niveau ${line.level}")
                        line.best?.let { if (it > line.level) append(" · beste $it") }
                        if (tep) append(" · ${TepPlan.describe(line.game, line.level)}")
                    },
                    size = 13.sp,
                )
            }
            line.change?.let {
                Text(signed(it), color = if (it > 0.05) Mem.Text else Mem.Dim, fontSize = 15.sp, fontFamily = Mem.Font, modifier = Modifier.padding(end = 10.dp))
            }
            Sparkline(line.values, Modifier.width(72.dp).height(28.dp))
        }
        if (expanded) {
            TimeChart(
                line.values, labels, Modifier.padding(top = 10.dp), baseline = line.baseline, baselineLabel = "start",
                minSpan = 2.0, height = 150.dp, format = { dec(it, 1) }, describe = "Niveau ${line.game.title}",
            )
            Body(
                "${line.trials} pogingen in deze periode, ${line.right} goed." +
                    if (tep) " Op Tep groeit eerst de wachttijd, daarna het aantal." else "",
                size = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
