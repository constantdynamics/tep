package nl.constantdynamics.tep.feedback

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The four circle colours. [id] is what Claude reads ("rood" …); [argb] is how it is drawn. */
enum class MarkColor(val id: String, val label: String, val argb: Long) {
    RED("rood", "Rood", 0xFFE5534B),
    YELLOW("geel", "Geel", 0xFFE8C547),
    GREEN("groen", "Groen", 0xFF4CC38A),
    BLUE("blauw", "Blauw", 0xFF5B9BF0),
}

/** A point on the picture, both coordinates 0..1. */
data class P(val x: Float, val y: Float)

/** One circle: a free stroke in picture coordinates, its colour and an optional note (typed or spoken). */
data class Mark(val color: MarkColor, val points: List<P>, val note: String = "", val spoken: Boolean = false) {
    /** Bounding box x0, y0, x1, y1. */
    fun box(): FloatArray {
        var x0 = 1f; var y0 = 1f; var x1 = 0f; var y1 = 0f
        for (p in points) {
            x0 = minOf(x0, p.x); y0 = minOf(y0, p.y); x1 = maxOf(x1, p.x); y1 = maxOf(y1, p.y)
        }
        return floatArrayOf(x0, y0, minOf(1f, maxOf(x0, x1)), minOf(1f, maxOf(y0, y1)))
    }
}

/** Turning circles into what the feedback inbox stores (PROTOCOL.md §8) and what Claude is told. */
object Marks {
    const val MAX_MARKS = 12
    const val MAX_NOTE = 600
    private const val MAX_POINTS = 120

    /** Thins a stroke: drops points closer than [minStep] to the previous kept one, then caps the count evenly. */
    fun simplify(points: List<P>, minStep: Float = 0.004f, max: Int = MAX_POINTS): List<P> {
        if (points.size <= 2) return points
        val kept = ArrayList<P>()
        for (p in points) {
            val last = kept.lastOrNull()
            if (last == null || hypot(p.x - last.x, p.y - last.y) >= minStep) kept.add(p)
        }
        if (kept.last() != points.last()) kept.add(points.last())
        if (kept.size <= max) return kept
        return (0 until max).map { kept[(it.toLong() * (kept.size - 1) / (max - 1)).toInt()] }
    }

    /** A stroke worth keeping: long enough to be a deliberate circle or underline, not a stray tap. */
    fun isMark(points: List<P>): Boolean {
        if (points.size < 3) return false
        var len = 0f
        for (i in 1 until points.size) len += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        return len >= 0.03f
    }

    private fun r3(f: Float) = (f * 1000f).roundToInt() / 1000.0

    /** The `marks` object of the inbox: numbered circles with colour, note, box and the (thinned) stroke. */
    fun json(marks: List<Mark>, width: Int, height: Int, screen: String?): JsonObject = buildJsonObject {
        put("v", 1)
        put("w", width)
        put("h", height)
        screen?.let { put("screen", it) }
        putJsonArray("marks") {
            marks.take(MAX_MARKS).forEachIndexed { i, m ->
                add(buildJsonObject {
                    put("n", i + 1)
                    put("color", m.color.id)
                    put("note", m.note.trim().take(MAX_NOTE))
                    put("via", if (m.note.isBlank()) "geen" else if (m.spoken) "spraak" else "tekst")
                    putJsonArray("box") { m.box().forEach { add(JsonPrimitive(r3(it))) } }
                    putJsonArray("points") { simplify(m.points, max = 60).forEach { p -> addJsonArray { add(r3(p.x)); add(r3(p.y)) } } }
                })
            }
        }
    }

    /**
     * The text that wakes Claude (the routine's payload): where it came from, how to fetch it, and the notes, so the
     * question per colour can start right away. The token only opens this one item, for 7 days.
     */
    fun fireText(id: String, token: String, source: String, screenLabel: String?, marks: List<Mark>): String = buildString {
        append("Tep-feedback van ").append(if (source == "phone") "Tep op zak (telefoon)" else "de tablet")
        screenLabel?.let { append(", scherm: ").append(it) }
        append(". ").append(marks.size).append(if (marks.size == 1) " cirkel" else " cirkels").append(".\n")
        marks.take(MAX_MARKS).forEachIndexed { i, m ->
            append(i + 1).append(". ").append(m.color.id)
            if (m.note.isNotBlank()) append(if (m.spoken) " (ingesproken): " else ": ").append(m.note.trim().take(MAX_NOTE).replace('\n', ' '))
            append('\n')
        }
        append("Ophalen: tep_feedback_fetch(p_id => '").append(id).append("', p_token => '").append(token).append("')\n")
    }
}
