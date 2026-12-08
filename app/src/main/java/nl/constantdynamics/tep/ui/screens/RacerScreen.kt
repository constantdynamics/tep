package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import nl.constantdynamics.tep.domain.Racer
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.px
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** HabitRacer's own theme (ui/theme/Color.kt); its white is kept just off pure white. */
private object HR {
    val Purple = Color(0xFF4A1942)
    val DarkPurple = Color(0xFF3A1432)
    val LightPurple = Color(0xFF6A2962)
    val NeonPink = Color(0xFFFF00FF)
    val NeonCyan = Color(0xFF00FFFF)
    val Gold = Color(0xFFFFD700)
    val RaceRed = Color(0xFFFF4136)
    val RaceYellow = Color(0xFFFFD700)
    val RaceGreen = Color(0xFF2ECC40)
    val Bronze = Color(0xFFCD7F32)
    val Silver = Color(0xFFC0C0C0)
    val Diamond = Color(0xFFB9F2FF)
    val White = Color(0xFFF7F4F7)
    val SurfaceVariant = Color(0xFF5A3952)
    val OnSurfaceVariant = Color(0xFFE0E0E0)
    val Background = Brush.verticalGradient(listOf(Purple, DarkPurple))
    val CardGradient = Brush.verticalGradient(listOf(LightPurple, Purple))
}

/** The Material type scale of HabitRacer's Type.kt, scaled with the screen. */
private object Type {
    val displaySmall @Composable get() = Style(36.fs, 44.fs, FontWeight.Bold)
    val headlineMedium @Composable get() = Style(28.fs, 36.fs, FontWeight.Bold)
    val titleLarge @Composable get() = Style(22.fs, 28.fs, FontWeight.Bold)
    val titleMedium @Composable get() = Style(16.fs, 24.fs, FontWeight.SemiBold, 0.15f)
    val bodyMedium @Composable get() = Style(14.fs, 20.fs, FontWeight.Normal, 0.25f)
    val bodySmall @Composable get() = Style(12.fs, 16.fs, FontWeight.Normal, 0.4f)
}

private data class Style(val size: TextUnit, val line: TextUnit, val weight: FontWeight, val spacing: Float = 0f)

@Composable
private fun T(text: String, style: Style, color: Color, modifier: Modifier = Modifier, weight: FontWeight? = null, maxLines: Int = 1) {
    Text(
        text, color = color, fontSize = style.size, lineHeight = style.line, fontWeight = weight ?: style.weight,
        letterSpacing = (style.spacing * LocalCss.current).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) },
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier,
    )
}

/**
 * HabitRacer as on the phone: its top bar, the dashboard cards on the left and, on the right, the detail of one
 * habit (a different one each time the screen comes by): streak card with trophy, race or recent history.
 */
@Composable
fun RacerScreen(docs: SourceDocs, now: LocalDateTime, turn: Int) {
    val habits = remember(docs, now.toLocalDate()) { Racer.habits(docs, now.toLocalDate()) }
    // Habits with a race are the more interesting detail; still every habit gets its turn.
    val focus = habits.getOrNull(Math.floorMod(turn, maxOf(1, habits.size)))
    Column(Modifier.fillMaxSize().background(HR.Background)) {
        CompositionLocalProvider(LocalCss provides 1.3f) {
            Row(Modifier.fillMaxWidth().height(64.px).background(HR.Purple).padding(start = 16.px), verticalAlignment = Alignment.CenterVertically) {
                T("HabitRacer", Type.titleLarge, HR.NeonPink)
            }
        }
        if (habits.isEmpty() || focus == null) {
            CompositionLocalProvider(LocalCss provides 1.3f) { EmptyState() }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 44.dp)) {
            // Cards are about 120 dp high on the phone (156 with today's value); scale the list so all fit.
            val need = habits.sumOf { h -> if (h.doneToday) 158f.toDouble() else 112.0 }.toFloat() + (habits.size - 1) * 12f
            val listScale = minOf(1.35f, maxHeight.value / need)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                CompositionLocalProvider(LocalCss provides listScale) {
                    Column(Modifier.weight(0.44f), verticalArrangement = Arrangement.spacedBy(12.px)) {
                        habits.forEach { HabitCard(it) }
                    }
                }
                CompositionLocalProvider(LocalCss provides 1.3f) {
                    Detail(focus, Modifier.weight(0.56f).fillMaxHeight())
                }
            }
        }
    }
}

/** DashboardScreen.HabitCard */
@Composable
private fun HabitCard(h: Racer.Habit) {
    val shape = RoundedCornerShape(16.px)
    Column(
        Modifier.fillMaxWidth().shadow(4.px, shape).background(HR.Purple, shape).padding(16.px),
        verticalArrangement = Arrangement.spacedBy(12.px),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
                T(h.icon, Type.headlineMedium, HR.White)
                Column {
                    T(h.name, Type.titleLarge, HR.White)
                    if (h.quantified) T(h.unit ?: "", Type.bodySmall, HR.OnSurfaceVariant)
                }
            }
            Box(Modifier.size(12.px).clip(CircleShape).background(if (h.doneToday) HR.NeonCyan else HR.OnSurfaceVariant.copy(alpha = 0.3f)))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (h.currentStreak > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.px), verticalAlignment = Alignment.CenterVertically) {
                    T("🔥", Type.bodyMedium, HR.White)
                    T("${h.currentStreak} days", Type.bodyMedium, HR.White, weight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            val race = h.race
            if (h.quantified && race != null && race.total > 1) MiniRace(race.position, race.total)
        }
        if (h.doneToday) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HR.SurfaceVariant))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("Today", Type.bodySmall, HR.OnSurfaceVariant)
                Spacer(Modifier.weight(1f))
                T(if (h.quantified) "${value(h.todayValue)} ${h.unit ?: ""}" else "✓ Done", Type.bodyMedium, HR.NeonCyan, weight = FontWeight.Bold)
            }
        }
    }
}

/** MiniRaceVisualization: five blocks (positions 1..5, capped at the field size) and "..." for a bigger field. */
@Composable
private fun MiniRace(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.px), verticalAlignment = Alignment.CenterVertically) {
        listOf(1, 2, 3, 4, 5).map { it.coerceAtMost(total) }.forEach { p ->
            Box(Modifier.size(24.px).clip(RoundedCornerShape(2.px)).background(raceColor(p, current)))
        }
        if (total > 5) T("...", Type.bodySmall, HR.White)
    }
}

private fun raceColor(position: Int, current: Int) = when {
    position == current -> HR.RaceYellow
    position < current -> HR.RaceRed
    else -> HR.RaceGreen
}

/** HabitDetailScreen: the title of its top bar, StreakDisplay, then the race card or the recent history. */
@Composable
private fun Detail(h: Racer.Habit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.px)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.px), verticalAlignment = Alignment.CenterVertically) {
            T(h.icon, Type.titleLarge, HR.White)
            T(h.name, Type.titleLarge, HR.White)
        }
        StreakDisplay(h.currentStreak)
        val race = h.race
        if (h.quantified && race != null) RaceCard(h, race) else History(h)
    }
}

/** StreakDisplay + TrophyBadge (only for an active streak). */
@Composable
private fun StreakDisplay(streak: Int) {
    if (streak <= 0) return
    val trophy = Racer.Trophy.of(streak)
    Column(
        Modifier.clip(RoundedCornerShape(12.px)).background(HR.CardGradient).padding(16.px),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.px),
    ) {
        T("🔥", Type.displaySmall, HR.White)
        T("$streak Day Streak", Type.titleLarge, HR.White)
        if (trophy != null) {
            val bg = when (trophy) {
                Racer.Trophy.BRONZE -> HR.Bronze
                Racer.Trophy.SILVER -> HR.Silver
                Racer.Trophy.GOLD -> HR.Gold
                Racer.Trophy.DIAMOND -> HR.Diamond
            }
            Row(
                Modifier.clip(RoundedCornerShape(20.px)).background(bg).padding(horizontal = 12.px, vertical = 6.px),
                horizontalArrangement = Arrangement.spacedBy(4.px), verticalAlignment = Alignment.CenterVertically,
            ) {
                T(trophy.emoji, Type.bodyMedium, HR.White)
                T("${trophy.days} Day Streak", Type.bodyMedium, HR.White, weight = FontWeight.Bold)
            }
        }
        Racer.Trophy.next(streak)?.let { next ->
            T("${next.days - streak} days to ${next.days} Day Streak", Type.bodySmall, HR.OnSurfaceVariant)
        }
    }
}

/** The "Race Position" card: RaceVisualization, next target with its progress bar and the estimate. */
@Composable
private fun RaceCard(h: Racer.Habit, race: Racer.Race) {
    val shape = RoundedCornerShape(16.px)
    Column(Modifier.fillMaxWidth().background(HR.Purple, shape).padding(16.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
        T("Race Position", Type.titleLarge, HR.White)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.px)) {
            T("Position ${race.position} of ${race.total}", Type.titleMedium, if (race.personalBest) HR.Gold else HR.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.px), verticalAlignment = Alignment.CenterVertically) {
                race.field.take(10).forEachIndexed { i, _ ->
                    RaceBlock(i + 1, race.position, race.records.getOrElse(i) { false })
                }
                if (race.position > race.field.size) RaceBlock(race.position, race.position, false)
            }
        }
        val next = race.nextTarget
        if (race.distanceToNext != null && next != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HR.SurfaceVariant))
            Row(Modifier.fillMaxWidth()) {
                T("Next target:", Type.bodyMedium, HR.OnSurfaceVariant)
                Spacer(Modifier.weight(1f))
                T("${value(next)} ${h.unit ?: ""}", Type.bodyMedium, HR.NeonCyan, weight = FontWeight.Bold)
            }
            val progress = ((h.todayValue ?: 0.0) / next).toFloat().coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(8.px).clip(RoundedCornerShape(4.px)).background(HR.SurfaceVariant)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(HR.NeonCyan))
            }
            race.estDays?.let { T("Est. $it days to next position", Type.bodySmall, HR.OnSurfaceVariant) }
        }
    }
}

@Composable
private fun RaceBlock(position: Int, current: Int, record: Boolean) {
    val shape = RoundedCornerShape(4.px)
    Box(
        Modifier.size(40.px).scale(if (position == current) 1.1f else 1f).clip(shape).background(raceColor(position, current))
            .then(if (record) Modifier.border(2.px, HR.Gold, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        T("$position", Type.bodyMedium, HR.White, weight = FontWeight.Bold)
    }
}

/** The "Recent History" card. */
@Composable
private fun History(h: Racer.Habit) {
    if (h.history.isEmpty()) return
    val shape = RoundedCornerShape(16.px)
    Column(Modifier.fillMaxWidth().background(HR.Purple, shape).padding(16.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
        T("Recent History", Type.titleLarge, HR.White)
        h.history.take(5).forEach { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("${e.date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${e.date.dayOfMonth}", Type.bodyMedium, HR.White)
                Spacer(Modifier.weight(1f))
                T(if (e.value != null) "${value(e.value)} ${h.unit ?: ""}" else "✓", Type.bodyMedium, if (e.record) HR.Gold else HR.NeonCyan, weight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Box(Modifier.fillMaxSize().padding(32.px), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.px)) {
            T("🏁", Style(57.fs, 64.fs, FontWeight.Bold), HR.White)
            T("No habits yet", Type.headlineMedium, HR.White)
        }
    }
}

/** Values print like the app's Float: "5.6", "30.0". */
private fun value(v: Double?) = v?.toFloat()?.toString() ?: ""
