package nl.constantdynamics.geschiedenis.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.geschiedenis.logic.contemporaneous
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event

/**
 * Everything about one event (the web app's EventDetail): emoji, name, theme and region, the years, the description,
 * where in the world, causes and effects, the fun facts (one per tap), the thought-provoking question, what happened
 * at the same time and what is related. A tap on another event goes there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventDetail(
    event: Event,
    catalog: Catalog,
    onNavigate: (Event) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onStory: ((Event) -> Unit)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
    showMap: Boolean = true,
) {
    val related = remember(event, catalog) { catalog.all(event.related) }
    val causes = remember(event, catalog) { catalog.all(event.causes) }
    val effects = remember(event, catalog) { catalog.all(event.effects) }
    val together = remember(event, catalog) { catalog.contemporaneous(event) }
    var factsShown by remember(event.id) { mutableIntStateOf(0) }
    val cat = Color(event.category.argb)
    val reg = Color(event.region.argb)

    Column(modifier.verticalScroll(rememberScrollState())) {
        // Header.
        Row(Modifier.fillMaxWidth().padding(16.ld), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                T(event.emoji, 32)
                Spacer(Modifier.height(6.ld))
                T(event.name, 19, Slate.Text, FontWeight.Bold, lineHeight = 24.lsp)
                event.subCategory?.let { T(it, 12, Slate.Dim, modifier = Modifier.padding(top = 2.ld)) }
            }
            if (onClose != null) RoundIcon(Icons.Rounded.Close, "Sluiten", onClose, size = 38, bg = Slate.Bg)
        }
        FlowRow(Modifier.padding(horizontal = 16.ld), horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
            Badge("${event.category.icon} ${event.category.label}", cat)
            event.extraCategories.forEach { Badge("${it.icon} ${it.label}", Color(it.argb), 0.12f) }
            Badge(event.region.label, reg)
            event.uncertainty.label?.let { Badge(it, Slate.Amber) }
        }
        if (event.tags.isNotEmpty()) {
            FlowRow(Modifier.padding(start = 16.ld, end = 16.ld, top = 8.ld), horizontalArrangement = Arrangement.spacedBy(6.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                event.tags.forEach { tag ->
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Slate.Bg).border(1.ld, Slate.Lighter, RoundedCornerShape(50))
                            .padding(horizontal = 8.ld, vertical = 3.ld),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Sell, null, tint = Slate.Dim, modifier = Modifier.size(10.ld))
                        Spacer(Modifier.width(4.ld))
                        T(tag, 11, Slate.Dim)
                    }
                }
            }
        }
        Box(Modifier.padding(top = 14.ld).fillMaxWidth().height(1.ld).background(Slate.Lighter))

        Column(Modifier.padding(16.ld), verticalArrangement = Arrangement.spacedBy(18.ld)) {
            Column {
                T(event.span, 15, Slate.Text, FontWeight.SemiBold)
                if (event.years > 0) T("${event.years} jaar", 12, Slate.Dim)
            }
            if (event.description.isNotBlank()) T(event.description, 15, Slate.Dim, lineHeight = 22.lsp)

            if (showMap) WorldMap(event.region, Modifier.fillMaxWidth().aspectRatio(2.3f))

            if (onStory != null) TintButton("Open in verhaallijn-modus", Icons.AutoMirrored.Rounded.MenuBook, Slate.Purple, { onStory(event) })

            if (causes.isNotEmpty()) Column {
                Section(Icons.AutoMirrored.Rounded.ArrowBack, "Oorzaken", Slate.Orange)
                causes.forEach { EventRow(it, { onNavigate(it) }, Slate.Orange) }
            }
            if (effects.isNotEmpty()) Column {
                Section(Icons.AutoMirrored.Rounded.ArrowForward, "Gevolgen", Slate.Emerald)
                effects.forEach { EventRow(it, { onNavigate(it) }, Slate.Emerald) }
            }

            if (event.funFacts.isNotEmpty()) Column {
                Section(Icons.Rounded.Lightbulb, "Wist je dat…", Slate.Yellow)
                event.funFacts.take(factsShown).forEachIndexed { i, fact ->
                    AnimatedVisibility(true, enter = fadeIn() + expandVertically()) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.ld).clip(RoundedCornerShape(10.ld)).background(Slate.Bg)
                                .border(1.ld, Slate.Lighter, RoundedCornerShape(10.ld)).padding(12.ld),
                        ) {
                            T("${i + 1}", 13, Slate.Yellow, FontWeight.Bold, Modifier.width(20.ld))
                            T(fact, 14, Slate.Dim, lineHeight = 21.lsp)
                        }
                    }
                }
                if (factsShown < event.funFacts.size) {
                    val label = if (factsShown == 0) "Tik voor een weetje" else "Tik voor het volgende weetje"
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.ld).clip(RoundedCornerShape(10.ld))
                            .background(Slate.Yellow.copy(alpha = 0.1f)).border(1.ld, Slate.Yellow.copy(alpha = 0.35f), RoundedCornerShape(10.ld))
                            .clickable { factsShown++ }.padding(horizontal = 14.ld, vertical = 12.ld),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T("💡", 16)
                        Spacer(Modifier.width(10.ld))
                        T(label, 14, Slate.Yellow, FontWeight.Medium, Modifier.weight(1f))
                        T("${factsShown + 1} / ${event.funFacts.size}", 12, Slate.Yellow.copy(alpha = 0.7f))
                    }
                }
            }

            event.teaser?.let { q ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.ld))
                        .background(Brush.horizontalGradient(listOf(Color(0x4D581C87), Color(0x4D831843))))
                        .border(1.ld, Slate.Purple.copy(alpha = 0.3f), RoundedCornerShape(10.ld)).padding(12.ld),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.HelpOutline, null, tint = Slate.Purple, modifier = Modifier.size(15.ld))
                        Spacer(Modifier.width(6.ld))
                        T("DENKPRIKKEL", 12, Color(0xFFD8B4FE), FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.ld))
                    T(q, 14, Color(0xFFE9D5FF), lineHeight = 20.lsp)
                }
            }

            if (together.isNotEmpty()) Column {
                Section(Icons.Rounded.Link, "Tegelijkertijd", Slate.Blue)
                together.forEach { EventRow(it, { onNavigate(it) }) }
            }
            if (related.isNotEmpty()) Column {
                Section(null, "Gerelateerd")
                related.forEach { EventRow(it, { onNavigate(it) }) }
            }

            if (onOpenUrl != null) TintButton("Vertel me meer — Wikipedia", Icons.AutoMirrored.Rounded.OpenInNew, Slate.Blue, { onOpenUrl(event.wikipedia) })

            Column {
                Row {
                    T("Populariteit", 12, Slate.Dim, modifier = Modifier.weight(1f))
                    T("${event.popularity}/100", 12, Slate.Dim)
                }
                Box(Modifier.padding(top = 4.ld).fillMaxWidth().height(6.ld).clip(RoundedCornerShape(50)).background(Slate.Bg)) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(event.popularity / 100f).clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFFA855F7)))),
                    )
                }
            }
        }
    }
}
