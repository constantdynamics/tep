package nl.constantdynamics.tep.data

import kotlinx.serialization.Serializable
import nl.constantdynamics.tep.domain.parseHm
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceId
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.LocalDateTime

@Serializable
data class TepSettings(
    /** Seconds per screen. */
    val intervalSec: Int = 180,
    /** How often each app comes by, 0 (never) … 5 (often), keyed by [Screen.weightKey]; a missing key uses [DEFAULT_WEIGHTS]. */
    val appWeight: Map<String, Int> = DEFAULT_WEIGHTS,
    /** Screens switched off ([Screen.name]). */
    val screensOff: Set<String> = emptySet(),
    /** Apps whose important moments may jump to the front ([SourceId.id]). */
    val momentsOn: Set<String> = setOf("orbit", "habitbattle", "powerbooster"),
    /** Seconds of the crossfade. */
    val fadeSec: Float = 2.5f,

    // ---- screen times ----
    val scheduleOn: Boolean = true,
    val onTime: String = "09:00",
    val offTime: String = "17:00",
    val weekendOff: Boolean = true,
    /** Turn the screen on by itself at [onTime]. */
    val autoWake: Boolean = true,
    /** Pause / holiday: dark until this epoch ms (0 = no pause, Long.MAX_VALUE = until switched back on). */
    val pausedUntil: Long = 0,
    /** Let Tep lock the tablet outside screen times (needs device-admin permission). */
    val lockWhenOff: Boolean = false,

    // ---- screen care ----
    /** Window brightness 0.02 … 1. */
    val brightness: Float = 0.35f,
    val pixelShift: Boolean = true,

    // ---- battery ----
    val batteryThreshold: Int = 20,

    // ---- Memorytrimmert ----
    /** Challenges per day ("Onthoud dit", a few minutes later "Wat was het?"), spread over the screen time; 0 = none. */
    val memoryPerDay: Int = 8,

    // ---- other ----
    /** SHA-256 hex of the settings PIN; null = no PIN. */
    val pinHash: String? = null,
    val demo: Boolean = false,
) {
    fun weight(s: SourceId) = weight(s.id)
    fun weight(key: String) = (appWeight[key] ?: DEFAULT_WEIGHTS[key] ?: 0).coerceIn(0, 5)

    /** Settings saved by an older Tep: apps it did not know yet get their default weight and moments setting. */
    fun withNewApps(): TepSettings {
        val missing = DEFAULT_WEIGHTS.keys - appWeight.keys
        if (missing.isEmpty()) return this
        return copy(
            appWeight = appWeight + DEFAULT_WEIGHTS.filterKeys { it in missing },
            momentsOn = momentsOn + missing.filter { it in NEW_MOMENTS },
        )
    }
    fun screenOn(s: Screen) = s.name !in screensOff
    fun momentsFor(s: SourceId) = s.id in momentsOn

    fun withWeight(s: SourceId, w: Int) = withWeight(s.id, w)
    fun withWeight(key: String, w: Int) = copy(appWeight = appWeight + (key to w.coerceIn(0, 5)))
    fun withScreen(s: Screen, on: Boolean) = copy(screensOff = if (on) screensOff - s.name else screensOff + s.name)
    fun withMoments(s: SourceId, on: Boolean) = copy(momentsOn = if (on) momentsOn + s.id else momentsOn - s.id)

    val onMin get() = parseHm(onTime) ?: 9 * 60
    val offMin get() = parseHm(offTime) ?: 17 * 60

    fun paused(nowMs: Long) = pausedUntil > nowMs

    /** True when the dashboard should be awake at [t] according to the schedule and pause. */
    fun awakeAt(t: LocalDateTime, nowMs: Long): Boolean {
        if (paused(nowMs)) return false
        if (!scheduleOn) return true
        if (weekendOff && (t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY)) return false
        val m = t.hour * 60 + t.minute
        return if (onMin <= offMin) m in onMin until offMin else m >= onMin || m < offMin
    }

    /** The next moment the screen should come on (for the wake alarm), searching up to 15 days ahead. */
    fun nextWake(from: LocalDateTime, nowMs: Long): LocalDateTime? {
        if (!scheduleOn) return null
        val pauseEnd = if (pausedUntil == Long.MAX_VALUE) return null else pausedUntil
        for (day in 0L..15L) {
            val d = from.toLocalDate().plusDays(day)
            val at = d.atStartOfDay().plusMinutes(onMin.toLong())
            if (!at.isAfter(from)) continue
            if (weekendOff && (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY)) continue
            val atMs = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (atMs < pauseEnd) continue
            return at
        }
        return null
    }

    companion object {
        val DEFAULT_WEIGHTS = mapOf(
            "orbit" to 3, "habitracer" to 2, "habitbattle" to 2, "dailyhappydrawing" to 2, "wisdom" to 2, "photos" to 2,
            "powerbooster" to 3, "tijdlijn" to 2,
        )
        private val NEW_MOMENTS = setOf("powerbooster")

        fun hashPin(pin: String): String =
            MessageDigest.getInstance("SHA-256").digest("tep-pin:$pin".toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
