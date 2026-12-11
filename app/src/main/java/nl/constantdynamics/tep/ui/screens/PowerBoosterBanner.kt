package nl.constantdynamics.tep.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.ui.OrbitIcons
import nl.constantdynamics.tep.ui.Styles
import java.time.LocalDateTime

/** Something ticked off on Tep that can still be undone: the moment's id and what was done ("Schouders los"). */
data class PbUndo(val momentId: String, val title: String)

/**
 * A Power Booster moment at hand, as a small banner top left over whatever screen is up: the rotation goes on.
 * A tap opens Gedaan, Later and Andere optie below it (Later and Andere optie show their choices in the same place),
 * with the exercise's film above them when there is one.
 * Left open, it folds back after half a minute. In the same place, [undo] offers to undo what was just ticked off,
 * here or on the Power Booster screen; [onUndo] changes it (null when it is gone).
 */
@Composable
fun PowerBoosterBanner(
    moment: PowerBooster.Moment?,
    now: LocalDateTime,
    taps: PbTaps,
    undo: PbUndo?,
    onUndo: (PbUndo?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = Styles.PowerBooster
    var open by remember(moment?.id) { mutableStateOf(false) }
    var panel by remember(moment?.id) { mutableStateOf(BannerPanel.BUTTONS) }
    LaunchedEffect(open, panel) {
        if (open) {
            delay(30_000)
            open = false
            panel = BannerPanel.BUTTONS
        }
    }
    fun close() {
        open = false
        panel = BannerPanel.BUTTONS
    }

    PrefetchPbFilm(moment?.film)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (undo != null) {
            UndoPill(undo.title) { taps.undo(undo.momentId); onUndo(null) }
        } else if (moment != null) {
            val m = moment
            MomentPill(m, now, open) { if (open) close() else open = true }
            AnimatedVisibility(open, enter = fadeIn(tween(250)) + expandVertically(tween(250)), exit = fadeOut(tween(200)) + shrinkVertically(tween(200))) {
                Column(
                    Modifier.padding(bottom = 12.dp).shadow(12.dp, PanelShape).clip(PanelShape).background(style.card).padding(12.dp)
                        .width(IntrinsicSize.Max),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                if (panel == BannerPanel.BUTTONS && pbFilmReady(m.film)) {
                    PbFilm(m.film, m.title, Modifier.width(280.dp).align(Alignment.CenterHorizontally))
                }
                when (panel) {
                    BannerPanel.BUTTONS -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BannerButton("Gedaan", "check", filled = true) {
                            taps.action("done", m.id, 0, null)
                            onUndo(PbUndo(m.id, m.title))
                            close()
                        }
                        BannerButton("Later", "clock") { panel = BannerPanel.LATER }
                        if (m.choices.isNotEmpty()) BannerButton("Andere optie", "arrows-clockwise") { panel = BannerPanel.OPTIONS }
                    }
                    BannerPanel.LATER -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(15 to "15 min", 30 to "30 min", 60 to "1 uur").forEach { (minutes, label) ->
                            BannerButton(label, "clock") {
                                taps.action("later", m.id, minutes, null)
                                close()
                            }
                        }
                        BannerButton("Terug", "caret-left", quiet = true) { panel = BannerPanel.BUTTONS }
                    }
                    BannerPanel.OPTIONS -> {
                        m.choices.forEach { c ->
                            Row(
                                Modifier.fillMaxWidth().widthIn(max = 560.dp).heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(style.bg)
                                    .clickable {
                                        taps.action("choose", m.id, 0, c.id)
                                        onUndo(PbUndo(m.id, c.title))
                                        close()
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(OrbitIcons.get(c.icon), null, tint = style.accent, modifier = Modifier.size(24.dp))
                                Column(Modifier.padding(start = 14.dp)) {
                                    OText(c.title, style.text, 20.sp, FontWeight.Medium)
                                    if (c.sub.isNotBlank()) OText(c.sub, style.dim, 16.sp)
                                }
                            }
                        }
                        BannerButton("Terug", "caret-left", quiet = true) { panel = BannerPanel.BUTTONS }
                    }
                }
                }
            }
        }
    }
}

private enum class BannerPanel { BUTTONS, LATER, OPTIONS }

private val PillShape = RoundedCornerShape(28.dp)
private val PanelShape = RoundedCornerShape(26.dp)

/** The moment in one line: its icon, its title and when ("nu" once its time has come). */
@Composable
private fun MomentPill(m: PowerBooster.Moment, now: LocalDateTime, open: Boolean, onClick: () -> Unit) {
    val style = Styles.PowerBooster
    val color = kindColor(m.kind)
    val t = m.time
    val whenText = when {
        t == null -> ""
        !now.isBefore(t) -> "nu"
        else -> "%02d:%02d".format(t.hour, t.minute)
    }
    Row(
        Modifier.padding(bottom = 4.dp).shadow(10.dp, PillShape).clip(PillShape).background(style.card).border(1.dp, style.accent.copy(alpha = 0.55f), PillShape)
            .clickable(onClick = onClick).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(OrbitIcons.get(m.icon), null, tint = color, modifier = Modifier.size(20.dp))
        }
        OText(m.title, style.text, 20.sp, FontWeight.Medium, modifier = Modifier.padding(start = 12.dp).widthIn(max = 420.dp))
        if (whenText.isNotEmpty()) OText("  ·  $whenText", style.accent, 18.sp, FontWeight.Medium)
        Icon(
            OrbitIcons.get(if (open) "caret-up" else "caret-down"), if (open) "Inklappen" else "Gedaan, Later of Andere optie",
            tint = style.dim, modifier = Modifier.padding(start = 10.dp).size(18.dp),
        )
    }
}

@Composable
private fun UndoPill(title: String, onUndo: () -> Unit) {
    val style = Styles.PowerBooster
    Row(
        Modifier.padding(bottom = 4.dp).shadow(10.dp, PillShape).clip(PillShape).background(style.card).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OrbitIcons.get("check"), null, tint = style.good, modifier = Modifier.size(20.dp))
        OText("  $title afgevinkt", style.text, 18.sp, modifier = Modifier.widthIn(max = 420.dp))
        OText(
            "Ongedaan maken", style.accent, 18.sp, FontWeight.Medium,
            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onUndo)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

/** Smaller than the buttons on the Power Booster screen, but still easy to hit on a tablet. */
@Composable
private fun BannerButton(label: String, icon: String, filled: Boolean = false, quiet: Boolean = false, onClick: () -> Unit) {
    val style = Styles.PowerBooster
    val ink = if (filled) Color(0xFF1E150F) else if (quiet) style.dim else style.text
    Row(
        Modifier.heightIn(min = 56.dp).clip(PillShape)
            .background(if (filled) style.accent else if (quiet) Color.Transparent else style.bg)
            .then(if (filled || quiet) Modifier else Modifier.border(1.5.dp, style.dim.copy(alpha = 0.5f), PillShape))
            .clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OrbitIcons.get(icon), null, tint = ink, modifier = Modifier.size(22.dp))
        OText(label, ink, 20.sp, FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    }
}
