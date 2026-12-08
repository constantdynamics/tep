// Copied from HabitRacer 2.5 (branch ccr-0384ca4d-uixvkw) so Tep draws the same circuit; keep in step with the app.
package nl.constantdynamics.tep.racer


/** How much the circuit picture says. */
enum class CircuitStyle {
    /** Names on the cars ("Gisteren", "Beste week · R5"): the Circuit tab and the notification picture. */
    FULL,

    /** Short labels on the cars ("Jij", "P1") and a slightly wider track: the strip on Vandaag and the widget. */
    COMPACT;

    companion object {
        /** Below this height (dp) a picture is [COMPACT]. */
        const val COMPACT_BELOW_HEIGHT_DP = 150f

        /** Below this width (dp) a picture is [COMPACT]. */
        const val COMPACT_BELOW_WIDTH_DP = 280f

        /** [COMPACT] for a picture lower than 150 dp or narrower than 280 dp, else [FULL]. */
        fun forSize(widthDp: Float, heightDp: Float): CircuitStyle =
            if (heightDp < COMPACT_BELOW_HEIGHT_DP || widthDp < COMPACT_BELOW_WIDTH_DP) COMPACT else FULL
    }
}

/** A sector of today's lap on the track: from lap fraction [from] to [to], painted in [color] once done. */
data class SceneSector(val from: Float, val to: Float, val color: SectorColor) {
    val done: Boolean get() = color != SectorColor.NONE
}

/**
 * A car as the picture shows it.
 *
 * @property fraction where its nose is on the lap (0 the checkered line, 1 a whole lap: back on the line); null
 *   while it stands in the pit lane.
 */
data class SceneCar(
    val kind: CircuitCarKind,
    val relation: CircuitRelation,
    val position: Int,
    val label: String,
    val fraction: Float?,
) {
    val isYou: Boolean get() = kind == CircuitCarKind.YOU
    val inPit: Boolean get() = fraction == null
}

/**
 * What the circuit picture shows of a [CircuitView], free of pixels: the sectors of today's lap as lap fractions,
 * every car with its label and its place on the lap, and the text by the pit lane.
 *
 * @property cars best first, as in the view.
 * @property pitLabel "Nog niet gestart" or "Rustdag" ([CircuitTexts.pitLabel]); null once you are on track.
 */
data class CircuitScene(
    val sectors: List<SceneSector>,
    val cars: List<SceneCar>,
    val pitLabel: String?,
    val style: CircuitStyle,
) {
    /** The sector boundaries after the line: one mark between every two sectors. */
    val sectorMarks: List<Float> get() = sectors.drop(1).map { it.from }

    companion object {
        /**
         * The scene of [view]. A car of the day view stands at its sectors over the number of sectors of today's
         * lap; a car of the week view at the part of its current lap it has driven (a whole number of laps puts it
         * on the line). A car without progress stands in the pit lane, and so does every car on a day without lap
         * habits. A ghost that is not ahead of you (level with you as the standings write it, one decimal) but a hair
         * further stands no further than you, so the picture keeps you in front as the standings do.
         *
         * [youProgress] puts your car somewhere else than [view] says, in the same unit as its progress (sectors or
         * laps): the frames of your car gliding to its new place. Nothing else changes: the sectors, the other cars
         * and every label stay those of [view], only the text by the pit lane goes while your car is out of it.
         */
        fun of(view: CircuitView, style: CircuitStyle, youProgress: Double? = null): CircuitScene {
            val count = view.sectors.size
            val sectors = view.sectors.mapIndexed { index, sector ->
                SceneSector(index.toFloat() / count, (index + 1).toFloat() / count, if (sector.done) sector.color.orGreen() else SectorColor.NONE)
            }
            val you = view.you.progress
            val cars = view.cars.map { car ->
                val drawn = when {
                    car.isYou -> if (youProgress != null) car.copy(progress = youProgress) else car
                    car.relation != CircuitRelation.AHEAD && car.progress > you -> car.copy(progress = you)
                    else -> car
                }
                SceneCar(
                    kind = car.kind,
                    relation = car.relation,
                    position = car.position,
                    label = CircuitTexts.carLabel(car, view, short = style == CircuitStyle.COMPACT),
                    fraction = fractionOf(drawn, view),
                )
            }
            val outOfPit = youProgress != null && cars.first { it.isYou }.fraction != null
            val pitLabel = CircuitTexts.pitLabel(view).takeUnless { outOfPit && it == CircuitTexts.NOT_STARTED }
            return CircuitScene(sectors, cars, pitLabel, style)
        }

        /** The car's nose on the lap, 0..1, or null in the pit lane. */
        internal fun fractionOf(car: CircuitCar, view: CircuitView): Float? {
            if (car.inPit || !car.progress.isFinite()) return null
            return when (view.unit) {
                CircuitUnit.SECTOR -> if (view.sectors.isEmpty()) null else (car.progress / view.sectors.size).coerceIn(0.0, 1.0).toFloat()
                CircuitUnit.LAP -> (car.progress - (CircuitTexts.lapOf(car.progress) - 1)).coerceIn(0.0, 1.0).toFloat()
            }
        }

        /** A done sector always has a colour; should one come without, it shows as a plain good sector. */
        private fun SectorColor.orGreen(): SectorColor = if (this == SectorColor.NONE) SectorColor.GREEN else this
    }
}
