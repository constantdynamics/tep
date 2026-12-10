// Copied from HabitRacer 2.5 (ui/theme/Color.kt, ui/circuit/CircuitPalette.kt, domain/logic/Formatting.kt), with 2.8's
// place colours, so Tep draws HabitRacer in its own Grand Prix look; keep in step with the app.
package nl.constantdynamics.tep.racer

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import nl.constantdynamics.tep.R
import java.math.BigInteger
import java.math.RoundingMode

// Grand Prix palette: a 1970s race poster. Racing green, cream paper, gold stripes, flat colours, no glow.

/** Raw Grand Prix colour values. The dark scheme uses them as they are; the light scheme reuses most. */
object GrandPrix {
    /** Racing green: the dark ground, and the "green block" on cream in both schemes. */
    val RacingGreen = Color(0xFF123B2C)

    /** Deep green: navigation bar, icon disc, season band and the hard card shadow of the dark scheme. */
    val DeepGreen = Color(0xFF0A2A1F)

    /** Cream card, and text on green. */
    val Cream = Color(0xFFF2E8CF)

    /** Start-number roundel and check button: the lightest paper tone. */
    val RoundelWhite = Color(0xFFFBF6E6)

    /** Text on cream, and every outline. */
    val Ink = Color(0xFF10261D)

    /** Secondary text on cream (6.3:1 on [Cream]). */
    val MutedInk = Color(0xFF47574B)

    /** Secondary text on green (6.8:1 on [RacingGreen]). */
    val Sage = Color(0xFFB7C4AE)

    /** The accent: primary button, stripes, "Jij". Gold fills always carry [Ink] text (7.3:1). */
    val Gold = Color(0xFFE0A526)

    /** Second accent: "Voor je", the flame, warnings. Legible on cream (5.4:1), not on green. */
    val RaceRed = Color(0xFFA93226)

    /** Race: behind you (3.2:1 on both [Cream] and [RacingGreen]). */
    val RaceGreen = Color(0xFF3F8F6B)

    /** Track and divider lines on cream. */
    val TrackLine = Color(0xFFCDBE95)

    /** Empty progress on cream. */
    val EmptyOnCream = Color(0xFFDFD1AA)

    /** Empty progress on green. */
    val EmptyOnGreen = Color(0xFF4A7361)

    /** Enamel bronze (trophy shields). */
    val Bronze = Color(0xFFB5652B)

    /** Enamel silver (trophy shields). */
    val Silver = Color(0xFFC3C8C4)

    /** Warning and error text on green, where [RaceRed] is too dark (5.8:1 on [RacingGreen]). */
    val Coral = Color(0xFFF19A8B)

    /** Light scheme: the warm paper ground. */
    val Paper = Color(0xFFE9DEC0)

    /** Light scheme: the card, one step lighter than [Paper]. */
    val PaperCard = Color(0xFFF8F1DC)

    /** Light scheme: roundel and check button. */
    val PaperWhite = Color(0xFFFFFCF2)

    /** Light scheme: "behind you", darkened from [RaceGreen] to keep 3:1 on [Paper] (3.4:1; 4.0:1 on the card). */
    val RaceGreenOnPaper = Color(0xFF34845F)

    /** Light scheme: empty progress on the card. */
    val EmptyOnPaperCard = Color(0xFFE2D6B4)

    /** Light scheme: empty progress and lines on the paper ground. */
    val EmptyOnPaper = Color(0xFFD2C49C)

    /**
     * The five score colours on green (red, orange, yellow, light green, green; see `ScoreLevel`): bright enough for
     * 4:1 on [RacingGreen] and 5:1 on [DeepGreen]. The widgets always use these.
     */
    val ScoreOnGreen: List<Color> = listOf(
        Color(0xFFEE6B55),
        Color(0xFFF59A3E),
        Color(0xFFF3CD4A),
        Color(0xFF9FD46B),
        Color(0xFF45B378),
    )

    /**
     * Circuit: a done sector at its best ever (F1's purple sector). Sector colours are painted on the circuit's
     * track ([DeepGreen] in the dark scheme and the widgets, [RacingGreen] in the light scheme): 4.3:1 on
     * [RacingGreen], 5.3:1 on [DeepGreen]. On paper they need a track-coloured ground or an ink outline.
     */
    val SectorPurple = Color(0xFFB57BFF)

    /** Circuit: a done sector better than usual (F1's green sector); 4.7:1 on [RacingGreen]. */
    val SectorGreen = Color(0xFF45B378)

    /** Circuit: a done sector, not better than usual (F1's yellow sector); 8.1:1 on [RacingGreen]. */
    val SectorYellow = Color(0xFFF3CD4A)

    /**
     * The five score colours on paper: deep enough for 3:1 on every paper tone ([Paper], [Cream], [PaperCard]), so
     * the yellow is an ochre and the light green an olive; told apart by hue.
     */
    val ScoreOnPaper: List<Color> = listOf(
        RaceRed,
        Color(0xFFC25E14),
        Color(0xFF9A7608),
        Color(0xFF5E8A1E),
        Color(0xFF2A7A4C),
    )
}

/**
 * The flat ground behind the circuit in the colour of your standing (HabitRacer 2.8, [PlaceColors]): P1 purple, then
 * green, yellow (an ochre), orange, the last place red. Deep tones on which the circuit's cream edges and cream text
 * read (cream on the ochre still 4:1); its dark asphalt stands out on each of them.
 */
fun PlaceColor.ground(): Color = when (this) {
    PlaceColor.PURPLE -> Color(0xFF4A2C7A)
    PlaceColor.GREEN -> Color(0xFF1E6A44)
    PlaceColor.YELLOW -> Color(0xFF8A6A0C)
    PlaceColor.ORANGE -> Color(0xFF9A4A14)
    PlaceColor.RED -> Color(0xFF8A2A20)
}

/** The Dutch number formats the circuit texts need (HabitRacer's Fmt). */
object Fmt {
    private const val MINUS = "−"
    private const val NO_BREAK_SPACE = " "

    /** "3", "2,4", "−0,6": one decimal at most, a decimal comma and a real minus sign. */
    fun oneDecimal(value: Double): String {
        if (!value.isFinite()) return "–"
        val tenths = tenths(value)
        val (whole, fraction) = tenths.abs().divideAndRemainder(BigInteger.TEN)
        val sign = if (tenths.signum() < 0) MINUS else ""
        return sign + whole + if (fraction.signum() == 0) "" else ",$fraction"
    }

    /** [value] in whole tenths as [oneDecimal] rounds it: 3.45 -> 35; zero for NaN and infinities. */
    fun tenths(value: Double): BigInteger =
        if (value.isFinite()) value.toBigDecimal().setScale(1, RoundingMode.HALF_UP).unscaledValue() else BigInteger.ZERO

    fun position(position: Int): String = "P$position"

    /** "P3 / 16": your position with the size of the field, with no-break spaces around the slash. */
    fun positionOf(position: Int, total: Int): String = "${position(position)}$NO_BREAK_SPACE/$NO_BREAK_SPACE$total"
}

/** The two typefaces of the circuit picture: Bebas Neue ([display], short labels) and Barlow Condensed ([label]). */
data class CircuitTypefaces(val display: Typeface, val label: Typeface) {
    companion object {
        private var cached: CircuitTypefaces? = null

        /** The bundled Grand Prix typefaces (loaded once per process), the condensed system font if one fails. */
        fun load(context: Context): CircuitTypefaces = cached ?: CircuitTypefaces(
            font(context, nl.constantdynamics.tep.core.R.font.bebas_neue_regular, Typeface.BOLD),
            font(context, nl.constantdynamics.tep.core.R.font.barlow_condensed_600, Typeface.NORMAL),
        ).also { cached = it }

        private fun font(context: Context, res: Int, fallback: Int): Typeface =
            runCatching { ResourcesCompat.getFont(context, res) }.getOrNull() ?: Typeface.create("sans-serif-condensed", fallback)
    }
}

/**
 * The colours of the circuit picture as ARGB ints, for an android.graphics canvas, with its [typefaces]. Flat
 * Grand Prix colours: a dark green asphalt with cream edge lines, red and white kerbs, the F1 sector colours, and
 * the race colours for the cars (red ahead of you, gold you, green behind you).
 *
 * Make one with [of] (the scheme and the container the picture lies on), [dark], [light] or [widget].
 *
 * @property background filled behind the circuit; 0 (transparent) draws on whatever lies below.
 */
data class CircuitPalette(
    @ColorInt val background: Int,
    @ColorInt val asphalt: Int,
    @ColorInt val edge: Int,
    @ColorInt val sectorMark: Int,
    @ColorInt val checkerLight: Int,
    @ColorInt val checkerDark: Int,
    @ColorInt val kerbRed: Int,
    @ColorInt val kerbWhite: Int,
    @ColorInt val sectorPurple: Int,
    @ColorInt val sectorGreen: Int,
    @ColorInt val sectorYellow: Int,
    @ColorInt val carAhead: Int,
    @ColorInt val carYou: Int,
    @ColorInt val carBehind: Int,
    /**
     * The label of a car behind you: a deeper green than the car, so its roundel-white text reads at 4.5:1 (the
     * labels of the other cars are filled with the car's own colour).
     */
    @ColorInt val labelBehind: Int,
    /** Outline of a ghost: cream, so a red or green car stands out on the asphalt. */
    @ColorInt val ghostOutline: Int,
    /** Outline of your car (ink, as every gold fill), and the colour of the tyres. */
    @ColorInt val youOutline: Int,
    /** The text by the pit lane, on [background]. */
    @ColorInt val text: Int,
    val typefaces: CircuitTypefaces,
) {
    @ColorInt
    fun sector(color: SectorColor): Int = when (color) {
        SectorColor.PURPLE -> sectorPurple
        SectorColor.GREEN -> sectorGreen
        SectorColor.YELLOW -> sectorYellow
        SectorColor.NONE -> asphalt
    }

    @ColorInt
    fun car(relation: CircuitRelation): Int = when (relation) {
        CircuitRelation.AHEAD -> carAhead
        CircuitRelation.YOU -> carYou
        CircuitRelation.BEHIND -> carBehind
    }

    /** The fill of a car's label. */
    @ColorInt
    fun label(relation: CircuitRelation): Int = if (relation == CircuitRelation.BEHIND) labelBehind else car(relation)

    /** Text on a label filled with [fill]: ink on a light fill (gold), roundel white on a dark one (red, green). */
    @ColorInt
    fun onFill(@ColorInt fill: Int): Int = if (Color(fill).luminance() > INK_ABOVE_LUMINANCE) GrandPrix.Ink.toArgb() else GrandPrix.RoundelWhite.toArgb()

    companion object {
        /** Above this luminance a fill carries ink text, below it roundel white. */
        private const val INK_ABOVE_LUMINANCE = 0.18f

        /** "Donker" on the racing-green ground: the scheme Tep shows (HabitRacer's widgets use it too). */
        fun dark(typefaces: CircuitTypefaces, background: Int = GrandPrix.RacingGreen.toArgb()): CircuitPalette = CircuitPalette(
            background = background,
            asphalt = GrandPrix.DeepGreen.toArgb(),
            edge = GrandPrix.Cream.toArgb(),
            sectorMark = GrandPrix.Cream.toArgb(),
            checkerLight = GrandPrix.RoundelWhite.toArgb(),
            checkerDark = GrandPrix.Ink.toArgb(),
            kerbRed = GrandPrix.RaceRed.toArgb(),
            kerbWhite = GrandPrix.RoundelWhite.toArgb(),
            sectorPurple = GrandPrix.SectorPurple.toArgb(),
            sectorGreen = GrandPrix.SectorGreen.toArgb(),
            sectorYellow = GrandPrix.SectorYellow.toArgb(),
            carAhead = GrandPrix.RaceRed.toArgb(),
            carYou = GrandPrix.Gold.toArgb(),
            carBehind = GrandPrix.RaceGreen.toArgb(),
            labelBehind = GrandPrix.ScoreOnPaper[4].toArgb(),
            ghostOutline = GrandPrix.Cream.toArgb(),
            youOutline = GrandPrix.Ink.toArgb(),
            text = GrandPrix.Cream.toArgb(),
            typefaces = typefaces,
        )
    }
}
