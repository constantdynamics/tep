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

    data class Race(val position: Int, val total: Int, val nextTarget: Double?, val distanceToNext: Double?, val personalBest: Boolean)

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
            .sortedBy { it.l("createdAt") ?: 0 }
            .map { h -> build(h, entries[h.s("id")] ?: emptyList(), today) }
    }

    private fun build(h: JsonObject, all: List<Entry>, today: LocalDate): Habit {
        val completedDays = all.filter { it.completed }.map { it.date }.toSortedSet()
        val todayEntry = all.filter { it.date == today }.maxByOrNull { it.timestamp }
        val quantified = h.s("type") == "QUANTIFIABLE"
        val maximize = h.s("direction") != "MINIMIZE"
        val withValue = all.filter { it.completed && it.value != null }
        val latest = withValue.maxWithOrNull(compareBy<Entry> { it.date }.thenBy { it.timestamp })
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
            race = if (quantified && latest != null) raceOf(withValue.filter { it.id != latest.id }, latest.value!!, maximize) else null,
            recent = (13 downTo 0).map { completedDays.contains(today.minusDays(it.toLong())) },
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

    /** HabitRepository.calculateRacePosition: the best 75 % plus the most recent 25 % (max 10) are the field. */
    fun race(others: List<Pair<LocalDate, Double>>, current: Double, maximize: Boolean): Race? {
        if (others.isEmpty()) return Race(1, 1, null, null, true)
        val byPerf = if (maximize) others.sortedByDescending { it.second } else others.sortedBy { it.second }
        val best = byPerf.take(maxOf(1, (others.size * 0.75).toInt()))
        val recent = others.sortedByDescending { it.first }.take(maxOf(1, (others.size * 0.25).toInt()))
        val field = (best + recent).distinct().take(10).let { f -> if (maximize) f.sortedByDescending { it.second } else f.sortedBy { it.second } }
        val ahead = field.count { if (maximize) it.second > current else it.second < current }
        val position = ahead + 1
        val next = if (position > 1) field.getOrNull(position - 2)?.second else null
        return Race(position, field.size + 1, next, next?.let { abs(it - current) }, position == 1)
    }

    private fun raceOf(others: List<Entry>, current: Double, maximize: Boolean) =
        race(others.map { it.date to it.value!! }, current, maximize)
}
