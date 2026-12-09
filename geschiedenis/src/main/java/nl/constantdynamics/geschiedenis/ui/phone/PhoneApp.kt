package nl.constantdynamics.geschiedenis.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import nl.constantdynamics.geschiedenis.ui.LocalGameIcons
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.data.SavedView
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.logic.Era
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.logic.ongoing
import nl.constantdynamics.geschiedenis.logic.storyChain
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.DiscoveryView
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Look
import nl.constantdynamics.geschiedenis.ui.MapStyle
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.StoryView
import nl.constantdynamics.geschiedenis.ui.TimelineState
import nl.constantdynamics.geschiedenis.ui.rememberWorld
import kotlin.math.roundToInt

/** A newer version of the app, to download. */
data class AppUpdate(val version: String, val url: String)

/** The name of the timeline, on the phone and on Tep. */
const val APP_NAME = "HistoRoads"

/**
 * The phone app HistoRoads (formerly Tijdlijn), as Nachtlijn: history from top to bottom as lines of light on the night. On top the title,
 * search and filters, the eras and what runs through the view ("Lopend"); in the middle the timeline (drag, pinch,
 * tap); below the zoom and all of history as dots. A tap on a name opens the event full screen; the gold button
 * picks one at random. [font] is the text face (Inter); titles and years are in Space Grotesk.
 */
@Composable
fun TijdlijnPhone(
    catalog: Catalog?,
    prefs: TijdlijnPrefs,
    version: String,
    onOpenUrl: (String) -> Unit,
    update: AppUpdate? = null,
    font: FontFamily = FontFamily.Default,
) {
    CompositionLocalProvider(
        LocalLook provides Look(1f, font, Night.palette, Night.Display, MapStyle.Night),
        LocalGameIcons provides (catalog?.icons ?: emptyMap()),
    ) {
        Box(Modifier.fillMaxSize().background(Night.Sky)) {
            if (catalog == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Night.Gold)
            } else {
                PhoneContent(catalog, prefs, version, onOpenUrl, update)
            }
        }
    }
}

@Composable
private fun PhoneContent(catalog: Catalog, prefs: TijdlijnPrefs, version: String, onOpenUrl: (String) -> Unit, update: AppUpdate?) {
    val scope = rememberCoroutineScope()
    val world = rememberWorld()
    var filters by remember { mutableStateOf(prefs.filters()) }
    val saved = remember { prefs.view() }
    val state = remember { TimelineState(saved?.center ?: 1490.0, saved?.yearsPerDp ?: 0.14) }
    val shown = remember(catalog, filters) { catalog.events.filtered(filters) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    // The events opened one after another (a connected event from an event); back goes to the one before, where it was.
    val trail = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf<String>() }
    val scrolls = remember { HashMap<Int, ScrollState>() }
    val detailId = trail.lastOrNull()
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var searchFirst by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf<List<Event>?>(null) }
    var discover by remember { mutableStateOf(false) }

    LaunchedEffect(filters) { prefs.saveFilters(filters) }
    LaunchedEffect(state) {
        snapshotFlow { SavedView(state.center, state.yearsPerDp) }.collectLatest {
            delay(1000)
            prefs.saveView(it)
        }
    }

    fun closeDetail() {
        trail.clear()
        scrolls.clear()
    }
    fun back() {
        if (trail.isEmpty()) return
        scrolls.remove(trail.lastIndex)
        trail.removeAt(trail.lastIndex)
        trail.lastOrNull()?.let { selectedId = it }
    }
    fun show(e: Event) {
        selectedId = e.id
        closeDetail()
        scope.launch { state.goTo(e.id, e.start, e.end, maxYearsPerDp = 0.15) }
    }
    /** A new page, from the top. */
    fun open(e: Event) {
        selectedId = e.id
        if (trail.lastOrNull() == e.id) return
        scrolls[trail.size] = ScrollState(0)
        trail.add(e.id)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, bottom = 8.dp)) {
            Header(version, update, filters.off, onOpenUrl, onSearch = { searchFirst = true; filtersOpen = true }, onFilters = { searchFirst = false; filtersOpen = true })
            Spacer(Modifier.height(8.dp))
            Eras(state) { era -> scope.launch { state.animateFit(era.from.toDouble(), era.to.toDouble()) } }
            Spacer(Modifier.height(10.dp))
            Lopend(shown, state, selectedId, Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 16.dp), onOpen = ::open)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                VerticalTimeline(
                    shown, state, filters.colorMode, selectedId,
                    onSelect = { e -> if (selectedId == e.id) open(e) else { selectedId = e.id; open(e) } },
                    modifier = Modifier.fillMaxSize(),
                    onTapEmpty = { selectedId = null },
                )
                if (shown.isEmpty()) {
                    Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        NText("Geen gebeurtenissen met deze filters.", 15f, Night.Sub)
                        NText(
                            "Alles aan", 15f, Night.Gold2,
                            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { filters = filters.cleared() }.padding(10.dp),
                            weight = FontWeight.Medium,
                        )
                    }
                }
            }
            BottomBar(state, catalog.events)
        }

        // Ontdek: a random event, the better known more often.
        Box(
            Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(end = 18.dp, bottom = 88.dp)
                .size(58.dp).shadow(18.dp, CircleShape, ambientColor = Night.Gold, spotColor = Night.Gold)
                .clip(CircleShape).background(Night.Gold).clickable(role = Role.Button, onClickLabel = "Ontdek") { discover = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, "Ontdek een willekeurige gebeurtenis", tint = Night.Sky, modifier = Modifier.size(26.dp))
        }

        AnimatedVisibility(filtersOpen, enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut() + slideOutVertically { it / 3 }) {
            BackHandler { filtersOpen = false }
            val m = catalog.meta
            NightFilters(
                filters, { filters = it }, catalog.events,
                onPick = { e -> filtersOpen = false; show(e); open(e) },
                onClose = { filtersOpen = false },
                focusSearch = searchFirst,
                footnote = "Gegevens uit Geschiedeniskanalen ${m.appVersion} (${m.dataUpdated}) · ${catalog.events.size} gebeurtenissen\nIconen: game-icons.net (CC BY 3.0)",
            )
        }

        val detail = detailId?.let { catalog[it] }
        AnimatedVisibility(detail != null, enter = slideInHorizontally { it / 4 } + fadeIn(), exit = slideOutHorizontally { it / 4 } + fadeOut()) {
            var last by remember { mutableStateOf(detail) }
            var lastScroll by remember { mutableStateOf(ScrollState(0)) }
            if (detail != null) {
                last = detail
                lastScroll = scrolls.getOrPut(trail.lastIndex) { ScrollState(0) }
            }
            val e = last ?: return@AnimatedVisibility
            BackHandler { back() }
            NightDetail(
                e, catalog, world, filters.colorMode, lastScroll,
                onBack = ::back,
                onShow = ::show,
                onOpen = ::open,
                onStory = { story = catalog.storyChain(it.id, among = shown.ifEmpty { catalog.events }) },
                onOpenUrl = onOpenUrl,
            )
        }
    }

    story?.let { chain ->
        Dialog(onDismissRequest = { story = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            StoryView(
                chain, onClose = { story = null },
                onShow = { e -> story = null; show(e) },
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.86f),
                colorMode = filters.colorMode,
            )
        }
    }

    if (discover) {
        Dialog(onDismissRequest = { discover = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            DiscoveryView(
                shown.ifEmpty { catalog.events },
                onShow = { e -> discover = false; show(e); open(e) },
                onClose = { discover = false },
                modifier = Modifier.fillMaxWidth(0.88f),
            )
        }
    }
}

/** "HistoRoads v1.2.0", a new version if there is one, search and filters. */
@Composable
private fun Header(version: String, update: AppUpdate?, count: Int, onOpenUrl: (String) -> Unit, onSearch: () -> Unit, onFilters: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        NText(APP_NAME, 25f, Night.Text, display = true, weight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        NText("v$version", 12f, Night.Dim, Modifier.padding(top = 5.dp), display = true)
        Spacer(Modifier.weight(1f))
        if (update != null) {
            Row(
                Modifier.padding(end = 8.dp).height(36.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Night.Gold, RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button) { onOpenUrl(update.url) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Download, "Nieuwe versie", tint = Night.Gold2, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                NText(update.version, 13f, Night.Gold2, weight = FontWeight.SemiBold)
            }
        }
        NightIcon(Icons.Rounded.Search, "Zoeken", onSearch)
        Spacer(Modifier.width(8.dp))
        Box {
            NightIcon(Icons.Rounded.FilterList, if (count > 0) "Filters, $count uit" else "Filters", onFilters)
            if (count > 0) CountBadge(count, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp))
        }
    }
}

/** The quick jumps: Oudheid … Nu. The era the view is in has a gold line. */
@Composable
private fun Eras(state: TimelineState, onPick: (Era) -> Unit) {
    val current = Era.entries.filter { state.center >= it.from && state.center <= it.to }.minByOrNull { it.to - it.from }
    Box(Modifier.fillMaxWidth().height(36.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Era.entries.forEach { era ->
                val on = era == current
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, if (on) Night.Gold else Night.Line, RoundedCornerShape(18.dp))
                        .semantics { selected = on }
                        .clickable(role = Role.Button) { onPick(era) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { NText(era.label, 14f, if (on) Night.Gold2 else Night.Sub, weight = FontWeight.Medium) }
            }
            Spacer(Modifier.width(28.dp))
        }
        Box(
            Modifier.align(Alignment.CenterEnd).width(44.dp).fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Night.Sky.copy(alpha = 0f), Night.Sky))),
        )
    }
}

/** "LOPEND  Ming-dynastie +3": what runs through all of the view. A tap opens the first. */
@Composable
private fun Lopend(events: List<Event>, state: TimelineState, selectedId: String?, modifier: Modifier, onOpen: (Event) -> Unit) {
    val all = events.ongoing(state.fromYear, state.toYear).filter { it.id != selectedId }
    if (all.isEmpty()) {
        Spacer(modifier)
        return
    }
    Row(modifier.clickable(role = Role.Button, onClickLabel = "Open ${all.first().name}") { onOpen(all.first()) }, verticalAlignment = Alignment.CenterVertically) {
        NText("Lopend", 11f, Night.Gold, Modifier.padding(end = 10.dp), display = true, caps = true)
        NText(all.first().name, 12f, Night.Dim, Modifier.weight(1f, fill = false), maxLines = 1)
        if (all.size > 1) NText(" +${all.size - 1}", 12f, Color(0xFF6E6B85), maxLines = 1)
    }
}

/** Zoom out, the year in the middle with the zoom and all of history as dots, zoom in. */
@Composable
private fun BottomBar(state: TimelineState, events: List<Event>) {
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().height(64.dp).drawBehind { drawLine(Night.Line, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), density) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NightIcon(Icons.Rounded.ZoomOut, "Uitzoomen", { scope.launch { state.zoomStep(0.5) } }, size = 48, enabled = state.yearsPerDp < Zoom.MAX)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                NText(formatYear(state.center.roundToInt()), 19f, Night.Text, display = true, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                NText(Zoom.label(state.yearsPerDp), 10f, Night.Dim, Modifier.padding(bottom = 3.dp), caps = true, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            DotScrubber(state, events, Modifier.fillMaxWidth().height(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        NightIcon(Icons.Rounded.ZoomIn, "Inzoomen", { scope.launch { state.zoomStep(2.0) } }, size = 48, enabled = state.yearsPerDp > Zoom.MIN)
    }
}
