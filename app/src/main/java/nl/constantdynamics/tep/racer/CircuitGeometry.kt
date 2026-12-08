// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** A point in the circuit's own space or in pixels; y grows downwards, as on a canvas. */
data class CircuitPoint(val x: Float, val y: Float) {
    fun distanceTo(other: CircuitPoint): Float = hypot(x - other.x, y - other.y)
}

/**
 * A point on the track with the driving direction there: [heading] in radians, 0 along +x and PI/2 along +y
 * (downwards on a canvas).
 */
data class TrackPose(val x: Float, val y: Float, val heading: Float) {
    val point: CircuitPoint get() = CircuitPoint(x, y)

    /** The point [distance] to the driver's left (negative: to the right). */
    fun lateral(distance: Float): CircuitPoint = CircuitPoint(x + sin(heading) * distance, y - cos(heading) * distance)

    /** The point [distance] ahead along the heading (negative: behind). */
    fun ahead(distance: Float): CircuitPoint = CircuitPoint(x + cos(heading) * distance, y + sin(heading) * distance)
}

/** Which way a lateral offset goes: to the driver's left or right. */
enum class TrackSide(val sign: Float) { LEFT(1f), RIGHT(-1f) }

/**
 * One corner of the circuit's outline: the corner point of the polygon and the radius of the arc that rounds it off.
 * [kerb] puts red and white kerbs on its inside.
 */
internal data class Corner(val x: Float, val y: Float, val radius: Float, val kerb: Boolean = false)

/**
 * HabitRacer's own fantasy circuit ("not a real-world track"), defined once in a normalised space: a closed loop of
 * straights and circular arcs (a polygon whose corners are rounded off), driven anticlockwise on screen: a long
 * start straight along the bottom with the pit lane on its inside, turn 1 at its end, a fast sweep up the right-hand
 * side, a chicane on the top straight, a right-hand hairpin that dips into the infield, and fast bends down the
 * left-hand side back to the final corner.
 *
 * There are two variants of the same layout ([WIDE] for strips, pictures and widgets, [FULL] for the large view);
 * [forAspect] picks the one that suits a rectangle. A position on the lap is a fraction `f` of its length from the
 * checkered line (`f = 0`) in the driving direction ([pose]); the arc-length parameterisation is exact.
 *
 * @property trackWidth the width of the track in the layout's units (a layout is one and a half to two units wide).
 */
class CircuitLayout internal constructor(
    val name: String,
    corners: List<Corner>,
    /** Index of the corner after which the start straight begins (the straight runs to the next corner). */
    startStraightAfter: Int,
    /** Where the checkered line lies on the start straight, as a fraction of that straight. */
    startLineAt: Float,
    /** The part of the start straight the pit lane runs along (fractions of the straight). */
    pitFrom: Float,
    pitTo: Float,
    /** How far the pit lane lies from the track's centre line, to the inside (left), in track widths. */
    pitOffset: Float,
    val trackWidth: Float,
) {
    private val segments: List<Segment>
    private val starts: FloatArray

    /** Length of one lap in the layout's units. */
    val length: Float

    /** Arc-length position of the checkered line. */
    private val lineAt: Float

    /** Corners with kerbs, as lap fractions from the line ([KerbSpan]). */
    val kerbs: List<KerbSpan>

    /** The pit lane alongside the start straight, on the inside. */
    val pitLane: PitLane

    /** Bounding box of the centre line. */
    val minX: Float
    val minY: Float
    val maxX: Float
    val maxY: Float

    init {
        require(corners.size >= 3) { "A circuit needs at least three corners" }
        val arcs = corners.indices.map { index -> arcOf(corners[(index - 1 + corners.size) % corners.size], corners[index], corners[(index + 1) % corners.size]) }
        val list = mutableListOf<Segment>()
        val straightIndex = IntArray(corners.size)
        arcs.forEachIndexed { index, arc ->
            list += arc
            val next = arcs[(index + 1) % arcs.size]
            straightIndex[index] = list.size
            list += Segment.Line(arc.endX, arc.endY, next.startX, next.startY)
        }
        segments = list
        starts = FloatArray(list.size)
        var total = 0f
        list.forEachIndexed { index, segment ->
            starts[index] = total
            total += segment.length
        }
        length = total
        val straight = straightIndex[startStraightAfter]
        val straightSegment = list[straight] as Segment.Line
        lineAt = starts[straight] + straightSegment.length * startLineAt
        kerbs = arcs.mapIndexedNotNull { index, arc ->
            if (!corners[index].kerb) return@mapIndexedNotNull null
            val start = starts[list.indexOf(arc)]
            KerbSpan(fractionAt(start), fractionAt(start + arc.length), if (arc.turn < 0) TrackSide.LEFT else TrackSide.RIGHT)
        }
        val from = poseAtDistance(starts[straight] + straightSegment.length * pitFrom)
        val to = poseAtDistance(starts[straight] + straightSegment.length * pitTo)
        val offset = pitOffset * trackWidth
        pitLane = PitLane(
            start = TrackPose(from.lateral(offset).x, from.lateral(offset).y, from.heading),
            end = TrackPose(to.lateral(offset).x, to.lateral(offset).y, to.heading),
            entry = fractionAt(starts[straight] + straightSegment.length * (pitFrom - PIT_RAMP)),
            exit = fractionAt(starts[straight] + straightSegment.length * (pitTo + PIT_RAMP)),
        )
        val points = sample(SAMPLES)
        minX = points.minOf { it.x }
        minY = points.minOf { it.y }
        maxX = points.maxOf { it.x }
        maxY = points.maxOf { it.y }
    }

    /** The natural aspect ratio (width / height) of the layout with its track. */
    val aspect: Float get() = (maxX - minX + trackWidth * 2) / (maxY - minY + trackWidth * 2)

    /** The pose at lap fraction [f] from the checkered line (any value: it wraps around). */
    fun pose(f: Float): TrackPose = poseAtDistance(lineAt + wrap(f) * length)

    /** [count] points evenly spread over the lap from the line, in the driving direction. */
    fun sample(count: Int): List<CircuitPoint> = List(count) { pose(it.toFloat() / count).point }

    /** The lap fractions of the boundaries of [sectors] equal sectors, the line (0) first; none for no sectors. */
    fun sectorBoundaries(sectors: Int): List<Float> = List(max(0, sectors)) { it.toFloat() / sectors }

    private fun fractionAt(distance: Float): Float = wrap((distance - lineAt) / length)

    private fun poseAtDistance(distance: Float): TrackPose {
        var s = distance % length
        if (s < 0) s += length
        var low = 0
        var high = starts.size - 1
        while (low < high) {
            val middle = (low + high + 1) ushr 1
            if (starts[middle] <= s) low = middle else high = middle - 1
        }
        return segments[low].pose(s - starts[low])
    }

    companion object {
        private const val SAMPLES = 720

        /** How far before and after the pit lane it joins the track, as a fraction of the start straight. */
        private const val PIT_RAMP = 0.07f

        /** Wraps a lap fraction into 0..1 (1 itself stays 1, so "all done" stands on the line). */
        internal fun wrap(f: Float): Float = if (f in 0f..1f) f else (f % 1f).let { if (it < 0) it + 1f else it }

        /**
         * For strips, pictures and widgets, about 2.6 : 1: the start straight along the bottom, the hairpin dipping
         * into a low infield.
         */
        val WIDE: CircuitLayout = CircuitLayout(
            name = "wide",
            corners = listOf(
                Corner(0.16f, 0.64f, 0.12f, kerb = true), // final corner
                Corner(1.50f, 0.64f, 0.10f, kerb = true), // turn 1
                Corner(1.76f, 0.42f, 0.14f), // the fast sweep up the right
                Corner(1.72f, 0.12f, 0.13f, kerb = true),
                Corner(1.44f, 0.04f, 0.12f),
                Corner(1.20f, 0.04f, 0.045f, kerb = true), // chicane
                Corner(1.11f, 0.13f, 0.045f, kerb = true),
                Corner(0.90f, 0.13f, 0.045f), // into the hairpin
                Corner(0.90f, 0.38f, 0.07f, kerb = true), // hairpin
                Corner(0.74f, 0.38f, 0.07f, kerb = true),
                Corner(0.70f, 0.16f, 0.06f),
                Corner(0.55f, 0.04f, 0.08f), // fast bends over the top left and down the left side
                Corner(0.12f, 0.05f, 0.09f, kerb = true),
                Corner(0.05f, 0.34f, 0.11f),
            ),
            startStraightAfter = 0,
            startLineAt = 0.42f,
            pitFrom = 0.16f,
            pitTo = 0.78f,
            pitOffset = 1.7f,
            trackWidth = 0.05f,
        )

        /** For the large view, about 1.6 : 1: the same corners with room for a deeper hairpin. */
        val FULL: CircuitLayout = CircuitLayout(
            name = "full",
            corners = listOf(
                Corner(0.16f, 0.90f, 0.14f, kerb = true), // final corner
                Corner(1.20f, 0.90f, 0.10f, kerb = true), // turn 1
                Corner(1.44f, 0.66f, 0.16f), // the fast sweep up the right
                Corner(1.44f, 0.24f, 0.20f, kerb = true),
                Corner(1.18f, 0.08f, 0.14f),
                Corner(1.00f, 0.08f, 0.05f, kerb = true), // chicane
                Corner(0.91f, 0.18f, 0.05f, kerb = true),
                Corner(0.72f, 0.18f, 0.05f), // into the hairpin
                Corner(0.72f, 0.60f, 0.075f, kerb = true), // hairpin
                Corner(0.55f, 0.60f, 0.075f, kerb = true),
                Corner(0.51f, 0.22f, 0.08f),
                Corner(0.37f, 0.08f, 0.10f), // fast bends over the top left and down the left side
                Corner(0.12f, 0.10f, 0.10f, kerb = true),
                Corner(0.06f, 0.52f, 0.12f),
            ),
            startStraightAfter = 0,
            startLineAt = 0.40f,
            pitFrom = 0.18f,
            pitTo = 0.80f,
            pitOffset = 1.8f,
            trackWidth = 0.045f,
        )

        /** Both variants. */
        val ALL: List<CircuitLayout> = listOf(WIDE, FULL)

        /**
         * The variant for a rectangle of [aspect] (width / height): the one whose own aspect is nearest on a log scale,
         * so the one that leaves the least room unused. From a little over 2 : 1 up (the strip on Vandaag, the 4×2
         * widget) that is [WIDE]; up to 2 : 1 (the notification, the tab) [FULL].
         */
        fun forAspect(aspect: Float): CircuitLayout =
            ALL.minBy { abs(ln(it.aspect) - ln(aspect.coerceAtLeast(MIN_ASPECT))) }

        private const val MIN_ASPECT = 0.1f
    }
}

/** A corner with kerbs: from lap fraction [from] to [to] in the driving direction, on the [inside] of the turn. */
data class KerbSpan(val from: Float, val to: Float, val inside: TrackSide)

/**
 * The pit lane: a straight lane from [start] to [end] alongside the start straight, in the driving direction, joined
 * to the track at lap fractions [entry] (before) and [exit] (after).
 */
data class PitLane(val start: TrackPose, val end: TrackPose, val entry: Float, val exit: Float) {
    val length: Float get() = start.point.distanceTo(end.point)

    /** The pose [fraction] of the way from [start] to [end]. */
    fun at(fraction: Float): TrackPose =
        TrackPose(start.x + (end.x - start.x) * fraction, start.y + (end.y - start.y) * fraction, start.heading)
}

/** A piece of the centre line: a straight or a circular arc. */
private sealed interface Segment {
    val length: Float

    /** The pose [distance] into this segment. */
    fun pose(distance: Float): TrackPose

    class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float) : Segment {
        override val length: Float = hypot(x1 - x0, y1 - y0)
        private val heading = atan2(y1 - y0, x1 - x0)

        override fun pose(distance: Float): TrackPose {
            val t = if (length == 0f) 0f else (distance / length).coerceIn(0f, 1f)
            return TrackPose(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, heading)
        }
    }

    /** An arc around ([cx], [cy]) with [radius], from angle [from] turning by [turn] radians (negative: anticlockwise on screen). */
    class Arc(val cx: Float, val cy: Float, val radius: Float, val from: Float, val turn: Float) : Segment {
        override val length: Float = abs(turn) * radius
        val startX: Float get() = cx + radius * cos(from)
        val startY: Float get() = cy + radius * sin(from)
        val endX: Float get() = cx + radius * cos(from + turn)
        val endY: Float get() = cy + radius * sin(from + turn)

        override fun pose(distance: Float): TrackPose {
            val angle = from + turn * if (length == 0f) 0f else (distance / length).coerceIn(0f, 1f)
            val heading = angle + if (turn >= 0) HALF_PI else -HALF_PI
            return TrackPose(cx + radius * cos(angle), cy + radius * sin(angle), heading)
        }
    }
}

private const val HALF_PI = (PI / 2).toFloat()

/**
 * The arc that rounds off [corner] between the straights from [previous] and to [next]: tangent to both, with the
 * corner's radius.
 */
private fun arcOf(previous: Corner, corner: Corner, next: Corner): Segment.Arc {
    val inX = corner.x - previous.x
    val inY = corner.y - previous.y
    val inLength = hypot(inX, inY)
    val dinX = inX / inLength
    val dinY = inY / inLength
    val outX = next.x - corner.x
    val outY = next.y - corner.y
    val outLength = hypot(outX, outY)
    val doutX = outX / outLength
    val doutY = outY / outLength
    val turn = atan2(dinX * doutY - dinY * doutX, dinX * doutX + dinY * doutY)
    val tangent = corner.radius * tan(abs(turn) / 2)
    val startX = corner.x - dinX * tangent
    val startY = corner.y - dinY * tangent
    val sign = if (turn >= 0) 1f else -1f
    val cx = startX - dinY * sign * corner.radius
    val cy = startY + dinX * sign * corner.radius
    return Segment.Arc(cx, cy, corner.radius, atan2(startY - cy, startX - cx), turn)
}

/**
 * A [layout] fitted into a [width] × [height] pixel rectangle with [padding] on every side: scaled to fit, centred,
 * and stretched by at most [MAX_STRETCH] in one direction to fill the rectangle better. [trackScale] makes the track
 * thinner (below 1) or wider; [minTrackWidth] and [maxTrackWidth] bound it in pixels.
 */
class FittedCircuit(
    val layout: CircuitLayout,
    val width: Float,
    val height: Float,
    padding: Float = 0f,
    trackScale: Float = 1f,
    minTrackWidth: Float = 0f,
    maxTrackWidth: Float = Float.MAX_VALUE,
) {
    private val scaleX: Float
    private val scaleY: Float
    private val offsetX: Float
    private val offsetY: Float

    /** Width of the track in pixels. */
    val trackWidth: Float

    init {
        val margin = layout.trackWidth
        val boxWidth = layout.maxX - layout.minX + margin * 2
        val boxHeight = layout.maxY - layout.minY + margin * 2
        val availableWidth = max(1f, width - padding * 2)
        val availableHeight = max(1f, height - padding * 2)
        val byWidth = availableWidth / boxWidth
        val byHeight = availableHeight / boxHeight
        val base = min(byWidth, byHeight)
        scaleX = min(byWidth, base * MAX_STRETCH)
        scaleY = min(byHeight, base * MAX_STRETCH)
        offsetX = (width - boxWidth * scaleX) / 2 - (layout.minX - margin) * scaleX
        offsetY = (height - boxHeight * scaleY) / 2 - (layout.minY - margin) * scaleY
        trackWidth = (layout.trackWidth * min(scaleX, scaleY) * trackScale).coerceIn(minTrackWidth, max(minTrackWidth, maxTrackWidth))
    }

    /** Smaller of the two scales: pixels per layout unit where it is tightest. */
    val scale: Float get() = min(scaleX, scaleY)

    /** Length of one lap in pixels (along the centre line, approximately where stretched). */
    val length: Float by lazy { outline(1f).let { points -> points.indices.sumOf { points[it].distanceTo(points[(it + 1) % points.size]).toDouble() }.toFloat() } }

    fun map(point: CircuitPoint): CircuitPoint = CircuitPoint(offsetX + point.x * scaleX, offsetY + point.y * scaleY)

    /** The pose at lap fraction [f] in pixels (the heading follows the stretch). */
    fun pose(f: Float): TrackPose = map(layout.pose(f))

    fun map(pose: TrackPose): TrackPose {
        val point = map(pose.point)
        return TrackPose(point.x, point.y, atan2(sin(pose.heading) * scaleY, cos(pose.heading) * scaleX))
    }

    /** The whole centre line as a closed polyline from the checkered line, a point about every [step] pixels. */
    fun outline(step: Float = DEFAULT_STEP): List<CircuitPoint> {
        val count = max(MIN_POINTS, (layout.length * scale / step).toInt())
        return List(count) { map(layout.pose(it.toFloat() / count).point) }
    }

    /** The centre line from lap fraction [from] to [to] (in the driving direction), a point about every [step] pixels. */
    fun polyline(from: Float, to: Float, step: Float = DEFAULT_STEP): List<CircuitPoint> {
        val span = to - from
        if (span <= 0f) return emptyList()
        val count = max(2, (layout.length * scale * span / step).toInt() + 1)
        return List(count) { map(layout.pose(from + span * it / (count - 1)).point) }
    }

    /** The pit lane in pixels. */
    val pitLane: PitLane by lazy {
        val lane = layout.pitLane
        PitLane(map(lane.start), map(lane.end), lane.entry, lane.exit)
    }

    companion object {
        /** At most this much more scale in one direction than in the other. */
        const val MAX_STRETCH = 1.12f
        private const val DEFAULT_STEP = 2f
        private const val MIN_POINTS = 64
    }
}
