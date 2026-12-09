package nl.constantdynamics.geschiedenis.ui.tablet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Piece
import nl.constantdynamics.geschiedenis.logic.Pieces
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.logic.ongoing
import nl.constantdynamics.geschiedenis.logic.storyChain
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.Atlas
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.MapStyle
import nl.constantdynamics.geschiedenis.ui.Look
import nl.constantdynamics.geschiedenis.ui.StoryView
import nl.constantdynamics.geschiedenis.ui.phone.APP_NAME
import nl.constantdynamics.geschiedenis.ui.GameIcon
import nl.constantdynamics.geschiedenis.ui.LocalGameIcons
import nl.constantdynamics.geschiedenis.ui.TimelineState
import nl.constantdynamics.geschiedenis.ui.rememberWorld
import kotlin.math.roundToInt
import kotlin.random.Random

/** Focus events shown lately on the tablet, so the next pieces pick others first. */
internal object Recent {
    val ids = ArrayDeque<String>()
    fun add(id: String) {
        ids.remove(id)
        ids.addLast(id)
        while (ids.size > 40) ids.removeFirst()
    }
}

/** How long the screen stays after the last touch before Tep goes on with its rotation. */
const val IDLE_MS = 90_000L

/**
 * Tep's Tijdlijn screen, as a page of an old atlas: each time a small piece of history. On top the event the piece
 * is about, large, with a map of where it happened; below it a ruler of what else happened around then, what was
 * going on all the while ("Lopend"), and all of history on one line. Touch it and Tep waits: drag or pinch through
 * time, use the arrows, the + and − or the line, tap a name for its plate with fun facts and a map, or switch themes
 * and regions on and off. After [IDLE_MS] without a touch Tep goes on ([onDone]).
 */
@Composable
fun TijdlijnPiece(
    catalog: Catalog?,
    turn: Int,
    prefs: TijdlijnPrefs,
    onBusy: (Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    random: Random = Random.Default,
) {
    CompositionLocalProvider(
        LocalLook provides Look(1f, Atlas.Body, Atlas.palette, Atlas.Display, MapStyle.Atlas),
        LocalGameIcons provides (catalog?.icons ?: emptyMap()),
    ) {
        Box(modifier.fillMaxSize().background(Atlas.Ground)) {
            if (catalog != null) PieceContent(catalog, turn, prefs, onBusy, onDone, random)
        }
    }
}

@Composable
private fun PieceContent(catalog: Catalog, turn: Int, prefs: TijdlijnPrefs, onBusy: (Boolean) -> Unit, onDone: () -> Unit, random: Random) {
    val scope = rememberCoroutineScope()
    val world = rememberWorld()
    var filters by remember { mutableStateOf(prefs.filters()) }
    var repick by remember { mutableIntStateOf(0) }
    val shown = remember(catalog, filters) { catalog.events.filtered(filters).ifEmpty { catalog.events } }
    val piece = remember(catalog, turn, repick) {
        Pieces.pick(shown, turn, random, Recent.ids)?.also { Recent.add(it.focus.id) }
    } ?: return
    var themeOnly by remember(piece) { mutableStateOf(piece.theme != null) }
    val onTimeline = remember(shown, piece, themeOnly) {
        val t = piece.theme
        if (themeOnly && t != null) shown.filter { t in it.categories } else shown
    }
    var selectedId by remember(piece) { mutableStateOf(piece.focus.id) }
    var plateId by remember(piece) { mutableStateOf<String?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf<List<Event>?>(null) }
    var fact by remember(piece) { mutableIntStateOf(0) }

    // Busy while touched; after a quiet while, Tep goes on.
    val latestBusy by rememberUpdatedState(onBusy)
    val latestDone by rememberUpdatedState(onDone)
    var lastTouch by remember { mutableLongStateOf(0L) }
    fun touched() {
        if (lastTouch == 0L) latestBusy(true)
        lastTouch = System.currentTimeMillis()
    }
    LaunchedEffect(lastTouch) {
        if (lastTouch == 0L) return@LaunchedEffect
        delay(IDLE_MS)
        latestBusy(false)
        latestDone()
    }
    DisposableEffect(Unit) { onDispose { latestBusy(false) } }

    val pad = 40f
    val state = remember(piece) {
        TimelineState((piece.from + piece.to) / 2, Zoom.fit(piece.from, piece.to, 1333.0 - pad * 2, air = 0.02))
    }
    fun backToPiece() {
        themeOnly = piece.theme != null
        selectedId = piece.focus.id
        plateId = null
        scope.launch { state.animateFit(piece.from, piece.to) }
    }
    fun open(e: Event) {
        selectedId = e.id
        plateId = e.id
    }

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Every touch counts, also on buttons; nothing is consumed here.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touched()
            }
        },
    ) {
        // At the bottom room for Tep's dots.
        Column(Modifier.fillMaxSize().padding(start = pad.dp, end = pad.dp, top = 28.dp, bottom = 40.dp)) {
            Masthead(piece)
            Spacer(Modifier.height(10.dp))
            DoubleRule()
            Spacer(Modifier.height(22.dp))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                FocusColumn(piece.focus, fact, Modifier.weight(1f).fillMaxHeight(), onOpen = { open(piece.focus) }) {
                    fact = (fact + 1) % piece.focus.funFacts.size.coerceAtLeast(1)
                }
                Spacer(Modifier.width(40.dp))
                FramedMap(piece.focus, world, "Kaart I", 452f, Modifier.width(470.dp))
            }
            Spacer(Modifier.height(16.dp))
            Controls(filters, piece, themeOnly, state, onFilters = { showFilters = true }, onThemeOnly = { themeOnly = !themeOnly }, onReset = ::backToPiece)
            Spacer(Modifier.height(14.dp))
            RulerTimeline(
                onTimeline, state, selectedId, onSelect = { open(it) },
                modifier = Modifier.fillMaxWidth().height(150.dp),
                onTapEmpty = { plateId = null },
                onTouch = { touched() },
            )
            LopendLine(onTimeline, state, selectedId, Modifier.fillMaxWidth().height(24.dp))
            Spacer(Modifier.height(12.dp))
            AtlasScrubber(state, onTimeline, Modifier.fillMaxWidth().height(40.dp), onTouch = { touched() })
        }

        // The plate of an event, over the page.
        val plate = plateId?.let { catalog[it] }
        AnimatedVisibility(plate != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0xB80C0904)).clickable(remember { MutableInteractionSource() }, null) { plateId = null })
        }
        AnimatedVisibility(plate != null, enter = fadeIn() + scaleIn(initialScale = 0.97f), exit = fadeOut() + scaleOut(targetScale = 0.97f)) {
            var last by remember { mutableStateOf(plate) }
            if (plate != null) last = plate
            val e = last ?: return@AnimatedVisibility
            Plate(
                e, catalog, world,
                onClose = { plateId = null },
                onNavigate = { n ->
                    open(n)
                    scope.launch { state.goTo(n.id, n.start, n.end, maxYearsPerDp = 0.4) }
                },
                onStory = { story = catalog.storyChain(it.id, among = onTimeline) },
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 40.dp),
            )
        }

        if (showFilters) {
            AtlasFilters(
                filters, { f -> filters = f; prefs.saveFilters(f) }, catalog.events,
                onClose = { showFilters = false; repick++ },
            )
        }

        story?.let { chain ->
            Box(
                Modifier.fillMaxSize().background(Color(0xB80C0904)).clickable(remember { MutableInteractionSource() }, null) { story = null },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalLook provides LocalLook.current.copy(scale = 1.25f)) {
                StoryView(
                    chain, onClose = { story = null }, colorMode = filters.colorMode,
                    onShow = { e ->
                        story = null
                        open(e)
                        scope.launch { state.goTo(e.id, e.start, e.end, maxYearsPerDp = 0.4) }
                    },
                    modifier = Modifier.width(860.dp).fillMaxHeight(0.86f).clickable(remember { MutableInteractionSource() }, null) {},
                )
                }
            }
        }
    }
}

/** "Anno 1492 · Wat gebeurde er nog meer in de wereld?", or the theme and its period. */
@Composable
private fun Masthead(piece: Piece) {
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = if (piece.kind == Piece.Kind.AROUND) "Anno ${formatYear(piece.focus.start)}" else piece.title
        AText(title, 22f, Atlas.Gold, display = true, weight = FontWeight.SemiBold, caps = true, maxLines = 1)
        Spacer(Modifier.width(18.dp))
        val sub = if (piece.kind == Piece.Kind.AROUND) "Wat gebeurde er nog meer in de wereld?" else piece.subtitle.replaceFirstChar { it.uppercase() }
        AText(sub, 18f, Atlas.Sub, Modifier.weight(1f), italic = true, maxLines = 1)
        AText(APP_NAME, 15f, Atlas.Dim, caps = true)
    }
}

/** The event of the piece: its years, theme and region, its name, large, what it was, and a fun fact. */
@Composable
private fun FocusColumn(e: Event, fact: Int, modifier: Modifier, onOpen: () -> Unit, onNextFact: () -> Unit) {
    Column(modifier) {
        Column(Modifier.weight(1f, fill = false).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onOpen)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameIcon(e.icon, Atlas.Text, Modifier.size(40.dp))
                Spacer(Modifier.width(14.dp))
                Kicker(e, 26f, 17f)
            }
            Spacer(Modifier.height(10.dp))
            val long = e.name.length > 30
            AText(e.name, if (long) 50f else 62f, display = true, weight = FontWeight.SemiBold, lineHeight = if (long) 56f else 66f, maxLines = 2)
            Spacer(Modifier.height(18.dp))
            AText(e.description, 22f, Atlas.Sub, Modifier.weight(1f, fill = false), lineHeight = 33f)
        }
        if (e.funFacts.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Column(
                Modifier.fillMaxWidth()
                    .drawBehind { drawLine(Atlas.Rule, Offset.Zero, Offset(size.width, 0f), density) }
                    .clickable(role = Role.Button, onClickLabel = "Volgende weetje", onClick = onNextFact)
                    .padding(top = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, null, tint = Atlas.Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    AText("Wist je dat", 16f, Atlas.Gold, caps = true)
                    Spacer(Modifier.width(10.dp))
                    AText("${fact + 1} van ${e.funFacts.size} · tik voor het volgende", 15f, Atlas.Dim, italic = true, maxLines = 1)
                }
                Spacer(Modifier.height(6.dp))
                AText(e.funFacts[fact.coerceIn(0, e.funFacts.lastIndex)], 21f, Atlas.Text, italic = true, lineHeight = 30f, maxLines = 2)
            }
        }
    }
}

/** "1452 – 1519  KUNST & CULTUUR · EUROPA". */
@Composable
internal fun Kicker(e: Event, yearSize: Float, capsSize: Float, showYears: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showYears) {
            AText(e.span, yearSize, Atlas.Gold, display = true, italic = true, maxLines = 1)
            Spacer(Modifier.width(14.dp))
        }
        AText(e.category.label, capsSize, Atlas.ink(e.category), caps = true, maxLines = 1)
        AText("  ·  ", capsSize, Atlas.Dim)
        AText(e.region.label, capsSize, Atlas.Sub, caps = true, maxLines = 1)
    }
}

/** Filters, the theme of the piece, and the way through time: zoom, back and on, the year in view. */
@Composable
private fun Controls(
    filters: Filters,
    piece: Piece,
    themeOnly: Boolean,
    state: TimelineState,
    onFilters: () -> Unit,
    onThemeOnly: () -> Unit,
    onReset: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AtlasButton("Filters", Icons.Rounded.FilterList, onFilters, on = filters.count > 0)
        AText(filterSummary(filters), 16f, Atlas.Dim, Modifier.padding(start = 6.dp), italic = true, maxLines = 1)
        val theme = piece.theme
        if (theme != null) AtlasButton("Alleen ${theme.short}", if (themeOnly) Icons.Rounded.Close else null, onThemeOnly, on = themeOnly, iconAfter = true)
        Spacer(Modifier.weight(1f))
        val step = niceStep((state.toYear - state.fromYear) / 6)
        AtlasButton(null, Icons.Rounded.ZoomOut, { scope.launch { state.zoomStep(0.5) } }, description = "Uitzoomen", enabled = state.yearsPerDp < Zoom.MAX)
        AtlasButton("$step jaar", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, { scope.launch { state.animateTo(state.center - step, durationMs = 450) } }, description = "$step jaar terug")
        Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AText(formatYear(state.center.roundToInt()), 24f, display = true, weight = FontWeight.SemiBold, lineHeight = 26f, maxLines = 1)
            AText(Zoom.label(state.yearsPerDp), 13f, Atlas.Dim, caps = true, maxLines = 1)
        }
        AtlasButton("$step jaar", Icons.AutoMirrored.Rounded.KeyboardArrowRight, { scope.launch { state.animateTo(state.center + step, durationMs = 450) } }, description = "$step jaar verder", iconAfter = true)
        AtlasButton(null, Icons.Rounded.ZoomIn, { scope.launch { state.zoomStep(2.0) } }, description = "Inzoomen", enabled = state.yearsPerDp > Zoom.MIN)
        AtlasButton(null, Icons.Rounded.Replay, onReset, description = "Terug naar het begin")
    }
}

/** "alle thema's, alle regio's", "Kunst, Europa", "3 thema's, alle regio's". */
internal fun filterSummary(f: Filters): String {
    val themes = when (f.categories.size) {
        0 -> "alle thema's"
        1 -> f.categories.first().short
        else -> "${f.categories.size} thema's"
    }
    val regions = when (f.regions.size) {
        0 -> "alle regio's"
        1 -> f.regions.first().label
        else -> "${f.regions.size} regio's"
    }
    return "$themes, $regions"
}

/** "LOPEND  Ming-dynastie · Renaissance · … en 3 meer": what runs through all of the view. Follows the timeline. */
@Composable
private fun LopendLine(events: List<Event>, state: TimelineState, selectedId: String?, modifier: Modifier) {
    val all = events.ongoing(state.fromYear, state.toYear).filter { it.id != selectedId }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (all.isEmpty()) return@Row
        AText("Lopend", 17f, Atlas.Gold, Modifier.padding(end = 10.dp), caps = true)
        val n = 4
        val more = all.size - n
        AText(
            all.take(n).joinToString(" · ") { it.name } + if (more > 0) "  … en $more meer" else "",
            17f, Atlas.Sub, Modifier.weight(1f), italic = true, maxLines = 1,
        )
    }
}

/** A round number of years for the arrow buttons. */
internal fun niceStep(raw: Double): Int =
    intArrayOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000).lastOrNull { it <= raw } ?: 1
