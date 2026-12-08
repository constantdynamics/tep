package nl.constantdynamics.geschiedenis.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.data.SavedView
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.logic.Era
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.logic.storyChain
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.DiscoveryView
import nl.constantdynamics.geschiedenis.ui.EventDetail
import nl.constantdynamics.geschiedenis.ui.FilterPanel
import nl.constantdynamics.geschiedenis.ui.Legend
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Look
import nl.constantdynamics.geschiedenis.ui.RoundIcon
import nl.constantdynamics.geschiedenis.ui.Slate
import nl.constantdynamics.geschiedenis.ui.StoryView
import nl.constantdynamics.geschiedenis.ui.T
import nl.constantdynamics.geschiedenis.ui.Timeline
import nl.constantdynamics.geschiedenis.ui.TimelineState
import nl.constantdynamics.geschiedenis.ui.YearScrubber
import nl.constantdynamics.geschiedenis.ui.ld
import kotlin.math.roundToInt

/** A newer version of the app, to download. */
data class AppUpdate(val version: String, val url: String)

/**
 * The phone app Tijdlijn: the web app's timeline for one hand. On top the title, filters and the quick jumps
 * (Oudheid … Nu); in the middle the timeline (drag, pinch, tap); below the colours, the zoom and the time slider.
 * A tap on an event opens its details from below; "Ontdek!" spins the wheel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TijdlijnPhone(
    catalog: Catalog?,
    prefs: TijdlijnPrefs,
    version: String,
    onOpenUrl: (String) -> Unit,
    update: AppUpdate? = null,
    font: FontFamily = FontFamily.Default,
) {
    CompositionLocalProvider(LocalLook provides Look(1f, font)) {
        Box(Modifier.fillMaxSize().background(Slate.Bg)) {
            if (catalog == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Slate.Blue)
            } else {
                PhoneContent(catalog, prefs, version, onOpenUrl, update)
            }
        }
    }
}

private enum class Panel { DETAIL, FILTERS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneContent(catalog: Catalog, prefs: TijdlijnPrefs, version: String, onOpenUrl: (String) -> Unit, update: AppUpdate?) {
    val scope = rememberCoroutineScope()
    var filters by remember { mutableStateOf(prefs.filters()) }
    val saved = remember { prefs.view() }
    val state = remember { TimelineState(saved?.center ?: 1500.0, saved?.yearsPerDp ?: 1.2) }
    val shown = remember(catalog, filters) { catalog.events.filtered(filters) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var story by remember { mutableStateOf<List<Event>?>(null) }
    var discover by remember { mutableStateOf(false) }
    val selected = selectedId?.let { catalog[it] }

    LaunchedEffect(filters) { prefs.saveFilters(filters) }
    LaunchedEffect(state) {
        snapshotFlow { SavedView(state.center, state.yearsPerDp) }.collectLatest {
            delay(1000)
            prefs.saveView(it)
        }
    }

    fun goTo(e: Event, open: Boolean = true) {
        selectedId = e.id
        if (open) panel = Panel.DETAIL
        scope.launch { state.goTo(e.id, e.start, e.end, maxYearsPerDp = 0.4) }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        // Title bar.
        Row(Modifier.fillMaxWidth().padding(start = 16.ld, end = 10.ld, top = 8.ld, bottom = 4.ld), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AccessTime, null, tint = Slate.Blue, modifier = Modifier.size(20.ld))
            Spacer(Modifier.width(8.ld))
            T("Tijdlijn", 18, Slate.Text, FontWeight.Bold)
            T(".", 18, Slate.Blue, FontWeight.Bold)
            Spacer(Modifier.width(6.ld))
            T("v$version", 11, Slate.YearLabel)
            Spacer(Modifier.weight(1f))
            if (update != null) {
                Row(
                    Modifier.padding(end = 8.ld).clip(RoundedCornerShape(50)).background(Slate.Emerald.copy(alpha = 0.15f))
                        .clickable { onOpenUrl(update.url) }.padding(horizontal = 10.ld, vertical = 6.ld),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Download, "Nieuwe versie", tint = Slate.Emerald, modifier = Modifier.size(15.ld))
                    Spacer(Modifier.width(4.ld))
                    T(update.version, 12, Slate.Emerald, FontWeight.SemiBold)
                }
            }
            FilterButton(filters) { panel = Panel.FILTERS }
        }

        // Quick jumps.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.ld, vertical = 6.ld),
            horizontalArrangement = Arrangement.spacedBy(6.ld),
        ) {
            Era.entries.forEach { era ->
                T(
                    era.label, 13, Slate.Dim, FontWeight.Medium,
                    Modifier.clip(RoundedCornerShape(8.ld)).background(Slate.Surface).border(1.ld, Slate.Lighter, RoundedCornerShape(8.ld))
                        .clickable { scope.launch { state.animateFit(era.from.toDouble(), era.to.toDouble()) } }
                        .padding(horizontal = 12.ld, vertical = 7.ld),
                )
            }
        }

        // The timeline.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Timeline(
                events = shown, state = state, colorMode = filters.colorMode, selectedId = selectedId,
                onSelect = { e ->
                    if (selectedId == e.id && panel == null) panel = Panel.DETAIL
                    else { selectedId = e.id; panel = Panel.DETAIL }
                },
                onTapEmpty = { selectedId = null },
                modifier = Modifier.fillMaxSize(),
                // The zoom is shown below, next to the year; here it would sit under the Ontdek button.
                showZoomLabel = false,
            )
            if (shown.isEmpty()) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                T("🔍", 36)
                T("Geen gebeurtenissen met deze filters.", 14, Slate.Dim, modifier = Modifier.padding(top = 8.ld))
                T(
                    "Wis filters", 14, Slate.Blue, FontWeight.Medium,
                    Modifier.padding(top = 6.ld).clip(RoundedCornerShape(8.ld)).clickable { filters = filters.cleared() }.padding(8.ld),
                )
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.ld, bottom = 16.ld).size(56.ld).shadow(10.ld, CircleShape)
                    .clip(CircleShape).background(Brush.linearGradient(listOf(Slate.Purple600, Slate.Pink600)))
                    .clickable { discover = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, "Ontdek een willekeurige gebeurtenis", tint = Slate.Text, modifier = Modifier.size(26.ld))
            }
        }

        // Colours, zoom and the time slider.
        Column(Modifier.fillMaxWidth().background(Slate.Surface.copy(alpha = 0.6f)).padding(horizontal = 12.ld, vertical = 8.ld)) {
            Legend(filters.colorMode, Modifier.fillMaxWidth().padding(bottom = 10.ld, start = 4.ld), oneLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Rounded.ZoomOut, "Uitzoomen", { scope.launch { state.zoomStep(1 / 2.0) } }, size = 40, enabled = state.yearsPerDp < Zoom.MAX)
                Column(Modifier.weight(1f).padding(horizontal = 10.ld)) {
                    Position(state)
                    YearScrubber(state, shown, Modifier.fillMaxWidth().height(40.ld))
                }
                RoundIcon(Icons.Rounded.ZoomIn, "Inzoomen", { scope.launch { state.zoomStep(2.0) } }, size = 40, enabled = state.yearsPerDp > Zoom.MIN)
            }
        }
    }

    // Details and filters slide up from below.
    val current = panel
    if (current != null && (current == Panel.FILTERS || selected != null)) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = current == Panel.FILTERS)
        ModalBottomSheet(
            onDismissRequest = { panel = null },
            sheetState = sheet,
            containerColor = Slate.Surface,
            scrimColor = Color.Black.copy(alpha = 0.3f),
        ) {
            if (current == Panel.DETAIL && selected != null) {
                EventDetail(
                    selected, catalog,
                    onNavigate = { goTo(it) },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                    onStory = { e -> story = catalog.storyChain(e.id, among = shown.ifEmpty { catalog.events }) },
                    onOpenUrl = onOpenUrl,
                )
            } else {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.ld).navigationBarsPadding()) {
                    T("Filters", 18, Slate.Text, FontWeight.Bold, Modifier.padding(bottom = 14.ld))
                    FilterPanel(
                        filters, { filters = it }, catalog.events, shown.size,
                        onPick = { e -> panel = null; goTo(e) },
                    )
                    val m = catalog.meta
                    T(
                        "Gegevens uit Tijdlijn ${m.appVersion} (${m.dataUpdated}) · ${catalog.events.size} gebeurtenissen",
                        11, Slate.YearLabel, modifier = Modifier.padding(vertical = 16.ld),
                    )
                }
            }
        }
    }

    story?.let { chain ->
        Dialog(onDismissRequest = { story = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            StoryView(
                chain, onClose = { story = null },
                onShow = { e -> story = null; goTo(e) },
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.86f),
            )
        }
    }

    if (discover) {
        Dialog(onDismissRequest = { discover = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            DiscoveryView(
                shown.ifEmpty { catalog.events },
                onShow = { e -> discover = false; goTo(e) },
                onClose = { discover = false },
                modifier = Modifier.fillMaxWidth(0.88f),
            )
        }
    }
}

/** "1492 · Eeuwen": the year in the middle and the zoom. Its own composable, so only this text follows the finger. */
@Composable
private fun Position(state: TimelineState) {
    Row(Modifier.padding(bottom = 4.ld), verticalAlignment = Alignment.CenterVertically) {
        T(formatYear(state.center.roundToInt()), 13, Slate.Text, FontWeight.SemiBold)
        T("  ·  ${Zoom.label(state.yearsPerDp)}", 12, Slate.Dim)
    }
}

@Composable
private fun FilterButton(filters: Filters, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.ld)).background(Slate.Surface).border(1.ld, Slate.Border, RoundedCornerShape(10.ld))
            .clickable(onClick = onClick).padding(horizontal = 12.ld, vertical = 8.ld),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.FilterList, null, tint = Slate.Text, modifier = Modifier.size(16.ld))
        Spacer(Modifier.width(6.ld))
        T("Filters", 14, Slate.Text)
        if (filters.count > 0) {
            Spacer(Modifier.width(6.ld))
            Box(Modifier.size(20.ld).clip(CircleShape).background(Slate.Blue600), contentAlignment = Alignment.Center) {
                T(filters.count.toString(), 11, Slate.Text, FontWeight.Bold)
            }
        }
    }
}
