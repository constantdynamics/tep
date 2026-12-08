// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** An axis-aligned box in pixels. */
data class CircuitBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val area: Float get() = max(0f, width) * max(0f, height)
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2

    fun overlap(other: CircuitBox): Float =
        max(0f, min(right, other.right) - max(left, other.left)) * max(0f, min(bottom, other.bottom) - max(top, other.top))

    fun intersects(other: CircuitBox): Boolean = overlap(other) > 0f

    fun inflate(by: Float): CircuitBox = CircuitBox(left - by, top - by, right + by, bottom + by)

    /** This box moved the least it takes to lie inside [outer] (where it fits; else centred on it in that direction). */
    fun inside(outer: CircuitBox): CircuitBox {
        val dx = if (width > outer.width) outer.centerX - centerX else max(0f, outer.left - left) + min(0f, outer.right - right)
        val dy = if (height > outer.height) outer.centerY - centerY else max(0f, outer.top - top) + min(0f, outer.bottom - bottom)
        return CircuitBox(left + dx, top + dy, right + dx, bottom + dy)
    }

    /** Distance from [point] to this box (0 inside). */
    fun distanceTo(point: CircuitPoint): Float {
        val dx = max(0f, max(left - point.x, point.x - right))
        val dy = max(0f, max(top - point.y, point.y - bottom))
        return sqrt(dx * dx + dy * dy)
    }

    companion object {
        fun centered(x: Float, y: Float, width: Float, height: Float) = CircuitBox(x - width / 2, y - height / 2, x + width / 2, y + height / 2)
    }
}

/** Measures the width in pixels of a label in the label font ([display] false) or the display font, at [sizePx]. */
fun interface CircuitTextMeasure {
    fun width(text: String, sizePx: Float, display: Boolean): Float
}

/**
 * The sizes of a picture in pixels, from the density and the [style]. The track's own width comes from the fitted
 * circuit; cars and kerbs follow it within bounds, so the cars stay recognisable in a small strip and do not grow
 * clumsy in a large view.
 */
class CircuitMetrics(val density: Float, val style: CircuitStyle, trackWidth: Float) {
    private fun dp(value: Float) = value * density

    val compact: Boolean get() = style == CircuitStyle.COMPACT
    val track: Float = trackWidth

    /** The cream edge lines lie this far inside the asphalt's edge, this wide. */
    val edgeInset: Float = max(dp(0.8f), track * 0.08f)
    val edgeLine: Float = max(dp(0.8f), track * 0.06f)

    /** Width of the painted band of a done sector. */
    val sectorBand: Float = (track - 2 * (edgeInset + edgeLine)) * 0.62f
    val sectorMark: Float = max(dp(1f), track * 0.08f)
    val kerb: Float = max(dp(2f), track * 0.28f)
    val checkerCell: Float = max(dp(1.2f), track / 4)
    val pitWidth: Float = track * 0.62f

    /** A ghost's length and width; you are [YOU_SCALE] larger. */
    val carLength: Float = (track * 1.45f).coerceIn(dp(10f), dp(19f))
    val carWidth: Float = carLength * 0.5f
    val carOutline: Float = max(dp(0.9f), carLength * 0.07f)

    fun length(you: Boolean): Float = carLength * if (you) YOU_SCALE else 1f
    fun width(you: Boolean): Float = carWidth * if (you) YOU_SCALE else 1f

    /** Space between two cars nose to tail. */
    val carGap: Float = dp(1.5f)

    val labelText: Float = dp(if (compact) 10f else 11.5f)
    val labelHeight: Float = labelText * 1.32f
    val labelPadding: Float = dp(if (compact) 3f else 4f)
    val labelGap: Float = dp(2f)
    val labelRadius: Float = dp(2f)
    val pitText: Float = dp(if (compact) 10.5f else 12f)

    /** The least room between two labels (and the text by the pit lane), so they never touch. */
    val labelSpacing: Float = dp(3f)

    /** How finely labels are moved while looking for a spot. */
    val labelStep: Float = dp(2f)

    /**
     * The farthest a car's label may lie from the middle of its car: just past the car's nose or tail or the track's
     * kerb beside it, and [LABEL_SLACK_DP] more. A ghost whose label finds no room that close goes without one.
     */
    fun labelReach(you: Boolean): Float = max(length(you) / 2, track / 2 + kerb) + labelGap + dp(LABEL_SLACK_DP)

    companion object {
        const val YOU_SCALE = 1.3f

        /** See [labelReach]. */
        const val LABEL_SLACK_DP = 5f

        /** The track of a compact picture is this much wider than the layout's own proportion. */
        const val COMPACT_TRACK = 1.15f

        /** Room (dp) around the circuit for the labels on the outside. */
        fun paddingDp(style: CircuitStyle): Float = if (style == CircuitStyle.COMPACT) 4f else 8f

        /** Bounds (dp) of the track's width, whatever the size of the picture. */
        const val MIN_TRACK_DP = 6f
        const val MAX_TRACK_DP = 18f
    }
}

/** A car where it is drawn: [pose] is the middle of the car, heading in the driving direction. */
data class PlacedCar(val car: SceneCar, val pose: TrackPose, val length: Float, val width: Float) {
    /** The axis-aligned box around the car. */
    val box: CircuitBox
        get() {
            val c = abs(cos(pose.heading))
            val s = abs(sin(pose.heading))
            return CircuitBox.centered(pose.x, pose.y, length * c + width * s, length * s + width * c)
        }
}

/**
 * A label where it is drawn. [car] is null for the text by the pit lane, whose [box] holds just its letters (a car's
 * label is a tag with room around its text). [display] picks the display font (Bebas Neue) over the label font
 * (Barlow Condensed).
 */
data class PlacedLabel(val text: String, val box: CircuitBox, val car: SceneCar?, val display: Boolean, val textSize: Float)

/**
 * The whole picture in pixels: the fitted [circuit], every car in drawing order (ghosts from the back of the field,
 * you last, on top) and the labels. Pure, so it is tested without a canvas; [CircuitRenderer] only paints it.
 */
class CircuitFrame(
    val scene: CircuitScene,
    val circuit: FittedCircuit,
    val metrics: CircuitMetrics,
    val cars: List<PlacedCar>,
    val labels: List<PlacedLabel>,
    val pitLabel: PlacedLabel?,
) {
    val width: Float get() = circuit.width
    val height: Float get() = circuit.height

    companion object {
        /**
         * Lays out [scene] in a [width] × [height] pixel picture at [density] (pixels per dp): picks the circuit
         * variant for the rectangle ([CircuitLayout.forAspect]), places the cars on the track or in the pit lane and
         * the labels where they cover the least (see [CircuitPlacement]).
         */
        fun layout(scene: CircuitScene, width: Float, height: Float, density: Float, measure: CircuitTextMeasure): CircuitFrame {
            val layout = CircuitLayout.forAspect(width / max(1f, height))
            val circuit = FittedCircuit(
                layout = layout,
                width = width,
                height = height,
                padding = density * CircuitMetrics.paddingDp(scene.style),
                trackScale = if (scene.style == CircuitStyle.COMPACT) CircuitMetrics.COMPACT_TRACK else 1f,
                minTrackWidth = density * CircuitMetrics.MIN_TRACK_DP,
                maxTrackWidth = density * CircuitMetrics.MAX_TRACK_DP,
            )
            val metrics = CircuitMetrics(density, scene.style, circuit.trackWidth)
            return CircuitPlacement(scene, circuit, metrics, measure).frame()
        }
    }
}
