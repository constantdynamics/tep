package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.tep.sync.SourceDocs
import java.time.LocalDate
import kotlin.math.abs

/** Read model of HabitRacer, computed from the synced entries with the same rules as its HabitRepository. */
object Racer {
    enum class Trophy(val days: Int, val emoji: String, val label: String) {
        BRONZE(3, "🥉", "brons"), SILVER(7, "🥈", "zilver"), GOLD(14, "🥇", "goud"), DIAMOND(30, "💎", "diamant");

        companion object {
            fun of(streak: Int) = entries.sortedByDescending { it.days }.firstOrNull { streak >= it.days }
            fun next(streak: Int) = entries.sortedBy { it.days }.firstOrNull { streak < it.days }
        }
    }

    data class Race(
        val position: Int,
        val total: Int,
        val nextTarget: Double?,
        val distanceToNext: Double?,
        val personalBest: Boolean,
        /** The field as RaceVisualization draws it: best first, at most 10. */
        val field: List<Double> = emptyList(),
        /** Per field entry: is it a personal record (gold border)? */
        val records: List<Boolean> = emptyList(),
        /** "Est. N days to next position", from the last three entries. */
        val estDays: Int? = null,
    )

    /** One row of the app's "Recent History": newest first. */
    data class Past(val date: LocalDate, val value: Double?, val record: Boolean)

    /** A completed entry with a value, as the race uses it. */
    data class Run(val id: String, val date: LocalDate, val value: Double)

    data class Habit(
        val id: String,
        val name: String,
        val icon: String,
        val quantified: Boolean,
        val unit: String?,
        val targetValue: Double?,
        val maximize: Boolean,
        val doneToday: Boolean,
        val todayValue: Double?,
        val lastValue: Double?,
        val currentStreak: Int,
        val longestStreak: Int,
        val race: Race?,
        /** The last 14 days, oldest first: true when completed. */
        val recent: List<Boolean>,
        /** The last 7 entries, newest first (HabitDetailViewModel: entries.take(7)). */
        val history: List<Past> = emptyList(),
    ) {
        val trophy get() = Trophy.of(currentStreak)
        val nextTrophy get() = Trophy.next(currentStreak)
    }

    private data class Entry(val id: String, val date: LocalDate, val completed: Boolean, val value: Double?, val timestamp: Long)

    fun habits(docs: SourceDocs, today: LocalDate): List<Habit> {
        val entries = docs.coll("entries").values.filter { it.isLive() }.mapNotNull { e ->
            val hid = e.s("habitId") ?: return@mapNotNull null
            val date = parseDate(e.s("date")) ?: return@mapNotNull null
            hid to Entry(e.s("id")!!, date, e.b("completed") == true, e.d("quantityValue"), e.l("timestamp") ?: 0)
        }.groupBy({ it.first }, { it.second })

        return docs.coll("habits").values
            .filter { it.isLive() && it.b("isArchived") != true }
            .sortedByDescending { it.l("createdAt") ?: 0 } // HabitDao: ORDER BY createdAt DESC
            .map { h -> build(h, entries[h.s("id")] ?: emptyList(), today) }
    }

    private fun build(h: JsonObject, all: List<Entry>, today: LocalDate): Habit {
        val completedDays = all.filter { it.completed }.map { it.date }.toSortedSet()
        val todayEntry = all.filter { it.date == today }.maxByOrNull { it.timestamp }
        val quantified = h.s("type") == "QUANTIFIABLE"
        val maximize = h.s("direction") != "MINIMIZE"
        val withValue = all.filter { it.completed && it.value != null }
        val latest = withValue.maxWithOrNull(compareBy<Entry> { it.date }.thenBy { it.timestamp })
        // The app races today's value; before today's check-in Tep shows the race of the latest value.
        val current = todayEntry?.takeIf { it.completed && it.value != null } ?: latest
        val best = all.mapNotNull { it.value }.maxOrNull()
        return Habit(
            id = h.s("id")!!,
            name = h.s("name") ?: "",
            icon = h.s("icon") ?: "",
            quantified = quantified,
            unit = h.s("unit"),
            targetValue = h.d("targetValue"),
            maximize = maximize,
            doneToday = todayEntry?.completed == true,
            todayValue = todayEntry?.value,
            lastValue = latest?.value,
            currentStreak = currentStreak(completedDays, today),
            longestStreak = longestStreak(completedDays),
            race = if (quantified && current != null) race(withValue.map { Run(it.id, it.date, it.value!!) }, current.value!!, maximize) else null,
            recent = (13 downTo 0).map { completedDays.contains(today.minusDays(it.toLong())) },
            history = all.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.timestamp }).take(7)
                .map { Past(it.date, it.value, it.value != null && it.value == best) },
        )
    }

    /** Consecutive completed days ending today, or yesterday when today is still open. */
    fun currentStreak(days: Set<LocalDate>, today: LocalDate): Int {
        var d = if (days.contains(today)) today else today.minusDays(1)
        var n = 0
        while (days.contains(d)) {
            n++
            d = d.minusDays(1)
        }
        return n
    }

    fun longestStreak(days: Set<LocalDate>): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in days.sorted()) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /**
     * HabitRepository.calculateRacePosition, step by step: the field is the best 75 % plus the most recent 25 % of
     * all entries with a value (today's own entry included), at most 10; [current] is ranked against it.
     */
    fun race(all: List<Run>, current: Double, maximize: Boolean): Race {
        if (all.isEmpty()) return Race(1, 1, null, null, false)
        val byPerf: Comparator<Run> = if (maximize) compareByDescending { it.value } else compareBy { it.value }
        val best = all.sortedWith(byPerf).take(maxOf(1, (all.size * 0.75).toInt()))
        val recent = all.sortedByDescending { it.date }.take(maxOf(1, (all.size * 0.25).toInt()))
        val field = (best + recent).distinctBy { it.id }.take(10).sortedWith(byPerf)
        val position = field.count { if (maximize) it.value > current else it.value < current } + 1
        val next = if (position > 1) field.getOrNull(position - 2)?.value else null
        val distance = next?.let { abs(it - current) }
        val est = if (distance != null && all.size >= 3) {
            val improvements = all.sortedByDescending { it.date }.take(3)
                .zipWithNext { newer, older -> if (maximize) newer.value - older.value else older.value - newer.value }
                .filter { it > 0 }
            val avg = if (improvements.isEmpty()) 0.0 else improvements.average()
            if (avg > 0) (distance / avg).toInt().coerceIn(1, 365) else null
        } else null
        // markPersonalRecords: the highest value in the field, whatever the direction (as in the app).
        val top = field.maxOf { it.value }
        return Race(position, field.size + 1, next, distance, position == 1, field.map { it.value }, field.map { it.value == top }, est)
    }
}
