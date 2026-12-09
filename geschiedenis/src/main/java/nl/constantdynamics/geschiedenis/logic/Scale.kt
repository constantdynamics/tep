package nl.constantdynamics.geschiedenis.logic

import nl.constantdynamics.geschiedenis.model.Event
import nl.constantdynamics.geschiedenis.model.Years
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * The zoom of the timeline, in years per dp. Continuous (pinch), but named after the web app's seven levels,
 * from "Millennia" (5 years a pixel) to "Maanden" (0.02).
 */
object Zoom {
    const val MAX = 16.0
    const val MIN = 0.02

    private val LEVELS = listOf(
        5.0 to "Millennia", 2.5 to "500 jaar", 1.0 to "Eeuwen", 0.4 to "50 jaar",
        0.15 to "Decennia", 0.05 to "Jaren", 0.02 to "Maanden",
    )

    /** Nice distances between the year lines; the first that leaves at least [minSpacingDp] between them. */
    private val TICKS = intArrayOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000, 2000, 5000)

    fun clamp(yearsPerDp: Double) = yearsPerDp.coerceIn(MIN, MAX)
    fun clampCenter(year: Double) = year.coerceIn(Years.MIN.toDouble(), Years.MAX.toDouble())

    fun label(yearsPerDp: Double): String = LEVELS.minBy { abs(ln(it.first) - ln(yearsPerDp)) }.second

    fun tick(yearsPerDp: Double, minSpacingDp: Double = 70.0): Int = TICKS.firstOrNull { it / yearsPerDp >= minSpacingDp } ?: TICKS.last()

    /** Years per dp so that [from] … [to] fills [widthDp] (with a little air on both sides). */
    fun fit(from: Double, to: Double, widthDp: Double, air: Double = 0.08): Double =
        clamp((to - from).coerceAtLeast(1.0) * (1 + 2 * air) / widthDp.coerceAtLeast(1.0))
}

/** The quick jumps of the web app's toolbar, as periods that fill the screen. */
enum class Era(val label: String, val from: Int, val to: Int) {
    OUDHEID("Oudheid", -3000, 500),
    MIDDELEEUWEN("Middeleeuwen", 500, 1500),
    RENAISSANCE("Renaissance", 1400, 1650),
    E1800("1800s", 1800, 1900),
    E1900("1900s", 1900, 2000),
    NU("Nu", 1990, Years.now);

    val center: Double get() = (from + to) / 2.0
}

/**
 * The scrubber under the timeline runs on a log scale towards the present, so the crowded last centuries get as much
 * room as the long Oudheid: 3000 v.Chr. … 0 … 1000 … 1500 … 1800 … 1900 … 2000.
 */
object Scrub {
    const val FROM = -4000
    private const val ANCHOR = 2100.0
    private val lo = ln(ANCHOR - FROM)
    private val hi = ln(ANCHOR - Years.MAX)

    fun fraction(year: Double): Float = ((lo - ln(ANCHOR - year.coerceIn(FROM.toDouble(), Years.MAX.toDouble()))) / (lo - hi)).toFloat()

    fun year(fraction: Float): Double = ANCHOR - exp(lo - fraction.coerceIn(0f, 1f) * (lo - hi))

    val LABELS = listOf(-3000, -1000, 0, 500, 1000, 1500, 1700, 1800, 1900, 2000)

    /** How many events start in each of [bins] slices of the scrubber (for the little bar chart behind it). */
    fun histogram(events: List<Event>, bins: Int): IntArray {
        val out = IntArray(bins)
        for (e in events) {
            if (e.end < FROM) continue
            val i = (fraction(e.start.toDouble()) * bins).toInt().coerceIn(0, bins - 1)
            out[i]++
        }
        return out
    }
}

/**
 * Swim lanes as in the web app (assignSwimLanes): sorted by start, each bar in the first lane that has ended,
 * with a minimum bar width. Worked out in years for one zoom, so the lanes stay put while you pan.
 */
object Lanes {
    /** [sorted] must be sorted by start. Returns the lane of each event, in the same order. */
    fun assign(sorted: List<Event>, minWidthYears: Double, gapYears: Double): IntArray {
        val lanes = IntArray(sorted.size)
        val ends = ArrayList<Double>()
        for ((i, e) in sorted.withIndex()) {
            val start = e.start.toDouble()
            val end = maxOf(e.barEnd.toDouble(), start + minWidthYears)
            var lane = -1
            for (l in ends.indices) {
                if (ends[l] <= start - gapYears) {
                    lane = l
                    break
                }
            }
            if (lane == -1) {
                lane = ends.size
                ends.add(end)
            } else {
                ends[lane] = end
            }
            lanes[i] = lane
        }
        return lanes
    }
}
