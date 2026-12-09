package nl.constantdynamics.geschiedenis.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Place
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import nl.constantdynamics.geschiedenis.logic.ColorMode
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Precision
import nl.constantdynamics.geschiedenis.model.World
import nl.constantdynamics.geschiedenis.ui.MapStyle
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.WorldMap
import nl.constantdynamics.geschiedenis.ui.placeLabel
import nl.constantdynamics.geschiedenis.ui.GameIcon
import nl.constantdynamics.geschiedenis.ui.tablet.dashSpan
import nl.constantdynamics.geschiedenis.ui.tablet.yearsLong

/** The tag of the event page that scrolls, for tests. */
internal const val DETAIL_PAGE = "detail-page"

/**
 * An event, full screen: its years large in gold, its name, theme and region, what it was, a map of where, the fun
 * facts one at a time, a question to think about and what it is connected to. "Toon op de tijdlijn" stays at the
 * bottom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NightDetail(
    e: Event,
    catalog: Catalog,
    world: World?,
    colorMode: ColorMode,
    /** Its own for each page, so a new page starts at the top and back returns to where it was. */
    scroll: ScrollState,
    onBack: () -> Unit,
    onShow: (Event) -> Unit,
    onOpen: (Event) -> Unit,
    onStory: (Event) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var fact by remember(e.id) { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Night.Sky).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag(DETAIL_PAGE).verticalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                NightIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Terug naar de tijdlijn", onBack)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { onOpenUrl(e.wikipedia) }.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NText("Wikipedia", 15f, Night.Gold2, weight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Night.Gold2, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            val years = dashSpan(e).replace(" — ", "—")
            val big = when {
                years.length <= 9 -> 56f
                years.length <= 13 -> 44f
                else -> 34f
            }
            // The years, and the event's icon beside them, above its name.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // As large as fits beside the icon.
                    BasicText(
                        years,
                        style = TextStyle(
                            color = Night.Gold, fontSize = big.sp, fontFamily = Night.Display, fontWeight = FontWeight.SemiBold,
                            lineHeight = (big + 4).sp, letterSpacing = (-0.03).em,
                        ),
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = big.sp, stepSize = 2.sp),
                    )
                    Spacer(Modifier.height(4.dp))
                    NText(yearsLong(e) ?: " ", 14f, Night.Dim, display = true)
                }
                Spacer(Modifier.width(12.dp))
                GameIcon(e.icon, Night.Gold, Modifier.size(64.dp))
            }
            Spacer(Modifier.height(8.dp))
            NText(e.name, 30f, Night.Text, Modifier.semantics { heading() }, display = true, weight = FontWeight.SemiBold, lineHeight = 36f)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineChip(e.category.label, Color(e.category.argb))
                OutlineChip(e.region.label, Color(e.region.argb))
            }
            if (e.description.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                NText(e.description, 16f, Night.Sub, lineHeight = 24f)
            }

            // Where.
            Spacer(Modifier.height(18.dp))
            WorldMap(e, MapStyle.Night, Modifier.fillMaxWidth().aspectRatio(372f / 224f))
            val place = e.place
            if (place != null) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, null, tint = Night.Gold, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    NText(placeLabel(place, world), 13f, Night.Sub, Modifier.weight(1f), maxLines = 1)
                    if (place.precision != Precision.REGION) NText(place.coordinates, 12f, Night.Dim, display = true, maxLines = 1)
                }
            }

            // The fun facts, one at a time.
            if (e.funFacts.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, null, tint = Night.Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    NText("Weetje", 13f, Night.Gold, display = true, caps = true)
                    Spacer(Modifier.width(10.dp))
                    PagerDots(e.funFacts.size, fact)
                    Spacer(Modifier.weight(1f))
                    if (e.funFacts.size > 1) {
                        NightIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Vorig weetje", { fact = (fact + e.funFacts.size - 1) % e.funFacts.size }, size = 36, plain = false)
                        Spacer(Modifier.width(8.dp))
                        NightIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Volgend weetje", { fact = (fact + 1) % e.funFacts.size }, size = 36)
                    }
                }
                Spacer(Modifier.height(8.dp))
                NText(e.funFacts[fact.coerceIn(0, e.funFacts.lastIndex)], 16f, Night.Text, lineHeight = 24f)
            }

            e.teaser?.let { q ->
                Spacer(Modifier.height(18.dp))
                Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, tint = Night.Violet, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    NText("Denkprikkel", 13f, Night.Violet, display = true, caps = true)
                }
                Spacer(Modifier.height(6.dp))
                NText(q, 16f, Night.Text, lineHeight = 24f)
            }

            // What it is connected to.
            val links = remember(e.id) { catalog.all(e.causes + e.related + e.effects).distinctBy { it.id }.filter { it.id != e.id }.take(6) }
            if (links.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                NText("Verbonden", 13f, Night.Gold, display = true, caps = true)
                Spacer(Modifier.height(4.dp))
                links.forEach { o -> RelatedRow(o, colorMode) { onOpen(o) } }
            }
            Spacer(Modifier.height(16.dp))
            LineButton("Open als verhaallijn", Icons.AutoMirrored.Outlined.MenuBook, { onStory(e) })
        }

        // "Toon op de tijdlijn", over a fade.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Night.Sky.copy(alpha = 0f), 0.4f to Night.Sky))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 16.dp),
        ) {
            GoldButton("Toon op de tijdlijn", { onShow(e) }, Modifier.fillMaxWidth())
        }
    }
}

/** An event in a list: its line, its name and its years. */
@Composable
internal fun RelatedRow(e: Event, colorMode: ColorMode, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineSwatch(if (colorMode == ColorMode.THEMA) Night.line(e.category) else Night.line(e.region.argb), width = 26)
        Spacer(Modifier.width(12.dp))
        NText(e.name, 15f, Night.Text, Modifier.weight(1f), weight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        NText(e.span, 14f, Night.Dim, display = true, maxLines = 1)
    }
}
