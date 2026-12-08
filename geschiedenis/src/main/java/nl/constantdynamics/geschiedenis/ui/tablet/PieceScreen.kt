package nl.constantdynamics.geschiedenis.ui.tablet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.logic.Filters
import nl.constantdynamics.geschiedenis.logic.Piece
import nl.constantdynamics.geschiedenis.logic.Pieces
import nl.constantdynamics.geschiedenis.logic.Zoom
import nl.constantdynamics.geschiedenis.logic.filtered
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.formatYear
import nl.constantdynamics.geschiedenis.ui.Badge
import nl.constantdynamics.geschiedenis.ui.EventDetail
import nl.constantdynamics.geschiedenis.ui.FilterPanel
import nl.constantdynamics.geschiedenis.ui.LocalLook
import nl.constantdynamics.geschiedenis.ui.Look
import nl.constantdynamics.geschiedenis.ui.RoundIcon
import nl.constantdynamics.geschiedenis.ui.Slate
import nl.constantdynamics.geschiedenis.ui.T
import nl.constantdynamics.geschiedenis.ui.Timeline
import nl.constantdynamics.geschiedenis.ui.TimelineDims
import nl.constantdynamics.geschiedenis.ui.TimelineState
import nl.constantdynamics.geschiedenis.ui.WorldMap
import nl.constantdynamics.geschiedenis.ui.YearScrubber
import nl.constantdynamics.geschiedenis.ui.ld
import nl.constantdynamics.geschiedenis.ui.lsp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
 * Tep's Tijdlijn screen: each time a small piece of history. On top the event the piece is about (or the theme
 * and period), large; below it the timeline around it. Touch it and Tep waits: drag or pinch through time, use the
 * arrows, the + and − or the slider, tap an event for its details and fun facts, or switch themes and regions on and
 * off with the filter button. After [IDLE_MS] without a touch Tep goes on ([onDone]).
 */
@Composable
fun TijdlijnPiece(
    catalog: Catalog?,
    turn: Int,
    prefs: TijdlijnPrefs,
    onBusy: (Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    font: FontFamily = FontFamily.Default,
    scale: Float = 1.3f,
    random: Random = Random.Default,
) {
    CompositionLocalProvider(LocalLook provides Look(scale, font)) {
        Box(modifier.fillMaxSize().background(Slate.Bg)) {
            if (catalog != null) PieceContent(catalog, turn, prefs, onBusy, onDone, random)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PieceContent(catalog: Catalog, turn: Int, prefs: TijdlijnPrefs, onBusy: (Boolean) -> Unit, onDone: () -> Unit, random: Random) {
    val scope = rememberCoroutineScope()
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
    var selectedId by remember(piece) { mutableStateOf<String?>(piece.focus.id) }
    var detailId by remember(piece) { mutableStateOf<String?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var factsShown by remember(piece) { mutableIntStateOf(0) }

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

    fun open(e: Event) {
        selectedId = e.id
        detailId = e.id
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Every touch counts, also on buttons; nothing is consumed here.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touched()
            }
        },
    ) {
        val pad = 40.ld
        val maxH = maxHeight
        val timelineWidthDp = maxWidth.value - pad.value * 2
        val state = remember(piece) {
            TimelineState((piece.from + piece.to) / 2, Zoom.fit(piece.from, piece.to, timelineWidthDp.toDouble(), air = 0.02))
        }
        fun backToPiece() {
            themeOnly = piece.theme != null
            selectedId = piece.focus.id
            detailId = null
            scope.launch { state.animateFit(piece.from, piece.to) }
        }

        // At the bottom room for Tep's dots.
        Column(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 22.ld, bottom = 40.dp)) {
            // The piece: what it is about.
            Row(Modifier.fillMaxWidth().height(210.ld)) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(end = 28.ld)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(if (piece.kind == Piece.Kind.AROUND) "🕰️" else piece.theme?.icon ?: "", 15)
                        Spacer(Modifier.width(8.ld))
                        T(piece.title.uppercase(), 14, Slate.Blue, FontWeight.SemiBold, letterSpacing = 0.1.em)
                        Spacer(Modifier.width(10.ld))
                        T(piece.subtitle, 14, Slate.Dim)
                    }
                    Spacer(Modifier.height(10.ld))
                    FocusCard(piece.focus, Modifier.weight(1f)) { open(piece.focus) }
                }
                Column(Modifier.width(310.ld).fillMaxHeight()) {
                    WorldMap(piece.focus.region, Modifier.fillMaxWidth().height(84.ld))
                    Spacer(Modifier.height(8.ld))
                    FactCard(piece.focus, factsShown, Modifier.weight(1f).fillMaxWidth()) {
                        if (factsShown < piece.focus.funFacts.size) factsShown++ else factsShown = 1
                    }
                }
            }
            Spacer(Modifier.height(12.ld))

            // Controls: filters, theme, time and zoom.
            Row(Modifier.fillMaxWidth().padding(bottom = 8.ld), verticalAlignment = Alignment.CenterVertically) {
                Pill(Icons.Rounded.FilterList, if (filters.count > 0) "Filters · ${filters.count}" else "Filters", filters.count > 0) { showFilters = true }
                val theme = piece.theme
                if (theme != null) {
                    Spacer(Modifier.width(10.ld))
                    Pill(if (themeOnly) Icons.Rounded.Close else null, if (themeOnly) "Alleen ${theme.short}" else "Alleen ${theme.short}?", themeOnly, Color(theme.argb)) {
                        themeOnly = !themeOnly
                    }
                }
                Spacer(Modifier.weight(1f))
                val span = state.toYear - state.fromYear
                val step = niceStep(span / 4)
                RoundIcon(Icons.Rounded.ZoomOut, "Uitzoomen", { scope.launch { state.zoomStep(0.5) } }, size = 46, enabled = state.yearsPerDp < Zoom.MAX)
                Spacer(Modifier.width(8.ld))
                Pill(Icons.AutoMirrored.Rounded.ArrowBack, "$step jaar", false) { scope.launch { state.animateTo(state.center - step, durationMs = 450) } }
                Column(Modifier.widthIn(min = 150.ld).padding(horizontal = 12.ld), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(formatYear(state.center.roundToInt()), 17, Slate.Text, FontWeight.SemiBold)
                    T(Zoom.label(state.yearsPerDp), 12, Slate.Dim)
                }
                Pill(Icons.AutoMirrored.Rounded.ArrowForward, "$step jaar", false, iconAfter = true) { scope.launch { state.animateTo(state.center + step, durationMs = 450) } }
                Spacer(Modifier.width(8.ld))
                RoundIcon(Icons.Rounded.ZoomIn, "Inzoomen", { scope.launch { state.zoomStep(2.0) } }, size = 46, enabled = state.yearsPerDp > Zoom.MIN)
                Spacer(Modifier.width(14.ld))
                RoundIcon(Icons.Rounded.Replay, "Terug naar het begin", { backToPiece() }, size = 46)
            }

            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.ld)).border(1.ld, Slate.Surface, RoundedCornerShape(14.ld))) {
                Timeline(
                    events = onTimeline, state = state, colorMode = filters.colorMode, selectedId = selectedId,
                    onSelect = { open(it) },
                    onTapEmpty = { detailId = null },
                    onTouch = { touched() },
                    modifier = Modifier.fillMaxSize(),
                    // A little smaller than the text above, so more lanes fit.
                    dims = TimelineDims().scaled(LocalLook.current.scale * 0.92f),
                    showZoomLabel = false,
                )
            }
            Spacer(Modifier.height(8.ld))
            YearScrubber(state, onTimeline, Modifier.fillMaxWidth().height(40.ld), onTouch = { touched() })
        }

        // Details slide in from the right.
        val detail = detailId?.let { catalog[it] }
        AnimatedVisibility(
            detail != null,
            Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            var last by remember { mutableStateOf(detail) }
            if (detail != null) last = detail
            val e = last ?: return@AnimatedVisibility
            Box(
                Modifier.padding(top = 18.ld, bottom = 40.ld, end = 18.ld).width(400.ld).fillMaxHeight()
                    .clip(RoundedCornerShape(18.ld)).background(Slate.Surface).border(1.ld, Slate.Lighter, RoundedCornerShape(18.ld)),
            ) {
                AnimatedContent(e, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "detail") { ev ->
                    EventDetail(
                        ev, catalog,
                        onNavigate = { n ->
                            open(n)
                            scope.launch { state.goTo(n.id, n.start, n.end, maxYearsPerDp = 0.4) }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onClose = { detailId = null },
                        showMap = false,
                    )
                }
            }
        }

        // Filters in the middle, large.
        if (showFilters) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        showFilters = false
                        repick++
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 640.ld).fillMaxWidth(0.82f).heightIn(max = maxH * 0.9f).clip(RoundedCornerShape(20.ld))
                        .background(Slate.Surface).border(1.ld, Slate.Lighter, RoundedCornerShape(20.ld))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .padding(22.ld),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("Filters", 20, Slate.Text, FontWeight.Bold, Modifier.weight(1f))
                        T(
                            "Klaar", 16, Slate.Text, FontWeight.SemiBold,
                            Modifier.clip(RoundedCornerShape(10.ld)).background(Slate.Blue600)
                                .clickable { showFilters = false; repick++ }.padding(horizontal = 18.ld, vertical = 8.ld),
                        )
                    }
                    Spacer(Modifier.height(14.ld))
                    FilterPanel(
                        filters, { f -> filters = f; prefs.saveFilters(f) }, catalog.events, catalog.events.filtered(filters).size,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        showSearch = false,
                    )
                }
            }
        }
    }
}

/** The event of the piece, large: emoji, name, years, theme and region, the description. A tap opens it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusCard(e: Event, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.ld)).clickable(onClick = onClick).padding(vertical = 4.ld),
        verticalAlignment = Alignment.Top,
    ) {
        T(e.emoji, 44, modifier = Modifier.padding(end = 18.ld, top = 2.ld))
        Column(Modifier.weight(1f)) {
            T(e.name, 27, Slate.Text, FontWeight.Bold, maxLines = 2, lineHeight = 32.lsp)
            Spacer(Modifier.height(6.ld))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.ld), verticalArrangement = Arrangement.spacedBy(6.ld)) {
                T(e.span, 15, Slate.Text, FontWeight.Medium, Modifier.padding(top = 3.ld, end = 4.ld))
                Badge("${e.category.icon} ${e.category.label}", Color(e.category.argb))
                Badge(e.region.label, Color(e.region.argb))
            }
            Spacer(Modifier.height(10.ld))
            T(e.description, 15, Slate.Dim, maxLines = 3, lineHeight = 22.lsp)
        }
    }
}

/** "Wist je dat…": tap for a fun fact, and again for the next. */
@Composable
private fun FactCard(e: Event, shown: Int, modifier: Modifier, onTap: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(14.ld))
            .background(Brush.verticalGradient(listOf(Slate.Yellow.copy(alpha = 0.1f), Slate.Yellow.copy(alpha = 0.04f))))
            .border(1.ld, Slate.Yellow.copy(alpha = 0.3f), RoundedCornerShape(14.ld))
            .clickable(enabled = e.funFacts.isNotEmpty(), onClick = onTap).padding(horizontal = 14.ld, vertical = 11.ld),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("💡 WIST JE DAT…", 12, Slate.Yellow, FontWeight.SemiBold, Modifier.weight(1f))
            if (shown > 0) T("$shown / ${e.funFacts.size}", 11, Slate.Yellow.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(5.ld))
        when {
            e.funFacts.isEmpty() -> T(e.teaser ?: "Tik op een gebeurtenis voor meer.", 13, Slate.Dim, maxLines = 4, lineHeight = 17.lsp)
            shown == 0 -> T(e.teaser?.let { "$it\nTik voor een weetje." } ?: "Tik voor een weetje.", 13, Slate.Dim, maxLines = 5, lineHeight = 17.lsp)
            else -> T(e.funFacts[shown - 1], 13, Slate.Text, maxLines = 6, lineHeight = 17.lsp)
        }
    }
}

@Composable
private fun Pill(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    text: String,
    on: Boolean,
    color: Color = Slate.Blue,
    iconAfter: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(if (on) color.copy(alpha = 0.18f) else Slate.Surface)
            .border(1.ld, if (on) color.copy(alpha = 0.7f) else Slate.Lighter, shape)
            .clickable(onClick = onClick).heightIn(min = 46.ld).padding(horizontal = 16.ld, vertical = 8.ld),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && !iconAfter) {
            Icon(icon, null, tint = if (on) color else Slate.Dim, modifier = Modifier.size(18.ld))
            Spacer(Modifier.width(8.ld))
        }
        T(text, 14, if (on) Slate.Text else Slate.Dim, FontWeight.Medium, maxLines = 1)
        if (icon != null && iconAfter) {
            Spacer(Modifier.width(8.ld))
            Icon(icon, null, tint = Slate.Dim, modifier = Modifier.size(18.ld))
        }
    }
}

/** A round number of years for the arrow buttons: about a quarter of what is in view. */
internal fun niceStep(raw: Double): Int =
    intArrayOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000).lastOrNull { it <= raw } ?: 1
