// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Places the cars and the labels of a [scene] on a fitted [circuit].
 *
 * Cars on track stand with their nose at their place on the lap. Cars that would touch are moved back along the
 * track, one behind the other, so none hides another: the car further on the lap stays put, and of two cars on the
 * same spot the better placed one (you, in a tie) stays in front. Cars in the pit lane queue up in it, the best
 * placed at the exit end.
 *
 * Labels stay near their car and go where they cover the least: every label tries spots all around its car, out to
 * just off the track beside it ([CircuitMetrics.labelReach]), inside the picture and at least
 * [CircuitMetrics.labelSpacing] from every other label, and takes the one that covers the least of the cars, the
 * checkered line, the track and the pit lane, close to its car and preferably not nearer another car. Your label is
 * placed first, then the text by the pit lane (the free spot nearest the lane, never across the track), then the
 * ghosts best first. A ghost's label that finds no free spot near its car is left out rather than put far away (its
 * colour still tells ahead from behind), and so are the labels of ghosts queued in the pit lane when there are two or
 * more (they would not say which is which); your label never is.
 */
internal class CircuitPlacement(
    private val scene: CircuitScene,
    private val circuit: FittedCircuit,
    private val metrics: CircuitMetrics,
    private val measure: CircuitTextMeasure,
) {
    private val lap = circuit.length
    private val bounds = CircuitBox(0f, 0f, circuit.width, circuit.height).inflate(-metrics.density)
    private val trackStep = max(metrics.density * 2f, metrics.track * 0.5f)
    private val trackSamples: List<CircuitPoint> = circuit.outline(trackStep)
    /** The middle line of every kerb, on the inside of its corner. */
    private val kerbSamples: List<CircuitPoint> = circuit.layout.kerbs.flatMap { kerb ->
        val to = if (kerb.to < kerb.from) kerb.to + 1f else kerb.to
        val count = max(2, ((to - kerb.from) * lap / trackStep).toInt() + 1)
        List(count) { index ->
            circuit.pose(kerb.from + (to - kerb.from) * index / (count - 1)).lateral(kerb.inside.sign * (metrics.track / 2 + metrics.kerb / 2))
        }
    }
    private val pitSamples: List<CircuitPoint> by lazy {
        val lane = circuit.pitLane
        val count = max(2, (lane.length / trackStep).toInt() + 1)
        List(count) { lane.at(it.toFloat() / (count - 1)).point }
    }

    fun frame(): CircuitFrame {
        val placed = placeOnTrack(scene.cars.filterNot { it.inPit }) + placeInPit(scene.cars.filter { it.inPit })
        val drawing = placed.sortedWith(compareBy<PlacedCar> { it.car.isYou }.thenByDescending { it.car.position })
        val labels = mutableListOf<PlacedLabel>()
        // Labels keep off the cars and the checkered line.
        val line = circuit.pose(0f).let { CircuitBox.centered(it.x, it.y, metrics.track, metrics.track) }
        val carBoxes = placed.map { it.box.inflate(metrics.carOutline) } + line
        val byPriority = placed.sortedWith(compareByDescending<PlacedCar> { it.car.isYou }.thenBy { it.car.position })
        var pitLabel: PlacedLabel? = null
        // Ghosts queued in the pit lane stand too close for labels that say which is which.
        val crowdedPit = placed.count { it.car.inPit && !it.car.isYou } > 1
        byPriority.forEachIndexed { index, car ->
            if (!(crowdedPit && car.car.inPit && !car.car.isYou)) labelFor(car, placed, labels, carBoxes)?.let { labels += it }
            if (index == 0) {
                pitLabel = scene.pitLabel?.let { text -> pitLabelFor(text, labels, carBoxes) }?.also { labels += it }
            }
        }
        if (byPriority.isEmpty()) pitLabel = scene.pitLabel?.let { pitLabelFor(it, labels, carBoxes) }
        return CircuitFrame(scene, circuit, metrics, drawing, labels.filter { it.car != null }, pitLabel)
    }

    // region Cars

    private fun placeOnTrack(cars: List<SceneCar>): List<PlacedCar> {
        if (cars.isEmpty()) return emptyList()
        val lengths = cars.map { metrics.length(it.isYou) }
        val noses = spread(cars.map { checkNotNull(it.fraction) }, cars.map { it.position }) { ahead, _ ->
            (lengths[ahead] + metrics.carGap) / lap
        }.toMutableList()
        fun centre(index: Int) = circuit.pose(CircuitLayout.wrap(noses[index] - lengths[index] / 2 / lap))
        // In a tight corner two cars a car length apart along the track stand closer than that: the car behind
        // moves back further, and the queue behind it with it.
        val queue = noses.indices.sortedByDescending { noses[it] }
        val nudge = metrics.density / 2 / lap
        for (k in 1 until queue.size) {
            val ahead = queue[k - 1]
            val behind = queue[k]
            noses[behind] = min(noses[behind], noses[ahead] - (lengths[ahead] + metrics.carGap) / lap)
            val least = (lengths[ahead] + lengths[behind]) / 2 + metrics.carGap
            var moves = 0
            while (centre(ahead).point.distanceTo(centre(behind).point) < least && moves++ < MAX_NUDGES) noses[behind] -= nudge
        }
        return cars.mapIndexed { index, car -> PlacedCar(car, centre(index), lengths[index], metrics.width(car.isYou)) }
    }

    private fun placeInPit(cars: List<SceneCar>): List<PlacedCar> {
        if (cars.isEmpty()) return emptyList()
        val lane = circuit.pitLane
        val queue = cars.sortedBy { it.position }
        val lengths = queue.map { metrics.length(it.isYou) }
        val needed = lengths.sum() + metrics.carGap * 2 * queue.size
        val squeeze = if (needed > lane.length) lane.length / needed else 1f
        var front = lane.length - metrics.carGap * squeeze
        return queue.mapIndexed { index, car ->
            val length = lengths[index]
            val centre = front - length / 2 * squeeze
            front -= (length + metrics.carGap * 2) * squeeze
            PlacedCar(car, lane.at((centre / lane.length).coerceIn(0f, 1f)), length, metrics.width(car.isYou))
        }
    }

    // endregion

    // region Labels

    /**
     * The label of [car]: of the spots around the car (every direction, from right beside it out to
     * [CircuitMetrics.labelReach]) that lie inside the picture and keep [CircuitMetrics.labelSpacing] from every label
     * placed before, the one that covers the least of the cars, the track and the pit lane, close to the car and not
     * nearer another car ([ambiguity]). A ghost's label without such a spot, or whose best spot still covers too much ([DROP_SCORE]), is left out. Yours
     * always gets one: should no spot be free (a tiny picture), the least bad one near your car, inside the picture.
     */
    private fun labelFor(car: PlacedCar, field: List<PlacedCar>, placed: List<PlacedLabel>, cars: List<CircuitBox>): PlacedLabel? {
        val others = field.filter { it !== car }.map { it.pose.point }
        val display = metrics.compact
        val size = if (display) metrics.labelText * DISPLAY_SCALE else metrics.labelText
        val width = measure.width(car.car.label, size, display) + metrics.labelPadding * 2
        val height = metrics.labelHeight
        val heading = car.pose.heading
        val alongX = cos(heading)
        val alongY = sin(heading)
        val reach = metrics.labelReach(car.car.isYou)
        var best: CircuitBox? = null
        var bestScore = Float.MAX_VALUE
        var fallback: CircuitBox? = null
        var fallbackScore = Float.MAX_VALUE
        for (step in 0 until DIRECTIONS) {
            val angle = (2 * PI * step / DIRECTIONS).toFloat() + heading
            val ux = cos(angle)
            val uy = sin(angle)
            val labelReach = abs(ux) * width / 2 + abs(uy) * height / 2
            val carReach = abs(ux * alongX + uy * alongY) * car.length / 2 + abs(-ux * alongY + uy * alongX) * car.width / 2
            val near = carReach + metrics.labelGap + labelReach
            var distance = near
            while (true) {
                val box = CircuitBox.centered(car.pose.x + ux * distance, car.pose.y + uy * distance, width, height)
                if (box.distanceTo(car.pose.point) > reach) break
                val score = score(box, cars) + ambiguity(box, car, others) + (distance - near) / metrics.carLength * DISTANCE_COST
                if (isFree(box, placed)) {
                    if (score < bestScore) {
                        bestScore = score
                        best = box
                    }
                } else if (car.car.isYou) {
                    val clamped = box.inside(bounds)
                    val total = score(clamped, cars) + ambiguity(clamped, car, others) + crowding(clamped, placed) +
                        (distance - near) / metrics.carLength * DISTANCE_COST
                    if (total < fallbackScore) {
                        fallbackScore = total
                        fallback = clamped
                    }
                }
                distance += metrics.labelStep
            }
        }
        val box = when {
            best != null && (car.car.isYou || bestScore < DROP_SCORE) -> best
            car.car.isYou -> fallback ?: return null
            else -> return null
        }
        return PlacedLabel(car.car.label, box, car.car, display, size)
    }

    /**
     * The text by the pit lane: the free spot nearest the middle of the pit lane, on a grid over the whole picture. Free
     * means inside the picture, clear of the track with its kerbs, the pit lane, the cars and (by
     * [CircuitMetrics.labelSpacing]) the labels: above the lane in the infield where there is room, else below the start
     * straight or beside the circuit. Where it fits nowhere it tries a step smaller ([PIT_TEXT_SCALES]), and in a picture
     * too small even for that it is left out: it never lies across the track.
     */
    private fun pitLabelFor(text: String, placed: List<PlacedLabel>, cars: List<CircuitBox>): PlacedLabel? {
        for (scale in PIT_TEXT_SCALES) {
            val size = metrics.pitText * scale
            // Plain text without a tag: the box holds just its letters, from the top of a capital to the tail of a "g".
            val width = measure.width(text, size, false)
            val height = size * PIT_TEXT_HEIGHT
            // A coarse grid first, then a finer one for a tight spot.
            for (step in listOf(metrics.labelStep, metrics.labelStep / 2)) {
                pitSpot(width, height, step, placed, cars)?.let { return PlacedLabel(text, it, null, false, size) }
            }
        }
        return null
    }

    /** The free [width] × [height] spot nearest the middle of the pit lane on a grid of [step]; null when none is free. */
    private fun pitSpot(width: Float, height: Float, step: Float, placed: List<PlacedLabel>, cars: List<CircuitBox>): CircuitBox? {
        val columns = ((bounds.width - width) / step).toInt()
        val rows = ((bounds.height - height) / step).toInt()
        if (columns < 0 || rows < 0) return null
        val middle = circuit.pitLane.at(0.5f).point
        val spots = ArrayList<CircuitBox>((columns + 1) * (rows + 1))
        for (column in 0..columns) {
            for (row in 0..rows) {
                val left = bounds.left + column * step
                val top = bounds.top + row * step
                spots += CircuitBox(left, top, left + width, top + height)
            }
        }
        spots.sortBy { it.distanceTo(middle) }
        return spots.firstOrNull { isFree(it, placed) && covers(it, cars) == 0f }
    }

    /** What [box] costs as the label of [car] for every one of the [others] (car middles) it lies nearer to: it would look like theirs. */
    private fun ambiguity(box: CircuitBox, car: PlacedCar, others: List<CircuitPoint>): Float {
        val own = box.distanceTo(car.pose.point)
        return others.count { box.distanceTo(it) + metrics.labelGap < own } * AMBIGUOUS_COST
    }

    /** Whether a label in [box] lies inside the picture and keeps its distance from every one of [labels]. */
    private fun isFree(box: CircuitBox, labels: List<PlacedLabel>): Boolean =
        box.overlap(bounds) >= box.area && labels.none { it.box.inflate(metrics.labelSpacing).intersects(box) }

    /** What [box] costs for the labels it comes too close to (only for your label, when no spot is free). */
    private fun crowding(box: CircuitBox, labels: List<PlacedLabel>): Float {
        val area = max(1f, box.area)
        return labels.sumOf { label ->
            val overlap = box.overlap(label.box.inflate(metrics.labelSpacing))
            (if (overlap > 0f) LABEL_COST * (1f + overlap / area) else 0f).toDouble()
        }.toFloat()
    }

    /** What a label in [box] covers: cars, the track and its kerbs and the pit lane, each with a hair of room (0: nothing). */
    private fun covers(box: CircuitBox, cars: List<CircuitBox>): Float {
        val area = max(1f, box.area)
        var score = 0f
        cars.forEach { score += box.overlap(it) / area * CAR_COST }
        val reach = metrics.track / 2 + metrics.labelGap / 2
        var covered = 0
        trackSamples.forEach { if (box.distanceTo(it) < reach) covered++ }
        val kerbReach = metrics.kerb / 2 + metrics.labelGap / 2
        kerbSamples.forEach { if (box.distanceTo(it) < kerbReach) covered++ }
        score += covered * trackStep / box.width * TRACK_COST
        var pit = 0
        pitSamples.forEach { if (box.distanceTo(it) < metrics.pitWidth / 2 + metrics.labelGap / 2) pit++ }
        score += pit * trackStep / box.width * PIT_COST
        return score
    }

    /** What a label in [box] covers, and how far it sticks out of the picture. */
    private fun score(box: CircuitBox, cars: List<CircuitBox>): Float {
        val area = max(1f, box.area)
        return (area - box.overlap(bounds)) / area * OUT_COST + covers(box, cars)
    }

    // endregion

    companion object {
        private const val DIRECTIONS = 24

        /** At most this many half-dp steps back for a car in a tight corner. */
        private const val MAX_NUDGES = 200
        private const val DISPLAY_SCALE = 1.2f

        /** The height of the letters of the text by the pit lane (capitals and descenders), in its text size. */
        private const val PIT_TEXT_HEIGHT = 0.95f

        /** The sizes the text by the pit lane tries, in [CircuitMetrics.pitText]: a step smaller where it does not fit. */
        private val PIT_TEXT_SCALES = listOf(1f, 0.92f, 0.86f)

        private const val OUT_COST = 1000f
        private const val LABEL_COST = 600f
        private const val CAR_COST = 300f
        private const val TRACK_COST = 40f
        private const val PIT_COST = 30f
        private const val DISTANCE_COST = 4f
        private const val AMBIGUOUS_COST = 50f

        /** A ghost's label that cannot do better than this is left out. */
        const val DROP_SCORE = 120f

        /**
         * Moves cars back along the track until none touches the one ahead. [noses] are the lap fractions of the
         * cars' noses (any value, they wrap), [ranks] their places in the field; [gap] gives the least distance (lap
         * fraction) from the nose of the car ahead back to the nose of the car behind, by index. Returns the new
         * noses, unwrapped: a car pushed back over the line has a value below its old one by a lap.
         *
         * The cars are taken in order down the lap (equal spots: better rank first), starting with the car that has
         * the most free track ahead of it, so a queue never wraps onto its own head.
         */
        internal fun spread(noses: List<Float>, ranks: List<Int>, gap: (ahead: Int, behind: Int) -> Float): List<Float> {
            val count = noses.size
            if (count < 2) return noses
            val wrapped = noses.map { CircuitLayout.wrap(it).let { f -> if (f >= 1f) f - 1f else f } }
            val order = wrapped.indices.sortedWith(compareByDescending<Int> { wrapped[it] }.thenBy { ranks[it] })
            var leader = 0
            var most = -1f
            order.forEachIndexed { k, index ->
                val ahead = if (k == 0) wrapped[order.last()] + 1f else wrapped[order[k - 1]]
                val room = ahead - wrapped[index]
                if (room > most) {
                    most = room
                    leader = k
                }
            }
            val result = wrapped.toMutableList()
            val sequence = List(count) { order[(leader + it) % count] }
            // Cars after the wrap in the sequence lie a lap further back.
            sequence.forEachIndexed { k, index -> if (leader + k >= count) result[index] = wrapped[index] - 1f }
            for (k in 1 until count) {
                val ahead = sequence[k - 1]
                val behind = sequence[k]
                result[behind] = min(result[behind], result[ahead] - gap(ahead, behind))
            }
            return result
        }
    }
}
