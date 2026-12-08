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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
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
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.sync.SourceDocs
import nl.constantdynamics.tep.ui.LocalCss
import nl.constantdynamics.tep.ui.fs
import nl.constantdynamics.tep.ui.px
import java.time.LocalDateTime
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.min

/** HabitRacer 2.5's Grand Prix type: Bebas Neue for display text and numbers, Barlow Condensed for the rest. */
private val Bebas = FontFamily(Font(R.font.bebas_neue_regular, FontWeight.Normal))
private val Barlow = FontFamily(
    Font(R.font.barlow_condensed_500, FontWeight.Medium),
    Font(R.font.barlow_condensed_600, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_700, FontWeight.Bold),
)
private val NL = Locale.forLanguageTag("nl-NL")

/**
 * HabitRacer 2.5, its Circuit tab laid out for the tablet: the circuit large on the left, your position and the
 * standings ("Klassement") on the right, in the Grand Prix look (racing green, cream cards, gold, no glow).
 * Turns alternate between the day lap ("Vandaag") and the week of seven laps ("Week").
 */
@Composable
fun RacerScreen(docs: SourceDocs, now: LocalDateTime, turn: Int) {
    val week = Math.floorMod(turn, 2) == 1
    val view: CircuitView = remember(docs, now, week) {
        val day = RacerCircuit.day(docs, now)
        if (week || day.isEmpty) RacerCircuit.week(docs, now) else day
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(GrandPrix.RacingGreen)) {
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
                    P(overline.uppercase(NL), 14, GrandPrix.Gold, Barlow, FontWeight.SemiBold, ls = 0.1f)
                    P(CircuitTexts.TITLE.uppercase(NL), 60, GrandPrix.Cream, Bebas, lh = 0.9f, ls = 0.02f)
                    Spacer(Modifier.height(8.px))
                    Circuit(view, Modifier.fillMaxWidth().weight(1f))
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Header(view)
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

/** The circuit picture, drawn by HabitRacer's own renderer on the racing-green ground. */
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
private fun Header(view: CircuitView) {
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
                P(progress.uppercase(NL), 36, GrandPrix.Gold, Bebas, ls = 0.03f)
                P(note, 16, GrandPrix.Sage, Barlow, FontWeight.Medium)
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
