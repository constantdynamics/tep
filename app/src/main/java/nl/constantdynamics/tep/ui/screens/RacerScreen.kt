package nl.constantdynamics.tep.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import nl.constantdynamics.tep.ui.TepFonts
import nl.constantdynamics.tep.R
import nl.constantdynamics.tep.racer.CircuitCar
import nl.constantdynamics.tep.racer.CircuitDayView
import nl.constantdynamics.tep.racer.CircuitPalette
import nl.constantdynamics.tep.racer.CircuitRelation
import nl.constantdynamics.tep.racer.CircuitRenderer
import nl.constantdynamics.tep.racer.CircuitStyle
import nl.constantdynamics.tep.racer.CircuitTexts
import nl.constantdynamics.tep.racer.CircuitTypefaces
import nl.constantdynamics.tep.racer.CircuitView
import nl.constantdynamics.tep.racer.CircuitWeekView
import nl.constantdynamics.tep.racer.Fmt
import nl.constantdynamics.tep.racer.GrandPrix
import nl.constantdynamics.tep.racer.NudgeStage
import nl.constantdynamics.tep.racer.PlaceColors
import nl.constantdynamics.tep.racer.RacerChains
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.racer.RacerStopwatch
import nl.constantdynamics.tep.racer.StreakChain
import nl.constantdynamics.tep.racer.StreakUnit
import nl.constantdynamics.tep.racer.ground
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.px
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** HabitRacer 2.5's Grand Prix type: Bebas Neue for display text and numbers, Barlow Condensed for the rest. */
private val Bebas = TepFonts.Bebas
private val Barlow = TepFonts.Barlow
private val NL = Locale.forLanguageTag("nl-NL")

/**
 * HabitRacer 2.5, its Circuit tab laid out for the tablet: the circuit large on the left, your position and the
 * standings ("Klassement") on the right, in the Grand Prix look (racing green, cream cards, gold, no glow).
 * Turns alternate between the day lap ("Vandaag") and the week of seven laps ("Week"); with [day] it shows the day
 * lap whatever the turn (the jump for an overtake, HabitRacer 2.8).
 *
 * Since HabitRacer 2.8 the whole screen stands on the colour of your place in the view shown ([PlaceColors]: P1
 * purple to the last place red; racing green when there is nothing to rank), with its texts in cream, which reads on
 * every place colour. Under the circuit stand the chains of the habits with a live streak, most at risk first
 * ([RacerChains], at most [RacerChains.MAX_SHOWN]).
 */
@Composable
fun RacerScreen(docs: SourceDocs, now: LocalDateTime, turn: Int, day: Boolean = false) {
    val week = !day && Math.floorMod(turn, 2) == 1
    val view: CircuitView = remember(docs, now, week) {
        val dayView = RacerCircuit.day(docs, now)
        if (week || dayView.isEmpty) RacerCircuit.week(docs, now) else dayView
    }
    val chains = remember(docs, now) { RacerChains.of(docs, now).take(RacerChains.MAX_SHOWN) }
    val place = remember(view) { PlaceColors.of(view) }
    // On a place colour gold and sage would not read on all five (the ochre, the orange); cream does.
    val accent = if (place == null) GrandPrix.Gold else GrandPrix.Cream
    val muted = if (place == null) GrandPrix.Sage else GrandPrix.Cream
    BoxWithConstraints(Modifier.fillMaxSize().background(place?.ground() ?: GrandPrix.RacingGreen)) {
        // The app's phone sizes, scaled up for a tablet at arm's length.
        val s = min(maxWidth.value / 900f, maxHeight.value / 540f)
        CompositionLocalProvider(LocalCss provides s) {
            Row(
                Modifier.fillMaxSize().padding(start = 40.px, end = 40.px, top = 30.px, bottom = 40.px),
                horizontalArrangement = Arrangement.spacedBy(36.px),
            ) {
                Column(Modifier.weight(1.25f).fillMaxHeight()) {
                    val date = now.toLocalDate()
                    val overline = "${date.dayOfWeek.getDisplayName(DateStyle.FULL, NL)} ${date.dayOfMonth} ${date.month.getDisplayName(DateStyle.FULL, NL)}"
                    P(overline.uppercase(NL), 14, accent, Barlow, FontWeight.SemiBold, ls = 0.1f)
                    P(CircuitTexts.TITLE.uppercase(NL), 60, GrandPrix.Cream, Bebas, lh = 0.9f, ls = 0.02f)
                    Spacer(Modifier.height(8.px))
                    Circuit(view, Modifier.fillMaxWidth().weight(1f))
                    if (chains.isNotEmpty()) {
                        Spacer(Modifier.height(10.px))
                        Chains(chains, muted)
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Header(view, accent, muted)
                    Spacer(Modifier.height(22.px))
                    SectionHeader("Klassement")
                    Spacer(Modifier.height(12.px))
                    Standings(view)
                }
            }
        }
    }
}

@Composable
private fun P(
    text: String,
    size: Number,
    color: Color,
    family: FontFamily,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    lh: Float = 1.15f,
    ls: Float = 0f,
    align: TextAlign = TextAlign.Unspecified,
) = Text(
    text, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        color = color, fontFamily = family, fontWeight = weight, fontSize = size.fs, lineHeight = (size.toFloat() * lh).fs,
        letterSpacing = ls.em, textAlign = align,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    ),
)

/** The circuit picture, drawn by HabitRacer's own renderer on the ground of the screen (as the app on its place colour). */
@Composable
private fun Circuit(view: CircuitView, modifier: Modifier) {
    val context = LocalContext.current
    val palette = remember(context) { CircuitPalette.dark(CircuitTypefaces.load(context), background = 0) }
    val scale = LocalCss.current
    Box(
        modifier.drawWithCache {
            // The renderer sizes track, cars and labels in dp; a larger density draws them larger for the desk.
            val d = density * scale
            val frame = CircuitRenderer.frame(
                view = view, width = size.width, height = size.height, density = d, palette = palette,
                style = CircuitStyle.forSize(size.width / d, size.height / d),
            )
            onDrawBehind { drawIntoCanvas { CircuitRenderer.draw(it.nativeCanvas, frame, palette) } }
        },
    )
}

/** "P3 / 5" in big poster figures; beside it "3 VAN 6" with "gedaan", or "RONDE 4 VAN 7" with the laps driven. */
@Composable
private fun Header(view: CircuitView, accent: Color, muted: Color) {
    val rest = view is CircuitDayView && view.isEmpty
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        P(if (rest) CircuitTexts.REST_DAY.uppercase(NL) else CircuitTexts.position(view), 80, GrandPrix.Cream, Bebas, lh = 0.9f, modifier = Modifier.weight(1f))
        if (!rest) {
            Column(horizontalAlignment = Alignment.End) {
                val progress = when (view) {
                    is CircuitDayView -> CircuitTexts.done(view)
                    is CircuitWeekView -> CircuitTexts.lap(view)
                }
                val note = when (view) {
                    is CircuitDayView -> "gedaan"
                    is CircuitWeekView -> "${CircuitTexts.laps(view.you.progress)} gereden"
                }
                P(progress.uppercase(NL), 36, accent, Bebas, ls = 0.03f)
                P(note, 16, muted, Barlow, FontWeight.Medium)
            }
        }
    }
}

/** A section header next to the gold double stripe: "KLASSEMENT ═══". */
@Composable
private fun SectionHeader(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
        P(title.uppercase(NL), 24, GrandPrix.Cream, Bebas, ls = 0.04f)
        Canvas(Modifier.weight(1f).height(8.px)) {
            val u = size.height / 8f
            drawRect(GrandPrix.Gold, size = Size(size.width, 4f * u))
            drawRect(GrandPrix.Cream, topLeft = Offset(0f, 6f * u), size = Size(size.width, 2f * u))
        }
    }
}

/** The standings on a cream card with the hard green shadow: roundel, race-colour marker, label, progress, gap. */
@Composable
private fun Standings(view: CircuitView) {
    val shape = RoundedCornerShape(8.px)
    val shadow = GrandPrix.DeepGreen
    val radius = 8.px
    val drop = 3.px
    Column(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawRoundRect(shadow, topLeft = Offset(0f, drop.toPx()), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()))
            }
            .background(GrandPrix.Cream, shape)
            .padding(horizontal = 10.px, vertical = 8.px),
    ) {
        val cars = view.cars
        cars.forEachIndexed { i, car ->
            StandingRow(car, view)
            val next = cars.getOrNull(i + 1)
            if (next != null && !car.isYou && !next.isYou) {
                Box(Modifier.padding(horizontal = 6.px).fillMaxWidth().height(1.px).background(GrandPrix.TrackLine))
            }
        }
    }
}

@Composable
private fun StandingRow(car: CircuitCar, view: CircuitView) {
    val you = car.isYou
    val shape = RoundedCornerShape(5.px)
    val text = GrandPrix.Ink
    val muted = if (you) GrandPrix.Ink else GrandPrix.MutedInk
    Row(
        Modifier.fillMaxWidth()
            .then(if (you) Modifier.background(GrandPrix.Gold, shape).border(1.px, GrandPrix.Ink, shape) else Modifier)
            .heightIn(min = 54.px)
            .padding(horizontal = 8.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.px).background(if (you) GrandPrix.Gold else GrandPrix.RoundelWhite, CircleShape).border(2.px, GrandPrix.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) { P(Fmt.position(car.position), 17, GrandPrix.Ink, Bebas, lh = 1f, ls = 0.02f) }
        Spacer(Modifier.width(10.px))
        val marker = when (car.relation) {
            CircuitRelation.AHEAD -> GrandPrix.RaceRed
            CircuitRelation.BEHIND -> GrandPrix.RaceGreen
            CircuitRelation.YOU -> Color.Transparent
        }
        Box(Modifier.size(5.px, 30.px).background(marker, RoundedCornerShape(3.px)))
        Spacer(Modifier.width(10.px))
        Column(Modifier.weight(1f)) {
            P(CircuitTexts.label(car.kind), 17, text, Barlow, FontWeight.SemiBold)
            P(CircuitTexts.progress(car, view), 14, muted, Barlow, FontWeight.Medium)
        }
        CircuitTexts.gap(car, view)?.let { gap ->
            Spacer(Modifier.width(8.px))
            P(gap, 15, text, Barlow, FontWeight.SemiBold)
        }
    }
}

/** One turn of a chain takes six minutes, a degree a second: calm, and cheap on a screen that is always on. */
private const val CHAIN_TURN_MS = 360_000L
private const val CHAIN_STEP_MS = 1_000L

/**
 * The chains of the habits with a live streak (HabitRacer 2.8), in a row under the circuit: per habit a ring of beads
 * ([ChainRing]) and its name under it. They all turn together, a step a second; only the rings redraw for it.
 */
@Composable
private fun Chains(items: List<RacerChains.Item>, muted: Color) {
    val angle = produceState((System.currentTimeMillis() % CHAIN_TURN_MS) * 360f / CHAIN_TURN_MS) {
        while (true) {
            val ms = System.currentTimeMillis()
            value = (ms % CHAIN_TURN_MS) * 360f / CHAIN_TURN_MS
            delay(CHAIN_STEP_MS - ms % CHAIN_STEP_MS)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.px)) {
        items.forEach { item ->
            Column(Modifier.width(96.px), horizontalAlignment = Alignment.CenterHorizontally) {
                ChainRing(item.chain, angle, muted, Modifier.size(88.px))
                Spacer(Modifier.height(6.px))
                P(item.name, 15, GrandPrix.Cream, Barlow, FontWeight.SemiBold, align = TextAlign.Center)
            }
        }
    }
}

/**
 * One chain, as the app's `StreakChainRing` draws it: a ring of flat gold beads with an ink outline, one per day (per
 * week for a week streak) of the current streak, turning slowly, with the count in the middle. While the streak is at
 * risk the last bead (the one that starts at the top) cracks in four steps ([StreakChain.crack]): a hairline in the
 * morning, a crack in the afternoon, a deep one in the evening, and at the last chance it is about to break, outlined
 * in coral. A long streak keeps one bead per day: the beads get smaller, down to a string of dots. A cracked last bead
 * is drawn larger than the others, so its crack shows at a glance.
 */
@Composable
private fun ChainRing(chain: StreakChain, angle: State<Float>, muted: Color, modifier: Modifier) {
    val track = muted.copy(alpha = 0.35f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawChain(chain, angle.value, track) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            P(chain.beads.toString(), 30, GrandPrix.Cream, Bebas, lh = 0.95f)
            P(chainUnit(chain), 11, muted, Barlow, FontWeight.SemiBold, ls = 0.06f)
        }
    }
}

/** "dagen" or "weken" under the count ("dag", "week" for one). */
private fun chainUnit(chain: StreakChain): String = when (chain.unit) {
    StreakUnit.DAYS -> if (chain.beads == 1) "dag" else "dagen"
    StreakUnit.WEEKS -> if (chain.beads == 1) "week" else "weken"
}

/** The ring, its beads at [rotation] degrees clockwise, and the crack; sizes in proportion to the ring. */
private fun DrawScope.drawChain(chain: StreakChain, rotation: Float, track: Color) {
    val d = size.minDimension
    // The app's proportions (its ring is 156 dp: beads of 9 dp, a cracked one of 11 dp and 12.5 dp at the last
    // chance), so a cracked bead stands out and its crack reads from a distance.
    val maxBead = d * 0.058f
    val crackedBead = d * if (chain.crack == NudgeStage.LAST_CHANCE) 0.08f else 0.07f
    val radius = d / 2f - crackedBead - d * 0.013f
    val center = Offset(size.width / 2f, size.height / 2f)
    drawCircle(track, radius, center, style = Stroke(width = d * 0.013f))
    val count = chain.beads
    if (count <= 0) return
    val step = 360.0 / count
    // Beads touch at most: a little under half the arc between two of them.
    val bead = min(maxBead, (2 * PI * radius / count * 0.42).toFloat()).coerceAtLeast(d * 0.01f)
    val outline = d * 0.009f
    for (index in 0 until count) {
        val last = index == count - 1
        // The last bead starts at the top; the beads before it follow anticlockwise.
        val degrees = -90.0 + rotation - (count - 1 - index) * step
        val a = degrees * PI / 180.0
        val at = Offset(center.x + (radius * cos(a)).toFloat(), center.y + (radius * sin(a)).toFloat())
        val r = if (last && chain.crack != null) max(bead, crackedBead) else bead
        drawCircle(GrandPrix.Gold, r, at)
        if (r >= d * 0.02f) {
            val breaking = last && chain.crack == NudgeStage.LAST_CHANCE
            drawCircle(if (breaking) GrandPrix.Coral else GrandPrix.Ink, r, at, style = Stroke(width = if (breaking) outline * 1.6f else outline))
        }
        if (last) chain.crack?.let { drawCrack(it, at, r) }
    }
}

/** The crack of [stage] across a bead of radius [r] at [at]: longer and deeper with every stage. */
private fun DrawScope.drawCrack(stage: NudgeStage, at: Offset, r: Float) {
    val width = max(size.minDimension * 0.008f, r * if (stage == NudgeStage.LAST_CHANCE) 0.2f else 0.14f)
    for (line in CRACKS.getValue(stage)) {
        val path = Path()
        line.forEachIndexed { i, (x, y) ->
            val point = Offset(at.x + x * r, at.y + y * r)
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(path, GrandPrix.Ink, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The crack lines per stage, in units of the bead's radius from its centre (y down); the app's own. */
private val CRACKS: Map<NudgeStage, List<List<Pair<Float, Float>>>> = mapOf(
    NudgeStage.FRIENDLY to listOf(
        listOf(-0.15f to -0.95f, 0.05f to -0.55f, -0.1f to -0.3f),
    ),
    NudgeStage.COMMENTATOR to listOf(
        listOf(-0.15f to -0.95f, 0.05f to -0.5f, -0.12f to -0.1f, 0.1f to 0.25f),
    ),
    NudgeStage.STRICT to listOf(
        listOf(-0.15f to -0.95f, 0.05f to -0.5f, -0.12f to -0.1f, 0.1f to 0.3f, -0.05f to 0.95f),
        listOf(-0.12f to -0.1f, -0.55f to 0.1f),
    ),
    NudgeStage.LAST_CHANCE to listOf(
        listOf(-0.15f to -0.95f, 0.05f to -0.5f, -0.12f to -0.1f, 0.1f to 0.3f, -0.05f to 0.95f),
        listOf(-0.12f to -0.1f, -0.6f to 0.12f, -0.8f to 0.45f),
        listOf(0.1f to 0.3f, 0.6f to 0.42f),
        listOf(0.05f to -0.5f, 0.55f to -0.7f),
    ),
)

/**
 * HabitRacer's stopwatch habits ("Niet roken", "Vasten") with an attempt that runs now: per attempt a ring that
 * fills towards its target or next milestone, the counted time in it as the app writes it ("3 d 4 u", big figures and
 * small units), and the line about the goal. One attempt stands large beside its text; two or three stand side by
 * side. Only the running attempt reaches Tep (HabitRacer 2.6), so there is no race against earlier attempts here.
 */
@Composable
fun RacerStopwatchScreen(docs: SourceDocs, now: LocalDateTime) {
    val zone = ZoneId.systemDefault()
    val views = remember(docs, now) {
        val at = now.atZone(zone).toInstant()
        RacerStopwatch.running(docs).take(3).map { RacerStopwatch.view(it, at, zone) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(GrandPrix.RacingGreen)) {
        val s = min(maxWidth.value / 900f, maxHeight.value / 540f)
        CompositionLocalProvider(LocalCss provides s) {
            Column(Modifier.fillMaxSize().padding(start = 40.px, end = 40.px, top = 30.px, bottom = 40.px)) {
                val date = now.toLocalDate()
                val overline = "${date.dayOfWeek.getDisplayName(DateStyle.FULL, NL)} ${date.dayOfMonth} ${date.month.getDisplayName(DateStyle.FULL, NL)}"
                P(overline.uppercase(NL), 14, GrandPrix.Gold, Barlow, FontWeight.SemiBold, ls = 0.1f)
                P("STOPWATCH", 60, GrandPrix.Cream, Bebas, lh = 0.9f, ls = 0.02f)
                Spacer(Modifier.height(12.px))
                when (views.size) {
                    0 -> Spacer(Modifier.weight(1f))
                    1 -> SoloAttempt(views[0], Modifier.fillMaxWidth().weight(1f))
                    else -> Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(32.px)) {
                        views.forEach { AttemptColumn(it, views.size, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

/** One running attempt: the big ring on the left, "POGING LOOPT", the name, the start and the goal on the right. */
@Composable
private fun SoloAttempt(v: RacerStopwatch.View, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(52.px)) {
        AttemptRing(v, 330, 96)
        Column(Modifier.weight(1f)) {
            P(RUNNING.uppercase(NL), 17, GrandPrix.Gold, Barlow, FontWeight.SemiBold, ls = 0.1f)
            Spacer(Modifier.height(4.px))
            P(v.name.uppercase(NL), 64, GrandPrix.Cream, Bebas, lh = 0.95f, ls = 0.02f)
            P(v.started, 21, GrandPrix.Sage, Barlow, FontWeight.Medium)
            Spacer(Modifier.height(30.px))
            GoalLine(v, 25, TextAlign.Start)
            v.goalNote?.let { P(it, 22, GrandPrix.Sage, Barlow, FontWeight.Medium) }
            v.quietNote?.let {
                Spacer(Modifier.height(18.px))
                P(it, 17, GrandPrix.Sage, Barlow, FontWeight.Medium)
            }
        }
    }
}

/** One of two or three running attempts: the ring with the name and the goal under it. */
@Composable
private fun AttemptColumn(v: RacerStopwatch.View, count: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val ring = if (count == 2) 222 else 190
        AttemptRing(v, ring, if (count == 2) 66 else 54)
        Spacer(Modifier.height(14.px))
        P(v.name.uppercase(NL), if (count == 2) 40 else 34, GrandPrix.Cream, Bebas, lh = 0.95f, ls = 0.02f, align = TextAlign.Center)
        P(v.started, 16, GrandPrix.Sage, Barlow, FontWeight.Medium, align = TextAlign.Center)
        Spacer(Modifier.height(10.px))
        GoalLine(v, 19, TextAlign.Center)
        v.goalNote?.let { P(it, 17, GrandPrix.Sage, Barlow, FontWeight.Medium, align = TextAlign.Center) }
        v.quietNote?.let { P(it, 14, GrandPrix.Sage, Barlow, FontWeight.Medium, align = TextAlign.Center) }
    }
}

private const val RUNNING = "Poging loopt"

/** "Volgende mijlpaal: 1 week" / "Doel: 16 uur" in cream with the value in gold, as on the app's detail screen. */
@Composable
private fun GoalLine(v: RacerStopwatch.View, size: Int, align: TextAlign) {
    val text = buildAnnotatedString {
        append(v.goalLabel)
        v.goalValue?.let { value ->
            append(" ")
            withStyle(SpanStyle(color = GrandPrix.Gold, fontWeight = FontWeight.Bold)) { append(value) }
        }
    }
    Text(
        text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = GrandPrix.Cream, fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = size.fs,
            lineHeight = (size * 1.2f).fs, textAlign = align, platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
    )
}

/**
 * The ring: an empty track on the green, filled in gold from the top, clockwise, as far as the attempt got towards
 * its target or next milestone; a cream tick at every milestone reached on the way. In it the counted time.
 */
@Composable
private fun AttemptRing(v: RacerStopwatch.View, diameter: Int, timeSize: Int) {
    val d = diameter.px
    val track = GrandPrix.EmptyOnGreen
    val fill = GrandPrix.Gold
    val tick = GrandPrix.Cream
    Box(Modifier.size(d), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.075f
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            if (v.ring > 0f) drawArc(fill, -90f, 360f * v.ring, false, topLeft, arcSize, style = Stroke(stroke))
            val r = (size.minDimension - stroke) / 2f
            val c = center
            v.ticks.forEach { t ->
                val a = Math.toRadians((-90.0 + 360.0 * t))
                val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                drawLine(tick, c + dir * (r - stroke / 2f), c + dir * (r + stroke / 2f), strokeWidth = stroke * 0.18f)
            }
        }
        TimeText(v.time, timeSize)
    }
}

/** "3 d 4 u" with big Bebas figures and small Barlow units, as the app's cards write a running time. */
@Composable
private fun TimeText(time: String, size: Int) {
    val big = size.fs
    val small = (size * 0.36f).fs
    val text = buildAnnotatedString {
        time.split(" ").forEachIndexed { i, part ->
            if (i > 0) withStyle(SpanStyle(fontSize = small)) { append(" ") }
            if (part.all { it.isDigit() }) {
                withStyle(SpanStyle(fontFamily = Bebas, fontSize = big)) { append(part) }
            } else {
                withStyle(SpanStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = small)) { append(part) }
            }
        }
    }
    Text(
        text, maxLines = 1,
        style = TextStyle(
            color = GrandPrix.Cream, fontFamily = Bebas, fontSize = big, lineHeight = big,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
    )
}
