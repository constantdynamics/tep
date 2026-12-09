package nl.constantdynamics.geschiedenis.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.logic.weightedPick
import nl.constantdynamics.geschiedenis.model.Event

/**
 * The web app's story mode: a chain of causes and effects, one event at a time, with "Vorige" and "Volgende". The
 * small icons of the chain are in the colour of their theme or region ([colorMode]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryView(
    chain: List<Event>,
    onClose: () -> Unit,
    onShow: (Event) -> Unit,
    modifier: Modifier = Modifier,
    colorMode: ColorMode = ColorMode.THEMA,
) {
    var index by remember(chain) { mutableIntStateOf(0) }
    val look = LocalLook.current
    val p = look.palette
    Column(modifier.clip(RoundedCornerShape(18.ld)).background(p.panel).border(1.ld, p.line, RoundedCornerShape(18.ld))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.ld, vertical = 12.ld), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = p.accent, modifier = Modifier.size(16.ld))
            Spacer(Modifier.width(10.ld))
            T("Verhaallijn", 14, p.text, FontWeight.SemiBold, Modifier.weight(1f))
            if (chain.isNotEmpty()) T("${index + 1} / ${chain.size}", 12, p.sub, modifier = Modifier.padding(end = 10.ld))
            RoundIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 34, bg = p.ground)
        }
        if (chain.isEmpty()) {
            T("Geen verhaallijn beschikbaar voor dit event.", 14, p.sub, modifier = Modifier.padding(20.ld))
            return@Column
        }
        Box(Modifier.fillMaxWidth().height(4.ld).background(p.ground)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((index + 1f) / chain.size).background(p.accent))
        }
        AnimatedContent(index, Modifier.weight(1f, fill = false), transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "story") { i ->
            val e = chain[i]
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.ld), verticalArrangement = Arrangement.spacedBy(14.ld)) {
                Row(verticalAlignment = Alignment.Top) {
                    GameIcon(e.icon, p.icon, Modifier.padding(top = 2.ld).size(44.ld))
                    Spacer(Modifier.width(14.ld))
                    Column {
                        Text(e.name, color = p.text, fontSize = 22.lsp, fontFamily = look.display, fontWeight = FontWeight.SemiBold, lineHeight = 27.lsp)
                        Spacer(Modifier.height(6.ld))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                            // The colours toned to the screen's text, so they sit well on any palette.
                            Badge(e.category.label, mix(Color(e.category.argb), p.text, 0.4f), alpha = 0.14f)
                            Badge(e.region.label, mix(Color(e.region.argb), p.text, 0.4f), alpha = 0.14f)
                            T(e.span, 12, p.sub, modifier = Modifier.padding(top = 4.ld))
                        }
                    }
                }
                WorldMap(e, look.map, Modifier.fillMaxWidth().aspectRatio(2.6f).clip(RoundedCornerShape(8.ld)))
                T(e.description, 14, p.sub, lineHeight = 21.lsp)
                e.funFacts.firstOrNull()?.let { fact ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.ld)).background(p.accent.copy(alpha = 0.08f))
                            .border(1.ld, p.accent.copy(alpha = 0.3f), RoundedCornerShape(10.ld)).padding(12.ld),
                    ) {
                        T("WIST JE DAT", 11, p.accent, FontWeight.SemiBold, letterSpacing = 0.1.lsp)
                        Spacer(Modifier.height(4.ld))
                        T(fact, 13, p.sub, lineHeight = 19.lsp)
                    }
                }
                Column {
                    T("VERHAALLIJN", 11, p.dim, FontWeight.SemiBold, Modifier.padding(bottom = 6.ld))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                        chain.forEachIndexed { j, c ->
                            val on = j == i
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (on) p.accent.copy(alpha = 0.18f) else p.ground)
                                    .border(1.ld, if (on) p.accent.copy(alpha = 0.6f) else p.line, RoundedCornerShape(50))
                                    .clickable { index = j }.padding(horizontal = 9.ld, vertical = 5.ld),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GameIcon(c.icon, mix(c.color(colorMode), p.text, 0.3f), Modifier.size(14.ld))
                                Spacer(Modifier.width(5.ld))
                                T(c.name, 11, if (on) p.accent else if (j < i) p.dim else p.sub, maxLines = 1, modifier = Modifier.width(72.ld))
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.ld), verticalAlignment = Alignment.CenterVertically) {
            TintButton("Vorige", Icons.Rounded.ChevronLeft, p.sub, { if (index > 0) index-- }, Modifier.weight(1f))
            T(
                "Op tijdlijn", 13, p.accent, FontWeight.Medium,
                Modifier.padding(horizontal = 8.ld).clip(RoundedCornerShape(8.ld)).clickable { onShow(chain[index]) }.padding(8.ld),
            )
            TintButton("Volgende", Icons.Rounded.ChevronRight, p.accent, { if (index < chain.lastIndex) index++ }, Modifier.weight(1f))
        }
    }
}

/** The web app's discovery wheel: names roll by, slow down, and stop on an event (weighted by popularity). */
@Composable
fun DiscoveryView(events: List<Event>, onShow: (Event) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var spin by remember { mutableIntStateOf(1) }
    var rolling by remember { mutableStateOf<Event?>(null) }
    var result by remember { mutableStateOf<Event?>(null) }
    LaunchedEffect(spin) {
        if (events.isEmpty()) return@LaunchedEffect
        result = null
        val final = events.weightedPick() ?: return@LaunchedEffect
        for (i in 0 until 20) {
            rolling = events.random()
            delay(80L + i * 12L)
        }
        rolling = final
        result = final
    }
    val look = LocalLook.current
    val p = look.palette
    Column(
        modifier.clip(RoundedCornerShape(20.ld)).background(p.panel).border(1.ld, p.line, RoundedCornerShape(20.ld)).padding(20.ld),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(18.ld))
            Spacer(Modifier.width(8.ld))
            Text("Ontdek", Modifier.weight(1f), p.text, 19.lsp, fontFamily = look.display, fontWeight = FontWeight.SemiBold)
            RoundIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 34, bg = p.ground)
        }
        Spacer(Modifier.height(18.ld))
        val e = rolling
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.ld))
                .background(p.ground)
                .border(1.ld, if (result != null) p.accent.copy(alpha = 0.7f) else p.line, RoundedCornerShape(14.ld))
                .padding(18.ld),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameIcon(e?.icon ?: DICE_ICON, p.icon, Modifier.size(52.ld))
            Spacer(Modifier.height(8.ld))
            T(e?.name ?: "…", 17, p.text, FontWeight.SemiBold, maxLines = 2)
            if (e != null) {
                Row(Modifier.padding(top = 4.ld), verticalAlignment = Alignment.CenterVertically) {
                    GameIcon(e.category.icon, mix(Color(e.category.argb), p.text, 0.3f), Modifier.size(13.ld))
                    Spacer(Modifier.width(5.ld))
                    T("${e.category.label} · ${e.span}", 12, p.sub, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(16.ld))
        val r = result
        Row(horizontalArrangement = Arrangement.spacedBy(10.ld)) {
            TintButton("Nog eens", null, p.sub, { spin++ }, Modifier.weight(1f))
            TintButton("Bekijk", null, p.accent, { if (r != null) onShow(r) }, Modifier.weight(1f))
        }
    }
}
