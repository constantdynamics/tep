package nl.constantdynamics.tep.rotation

import nl.constantdynamics.tep.sync.SourceId
import kotlin.random.Random

/** Every screen Tep can show. Orbit has four, each showing one thing; the other apps one each. */
enum class Screen(val source: SourceId, val label: String) {
    ORBIT_NOW(SourceId.ORBIT, "Orbit · nu"),
    ORBIT_TASKS(SourceId.ORBIT, "Orbit · taken"),
    ORBIT_AGENDA(SourceId.ORBIT, "Orbit · week"),
    ORBIT_PLAN(SourceId.ORBIT, "Orbit · je dag"),
    RACER(SourceId.HABITRACER, "HabitRacer · circuit"),
    RACER_STOPWATCH(SourceId.HABITRACER, "HabitRacer · stopwatch"),
    BATTLE(SourceId.HABITBATTLE, "Habit Battle"),
    DHD(SourceId.DHD, "Daily Happy Drawing"),
    POWERBOOSTER(SourceId.POWERBOOSTER, "Power Booster"),
}

/**
 * The flow of screens: a weighted random order (an app's weight is split over its enabled screens),
 * never the same screen twice in a row and, when there is a choice, not the same app twice in a row.
 * Keeps a history so swiping back and forth walks the same path.
 */
class Rotation(private val random: Random = Random.Default, private val maxHistory: Int = 50) {
    private val history = ArrayList<Screen>()
    private var index = -1

    val current: Screen? get() = history.getOrNull(index)

    /** Weighted draw from [weights] (screen → weight > 0), avoiding [current]. */
    fun draw(weights: Map<Screen, Double>): Screen? {
        val pool = weights.filterValues { it > 0 }
        if (pool.isEmpty()) return null
        val cur = current
        val noRepeat = pool.filterKeys { it != cur }.ifEmpty { pool }
        val otherApp = noRepeat.filterKeys { cur == null || it.source != cur.source }.ifEmpty { noRepeat }
        val total = otherApp.values.sum()
        var r = random.nextDouble() * total
        for ((s, w) in otherApp) {
            r -= w
            if (r < 0) return s
        }
        return otherApp.keys.last()
    }

    /** Forward: replays history after a swipe back, otherwise draws a new screen. */
    fun next(weights: Map<Screen, Double>): Screen? {
        while (index < history.lastIndex) {
            index++
            if ((weights[history[index]] ?: 0.0) > 0) return history[index]
        }
        val s = draw(weights) ?: return current
        push(s)
        return s
    }

    /** Back one step in history (null when at the start). Skips screens that have since been switched off. */
    fun back(weights: Map<Screen, Double>): Screen? {
        var i = index - 1
        while (i >= 0) {
            if ((weights[history[i]] ?: 0.0) > 0) {
                index = i
                return history[i]
            }
            i--
        }
        return null
    }

    /** Go straight to [s] (a tapped dot or an important moment); the history after the current position is replaced. */
    fun jump(s: Screen): Screen {
        if (current == s) return s
        push(s)
        return s
    }

    private fun push(s: Screen) {
        while (history.lastIndex > index) history.removeAt(history.lastIndex)
        history.add(s)
        index = history.lastIndex
        while (history.size > maxHistory) {
            history.removeAt(0)
            index--
        }
    }

    companion object {
        /**
         * Screen weights from the settings: each app's slider value (0 = off) is shared out over its enabled
         * screens that have something to show.
         */
        fun weights(appWeight: Map<SourceId, Int>, enabled: (Screen) -> Boolean, hasContent: (Screen) -> Boolean): Map<Screen, Double> {
            val out = LinkedHashMap<Screen, Double>()
            for ((source, screens) in Screen.entries.groupBy { it.source }) {
                val w = appWeight[source] ?: 0
                if (w <= 0) continue
                val live = screens.filter { enabled(it) && hasContent(it) }
                for (s in live) out[s] = w.toDouble() / live.size
            }
            return out
        }
    }
}
