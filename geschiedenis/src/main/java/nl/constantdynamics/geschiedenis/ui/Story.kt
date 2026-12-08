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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import nl.constantdynamics.geschiedenis.logic.weightedPick
import nl.constantdynamics.geschiedenis.model.Event

/** The web app's story mode: a chain of causes and effects, one event at a time, with "Vorige" and "Volgende". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryView(chain: List<Event>, onClose: () -> Unit, onShow: (Event) -> Unit, modifier: Modifier = Modifier) {
    var index by remember(chain) { mutableIntStateOf(0) }
    Column(modifier.clip(RoundedCornerShape(18.ld)).background(Slate.Surface).border(1.ld, Slate.Lighter, RoundedCornerShape(18.ld))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.ld, vertical = 12.ld), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Slate.Purple, modifier = Modifier.size(16.ld))
            Spacer(Modifier.width(10.ld))
            T("Verhaallijn-modus", 14, Slate.Text, FontWeight.SemiBold, Modifier.weight(1f))
            if (chain.isNotEmpty()) T("${index + 1} / ${chain.size}", 12, Slate.Dim, modifier = Modifier.padding(end = 10.ld))
            RoundIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 34, bg = Slate.Bg)
        }
        if (chain.isEmpty()) {
            T("Geen verhaallijn beschikbaar voor dit event.", 14, Slate.Dim, modifier = Modifier.padding(20.ld))
            return@Column
        }
        Box(Modifier.fillMaxWidth().height(4.ld).background(Slate.Bg)) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth((index + 1f) / chain.size)
                    .background(Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFFEC4899)))),
            )
        }
        AnimatedContent(index, Modifier.weight(1f, fill = false), transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "story") { i ->
            val e = chain[i]
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.ld), verticalArrangement = Arrangement.spacedBy(14.ld)) {
                Row(verticalAlignment = Alignment.Top) {
                    T(e.emoji, 38)
                    Spacer(Modifier.width(12.ld))
                    Column {
                        T(e.name, 20, Slate.Text, FontWeight.Bold, lineHeight = 25.lsp)
                        Spacer(Modifier.height(6.ld))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                            Badge("${e.category.icon} ${e.category.label}", Color(e.category.argb))
                            Badge(e.region.label, Color(e.region.argb))
                            T(e.span, 12, Slate.Dim, modifier = Modifier.padding(top = 4.ld))
                        }
                    }
                }
                WorldMap(e.region, Modifier.fillMaxWidth().aspectRatio(2.6f))
                T(e.description, 14, Slate.Dim, lineHeight = 21.lsp)
                e.funFacts.firstOrNull()?.let { fact ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.ld)).background(Color(0x33713F12))
                            .border(1.ld, Slate.Yellow.copy(alpha = 0.3f), RoundedCornerShape(10.ld)).padding(12.ld),
                    ) {
                        T("💡 Wist je dat…", 12, Slate.Yellow, FontWeight.SemiBold)
                        T(fact, 13, Slate.Dim, lineHeight = 19.lsp)
                    }
                }
                Column {
                    T("VERHAALLIJN", 11, Slate.Dim, FontWeight.SemiBold, Modifier.padding(bottom = 6.ld))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                        chain.forEachIndexed { j, c ->
                            val on = j == i
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (on) Slate.Purple.copy(alpha = 0.2f) else Slate.Bg)
                                    .border(1.ld, if (on) Slate.Purple.copy(alpha = 0.5f) else Slate.Lighter, RoundedCornerShape(50))
                                    .clickable { index = j }.padding(horizontal = 9.ld, vertical = 5.ld),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                T(c.emoji, 12)
                                Spacer(Modifier.width(4.ld))
                                T(c.name, 11, if (on) Color(0xFFD8B4FE) else if (j < i) Slate.YearLabel else Slate.Dim, maxLines = 1, modifier = Modifier.width(72.ld))
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.ld), verticalAlignment = Alignment.CenterVertically) {
            TintButton("Vorige", Icons.Rounded.ChevronLeft, Slate.Dim, { if (index > 0) index-- }, Modifier.weight(1f))
            T(
                "Op tijdlijn", 13, Slate.Blue, FontWeight.Medium,
                Modifier.padding(horizontal = 8.ld).clip(RoundedCornerShape(8.ld)).clickable { onShow(chain[index]) }.padding(8.ld),
            )
            TintButton("Volgende", Icons.Rounded.ChevronRight, Slate.Purple, { if (index < chain.lastIndex) index++ }, Modifier.weight(1f))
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
    Column(
        modifier.clip(RoundedCornerShape(20.ld)).background(Slate.Surface).border(1.ld, Slate.Lighter, RoundedCornerShape(20.ld)).padding(20.ld),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = Slate.Purple, modifier = Modifier.size(18.ld))
            Spacer(Modifier.width(8.ld))
            T("Ontdek!", 17, Slate.Text, FontWeight.Bold, Modifier.weight(1f))
            RoundIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 34, bg = Slate.Bg)
        }
        Spacer(Modifier.height(18.ld))
        val e = rolling
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.ld))
                .background(Brush.verticalGradient(listOf(Color(0x339333EA), Color(0x33DB2777))))
                .border(1.ld, if (result != null) Slate.Purple.copy(alpha = 0.6f) else Slate.Lighter, RoundedCornerShape(14.ld))
                .padding(18.ld),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            T(e?.emoji ?: "🎲", 44)
            Spacer(Modifier.height(8.ld))
            T(e?.name ?: "…", 17, Slate.Text, FontWeight.SemiBold, maxLines = 2)
            if (e != null) T("${e.category.icon} ${e.category.label} · ${e.span}", 12, Slate.Dim, maxLines = 1, modifier = Modifier.padding(top = 4.ld))
        }
        Spacer(Modifier.height(16.ld))
        val r = result
        Row(horizontalArrangement = Arrangement.spacedBy(10.ld)) {
            TintButton("Nog eens", null, Slate.Dim, { spin++ }, Modifier.weight(1f))
            TintButton("Bekijk", null, Slate.Purple, { if (r != null) onShow(r) }, Modifier.weight(1f))
        }
    }
}
