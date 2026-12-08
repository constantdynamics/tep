package nl.constantdynamics.tep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.domain.RacerCheckIn
import nl.constantdynamics.tep.racer.GrandPrix
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.ZoneId
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the check-in screen asks the store to do. */
class CheckInActions(
    val checkIn: (RacerCheckIn.Item, Double?) -> Unit,
    val undo: (RacerCheckIn.Item) -> Unit,
    val start: (RacerCheckIn.Item) -> Unit,
    val end: (RacerCheckIn.Item) -> Unit,
    val close: () -> Unit,
)

private val Bebas = TepFonts.Bebas
private val Barlow = TepFonts.Barlow
private val NL = Locale.forLanguageTag("nl-NL")

/**
 * Checking in for HabitRacer on the tablet, in the Grand Prix style: paper cards on racing green, one per habit.
 * Yes/no habits get one button, habits with a value a − and + with "Bewaar", stopwatch habits Start and Einde
 * (Einde asks once more). Closes by itself after a minute and a half without a touch.
 */
@Composable
fun RacerCheckInScreen(docs: SourceDocs, now: LocalDateTime, actions: CheckInActions) {
    val today = now.toLocalDate()
    val items = remember(docs, today) { RacerCheckIn.items(docs, today).sortedByDescending { it.today } }
    val pending = remember { mutableStateMapOf<String, Double>() }
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched) {
        delay(90_000)
        actions.close()
    }

    Box(
        Modifier.fillMaxSize().background(GrandPrix.DeepGreen)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                        touched++
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("INCHECKEN", style = TextStyle(fontFamily = Bebas, fontSize = 56.sp, color = GrandPrix.Cream, letterSpacing = 1.sp))
                    Text(
                        today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", NL)),
                        style = TextStyle(fontFamily = Barlow, fontSize = 22.sp, color = GrandPrix.Sage, fontWeight = FontWeight.Medium),
                    )
                }
                IconButton(onClick = actions.close, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.Filled.Close, "Klaar", tint = GrandPrix.Cream, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            if (items.isEmpty()) {
                Text("Nog geen gewoontes in HabitRacer.", style = TextStyle(fontFamily = Barlow, fontSize = 26.sp, color = GrandPrix.Sage))
                return@Column
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 36.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    HabitCard(item, pending[item.id], { pending[item.id] = it }, actions, now)
                }
            }
        }
    }
}

@Composable
private fun HabitCard(item: RacerCheckIn.Item, pendingValue: Double?, setPending: (Double) -> Unit, actions: CheckInActions, now: LocalDateTime) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().height(250.dp).clip(shape).background(if (item.today) GrandPrix.PaperCard else GrandPrix.Paper)
            .padding(22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(48.dp).background(Color(item.color), CircleShape).border(3.dp, GrandPrix.RoundelWhite, CircleShape), contentAlignment = Alignment.Center) {
                Text(item.name.take(1).uppercase(NL), style = TextStyle(fontFamily = Bebas, fontSize = 28.sp, color = GrandPrix.RoundelWhite))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Barlow, fontSize = 26.sp, lineHeight = 28.sp, color = GrandPrix.Ink, fontWeight = FontWeight.SemiBold),
                )
                val sub = when {
                    item.kind == RacerCheckIn.Kind.STOPWATCH -> "Stopwatch"
                    item.done -> "Gedaan vandaag"
                    !item.today -> "Vandaag niet nodig"
                    else -> null
                }
                if (sub != null) {
                    Text(
                        sub, style = TextStyle(
                            fontFamily = Barlow, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                            color = if (item.done) GrandPrix.RaceGreenOnPaper else GrandPrix.MutedInk,
                        ),
                    )
                }
            }
        }
        when (item.kind) {
            RacerCheckIn.Kind.BOOLEAN -> BooleanControls(item, actions)
            RacerCheckIn.Kind.QUANTITY -> QuantityControls(item, pendingValue ?: RacerCheckIn.startValue(item), setPending, actions)
            RacerCheckIn.Kind.STOPWATCH -> StopwatchControls(item, actions, now)
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, outline: Color? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.height(64.dp).clip(shape).background(bg).then(if (outline != null) Modifier.border(2.dp, outline, shape) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, maxLines = 1, style = TextStyle(fontFamily = Bebas, fontSize = 30.sp, color = fg, letterSpacing = 0.5.sp))
    }
}

@Composable
private fun BooleanControls(item: RacerCheckIn.Item, actions: CheckInActions) {
    if (item.done) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(10.dp)).background(GrandPrix.RaceGreenOnPaper),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = GrandPrix.RoundelWhite, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
                Text("GEDAAN", style = TextStyle(fontFamily = Bebas, fontSize = 30.sp, color = GrandPrix.RoundelWhite))
            }
            Pill("ONGEDAAN", Color.Transparent, GrandPrix.MutedInk, outline = GrandPrix.EmptyOnPaperCard) { actions.undo(item) }
        }
    } else {
        Pill("AFVINKEN", GrandPrix.RacingGreen, GrandPrix.Cream, Modifier.fillMaxWidth()) { actions.checkIn(item, null) }
    }
}

@Composable
private fun QuantityControls(item: RacerCheckIn.Item, value: Double, setValue: (Double) -> Unit, actions: CheckInActions) {
    val step = RacerCheckIn.step(item.metricType)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Remove, "Minder", enabled = value > 0) { setValue(RacerCheckIn.clean(value - step)) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                Text(RacerCheckIn.format(value), style = TextStyle(fontFamily = Bebas, fontSize = 52.sp, color = GrandPrix.Ink))
                item.unit?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = TextStyle(fontFamily = Barlow, fontSize = 22.sp, color = GrandPrix.MutedInk, fontWeight = FontWeight.Medium), modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            RoundButton(Icons.Rounded.Add, "Meer", enabled = true) { setValue(RacerCheckIn.clean(value + step)) }
        }
        val saved = item.done && item.value != null && RacerCheckIn.clean(item.value) == RacerCheckIn.clean(value)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val counts = RacerCheckIn.completed(value, item.minimize)
            when {
                saved -> Pill("BEWAARD", GrandPrix.RaceGreenOnPaper, GrandPrix.RoundelWhite, Modifier.weight(1f)) {}
                counts -> Pill("BEWAAR ${RacerCheckIn.format(value)}${item.unit?.let { " $it" } ?: ""}".uppercase(NL), GrandPrix.RacingGreen, GrandPrix.Cream, Modifier.weight(1f)) {
                    actions.checkIn(item, value)
                }
                else -> Pill("KIES EEN WAARDE", GrandPrix.EmptyOnPaperCard, GrandPrix.MutedInk, Modifier.weight(1f)) {}
            }
            if (item.done) Pill("ONGEDAAN", Color.Transparent, GrandPrix.MutedInk, outline = GrandPrix.EmptyOnPaperCard) { actions.undo(item) }
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).background(if (enabled) GrandPrix.RacingGreen else GrandPrix.EmptyOnPaperCard)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (enabled) GrandPrix.Cream else GrandPrix.MutedInk, modifier = Modifier.size(36.dp))
    }
}

@Composable
private fun StopwatchControls(item: RacerCheckIn.Item, actions: CheckInActions, now: LocalDateTime) {
    var confirm by remember(item.runningSince) { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(5_000)
            confirm = false
        }
    }
    val since = item.runningSince
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (since != null) "Loopt ${RacerCheckIn.elapsed(since, now.atZone(ZoneId.systemDefault()).toInstant())}" else "Staat stil",
            style = TextStyle(fontFamily = Bebas, fontSize = 40.sp, color = if (since != null) GrandPrix.Ink else GrandPrix.MutedInk),
        )
        when {
            since == null -> Pill("START", GrandPrix.RacingGreen, GrandPrix.Cream, Modifier.fillMaxWidth()) { actions.start(item) }
            !confirm -> Pill("EINDE", Color.Transparent, GrandPrix.RaceRed, Modifier.fillMaxWidth(), outline = GrandPrix.RaceRed) { confirm = true }
            else -> Pill("ZEKER? TIK VOOR EINDE", GrandPrix.RaceRed, GrandPrix.RoundelWhite, Modifier.fillMaxWidth()) {
                confirm = false
                actions.end(item)
            }
        }
    }
}
