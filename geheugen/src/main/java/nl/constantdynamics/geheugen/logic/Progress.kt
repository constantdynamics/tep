package nl.constantdynamics.geheugen.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class Period(val label: String) { DAY("Dag"), WEEK("Week"), MONTH("Maand"), YEAR("Jaar") }

/** Which results the dashboard shows: everything, the phone ("Snel onthouden") or Tep ("Vasthouden"). */
enum class Scope(val label: String, val ctx: Ctx?) {
    ALL("Alles", null), PHONE("Telefoon", Ctx.PHONE), TEP("Tep", Ctx.TEP);

    fun has(c: Ctx) = ctx == null || ctx == c
}

/** One bar or point on the time axis: [from] up to (not including) [to]. */
data class Bucket(val from: LocalDate, val to: LocalDate, val label: String) {
    operator fun contains(d: LocalDate) = !d.isBefore(from) && d.isBefore(to)
}

/** One game over the buckets. */
data class Line(
    val ctx: Ctx,
    val game: Game,
    /** Average level per bucket (null: not played). */
    val values: List<Double?>,
    /** The level now, and the highest answered right. */
    val level: Int,
    val best: Int?,
    /** Where it started: the average of the first [Progress.BASELINE_TRIALS] counted trials. */
    val baseline: Double,
    /** Counted trials in the shown range, and how many were right. */
    val trials: Int,
    val right: Int,
) {
    /** Change from the first to the last played bucket in the range. */
    val change: Double? get() {
        val v = values.filterNotNull()
        return if (v.size >= 2) v.last() - v.first() else null
    }
}

data class Progress(
    val period: Period,
    val scope: Scope,
    val buckets: List<Bucket>,
    /** The memory score per bucket (100 = where you started, +10 per level above it). */
    val score: List<Double?>,
    /** The straight line through the score (least squares), over the played part of the range. */
    val trend: List<Double?>,
    val lines: List<Line>,
    val trials: Int,
    val right: Int,
    /** Tep questions that expired or were skipped, in the range. */
    val missed: Int,
) {
    val latestScore: Double? get() = score.lastOrNull { it != null }

    /** Score change from the first to the last played bucket. */
    val scoreChange: Double? get() {
        val v = score.filterNotNull()
        return if (v.size >= 2) v.last() - v.first() else null
    }

    companion object {
        const val BASELINE_TRIALS = 10

        private val NL = Locale("nl")

        fun buckets(period: Period, today: LocalDate): List<Bucket> = when (period) {
            Period.DAY -> (13 downTo 0).map { i ->
                val d = today.minusDays(i.toLong())
                Bucket(d, d.plusDays(1), d.dayOfWeek.getDisplayName(TextStyle.SHORT, NL).take(2) + " " + d.dayOfMonth)
            }
            Period.WEEK -> {
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                (11 downTo 0).map { i ->
                    val d = monday.minusWeeks(i.toLong())
                    Bucket(d, d.plusWeeks(1), "wk " + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
                }
            }
            Period.MONTH -> {
                val first = today.withDayOfMonth(1)
                (11 downTo 0).map { i ->
                    val d = first.minusMonths(i.toLong())
                    Bucket(d, d.plusMonths(1), d.month.getDisplayName(TextStyle.SHORT, NL).trimEnd('.').take(3))
                }
            }
            Period.YEAR -> {
                val first = today.withDayOfYear(1)
                (4 downTo 0).map { i ->
                    val d = first.minusYears(i.toLong())
                    Bucket(d, d.plusYears(1), d.year.toString())
                }
            }
        }

        fun of(entries: List<Entry>, period: Period, scope: Scope, today: LocalDate): Progress {
            val buckets = buckets(period, today)
            val range = Bucket(buckets.first().from, buckets.last().to, "")
            val counted = entries.filter { it.counts && scope.has(it.ctx) }
            val groups = counted.groupBy { it.ctx to it.r.g }
            val ctxOrder = listOf(Ctx.PHONE, Ctx.TEP)
            val lines = groups.mapNotNull { (key, es) ->
                val game = Game.byId(key.second) ?: return@mapNotNull null
                val baseline = es.take(BASELINE_TRIALS).map { it.r.l }.average()
                val values = buckets.map { b -> es.filter { it.date in b }.takeIf { it.isNotEmpty() }?.map { it.r.l }?.average() }
                val inRange = es.filter { it.date in range }
                Line(
                    key.first, game, values, Records.level(entries, key.first, game), Records.best(entries, key.first, game),
                    baseline, inRange.size, inRange.count { it.r.ok == true },
                )
            }.sortedWith(compareBy({ ctxOrder.indexOf(it.ctx) }, { it.game.ordinal }))

            val score = buckets.indices.map { i ->
                val gains = lines.mapNotNull { l -> l.values[i]?.let { it - l.baseline } }
                if (gains.isEmpty()) null else 100 + 10 * gains.average()
            }
            val inRange = entries.filter { scope.has(it.ctx) && it.date in range }
            return Progress(
                period, scope, buckets, score, trend(score), lines,
                inRange.count { it.counts }, inRange.count { it.r.ok == true }, inRange.count { it.ctx == Ctx.TEP && it.r.ok == null },
            )
        }

        /** Least-squares line through the non-null points, drawn from the first to the last of them. */
        fun trend(values: List<Double?>): List<Double?> {
            val pts = values.mapIndexedNotNull { i, v -> v?.let { i.toDouble() to it } }
            if (pts.size < 2) return values.map { null }
            val mx = pts.map { it.first }.average()
            val my = pts.map { it.second }.average()
            val sxx = pts.sumOf { (x, _) -> (x - mx) * (x - mx) }
            val slope = if (sxx == 0.0) 0.0 else pts.sumOf { (x, y) -> (x - mx) * (y - my) } / sxx
            val first = pts.first().first
            val last = pts.last().first
            return values.indices.map { i -> if (i < first || i > last) null else my + slope * (i - mx) }
        }
    }
}
