package nl.constantdynamics.geschiedenis.ui.tablet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.constantdynamics.geschiedenis.logic.contemporaneous
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.World
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.GameIcon

private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII")

/** "67 jaar", "1 jaar", or nothing for an event of one year. */
internal fun yearsLong(e: Event): String? = when (val n = e.end - e.start) {
    0 -> null
    else -> "$n jaar"
}

/** "1452 — 1519", with the long dash of a title page. */
internal fun dashSpan(e: Event): String = if (e.start == e.end) formatYear(e.start) else "${formatYear(e.start)} — ${formatYear(e.end)}"

/**
 * An event as a plate in the atlas: its years in gold, its name, what it was, a question to think about and the fun
 * facts (one shown, the others a tap away); beside it a map of where it happened, what happened at the same time
 * (tap to go there) and the way to its story line.
 */
@Composable
internal fun Plate(
    e: Event,
    catalog: Catalog,
    world: World?,
    onClose: () -> Unit,
    onNavigate: (Event) -> Unit,
    onStory: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    var shown by remember(e.id) { mutableIntStateOf(1) }
    // A thin frame and a fainter one around it, as a plate is printed.
    Box(
        modifier.fillMaxSize().border(1.dp, Atlas.Faint).padding(5.dp).border(1.dp, Atlas.Rule).background(Atlas.Paper)
            .clickable(remember { MutableInteractionSource() }, null) {}
            .padding(start = 36.dp, end = 36.dp, top = 24.dp, bottom = 26.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Kicker(e, 0f, 17f, showYears = false)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).border(1.dp, Atlas.Rule, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Sluiten", onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Sluiten", tint = Atlas.Sub, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            DoubleRule()
            Spacer(Modifier.height(22.dp))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Each event its own scroll: a new plate starts at the top.
                val scroll = remember(e.id) { ScrollState(0) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameIcon(e.icon, Atlas.Text, Modifier.size(52.dp))
                        Spacer(Modifier.width(16.dp))
                        AText(dashSpan(e), 30f, Atlas.Gold, display = true, italic = true, lineHeight = 34f, maxLines = 1)
                        yearsLong(e)?.let { AText(it, 18f, Atlas.Dim, Modifier.padding(start = 12.dp)) }
                    }
                    Spacer(Modifier.height(6.dp))
                    AText(e.name, if (e.name.length > 26) 48f else 62f, display = true, weight = FontWeight.SemiBold, lineHeight = if (e.name.length > 26) 54f else 70f)
                    Spacer(Modifier.height(14.dp))
                    AText(e.description, 22f, Atlas.Sub, lineHeight = 33f)
                    e.teaser?.let { q ->
                        Spacer(Modifier.height(20.dp))
                        Column(Modifier.fillMaxWidth().border(1.dp, Atlas.Rule).background(Atlas.Ground.copy(alpha = 0.35f)).padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, tint = Atlas.Gold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                AText("Denkprikkel", 15f, Atlas.Gold, caps = true)
                            }
                            Spacer(Modifier.height(6.dp))
                            AText(q, 19f, Atlas.Text, lineHeight = 28f)
                        }
                    }
                    if (e.funFacts.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lightbulb, null, tint = Atlas.Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            AText("Weetjes", 16f, Atlas.Gold, caps = true)
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            e.funFacts.forEachIndexed { i, f ->
                                val numeral = ROMAN.getOrElse(i) { "${i + 1}" } + "."
                                if (i < shown) {
                                    Row {
                                        AText(numeral, 19f, Atlas.Gold, Modifier.width(40.dp), display = true, italic = true)
                                        AText(f, 19f, Atlas.Text, italic = true, lineHeight = 28f)
                                    }
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 30.dp)
                                            .clickable(role = Role.Button, onClickLabel = "Weetje ${i + 1} onthullen") { shown = i + 1 },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AText(numeral, 19f, Atlas.Gold, Modifier.width(40.dp), display = true, italic = true)
                                        Leader()
                                        AText("tik om te onthullen", 16f, Atlas.Dim, Modifier.padding(start = 6.dp), italic = true)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(56.dp))
                Column(Modifier.width(520.dp).fillMaxHeight()) {
                    FramedMap(e, world, "Kaart II", 502f, paper = Atlas.Ground)
                    val together = remember(e.id) { catalog.contemporaneous(e, 3) }
                    if (together.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Link, null, tint = Atlas.Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            AText("Tegelijkertijd", 16f, Atlas.Gold, caps = true)
                        }
                        Spacer(Modifier.height(8.dp))
                        together.forEach { o ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { onNavigate(o) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AText(o.name, 17f, Atlas.Text, Modifier.widthIn(max = 360.dp), maxLines = 1)
                                Leader()
                                AText(o.span, 16f, Atlas.Sub, display = true, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    AtlasButton("Open als verhaallijn", Icons.AutoMirrored.Outlined.MenuBook, { onStory(e) })
                }
            }
        }
    }
}
