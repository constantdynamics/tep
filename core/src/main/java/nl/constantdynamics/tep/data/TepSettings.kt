package nl.constantdynamics.tep.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
    /** Apps whose important moments may jump to the front ([SourceId.id]); HabitRacer's since Tep 1.11.0 (an overtake). */
    val momentsOn: Set<String> = setOf("orbit", "habitracer", "habitbattle", "powerbooster"),
    /**
     * Apps whose moments switch these settings have met ([SourceId.id]). A moment Tep got later than the app itself
     * (HabitRacer's overtake, Tep 1.11.0) is switched on once for settings that did not know it yet ([withNewApps]);
     * after that the choice stays. Absent in the settings of an older Tep, which read as none known ([fromStored],
     * `TepSpace.settings`); new settings know them all.
     */
    val momentsKnown: Set<String> = LATER_MOMENTS,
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

    /**
     * Settings saved by an older Tep: apps it did not know yet get their default weight and moments setting, and a
     * moment it did not offer yet for an app it knew ([LATER_MOMENTS]) is switched on once.
     */
    fun withNewApps(): TepSettings {
        val missing = DEFAULT_WEIGHTS.keys - appWeight.keys
        val laterMoments = LATER_MOMENTS - momentsKnown
        if (missing.isEmpty() && laterMoments.isEmpty()) return this
        return copy(
            appWeight = appWeight + DEFAULT_WEIGHTS.filterKeys { it in missing },
            momentsOn = momentsOn + missing.filter { it in NEW_MOMENTS } + laterMoments,
            momentsKnown = momentsKnown + LATER_MOMENTS,
        )
    }
    fun screenOn(s: Screen) = s.name !in screensOff
    fun momentsFor(s: SourceId) = s.id in momentsOn

    fun withWeight(s: SourceId, w: Int) = withWeight(s.id, w)
    fun withWeight(key: String, w: Int) = copy(appWeight = appWeight + (key to w.coerceIn(0, 5)))
    fun withScreen(s: Screen, on: Boolean) = copy(screensOff = if (on) screensOff - s.name else screensOff + s.name)
    fun withMoments(s: SourceId, on: Boolean) =
        copy(momentsOn = if (on) momentsOn + s.id else momentsOn - s.id, momentsKnown = momentsKnown + s.id)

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
            "powerbooster" to 3, "tijdlijn" to 2, "ffeerder" to 2,
        )
        private val NEW_MOMENTS = setOf("powerbooster")

        /** Moments Tep got after the app itself: HabitRacer's overtake (Tep 1.11.0). */
        private val LATER_MOMENTS = setOf("habitracer")

        /** The key of [momentsKnown] in the JSON of the settings. */
        const val MOMENTS_KNOWN = "momentsKnown"

        private val stored = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /**
         * Settings read back from their JSON [o] and brought up to date ([withNewApps]); null when they do not read.
         * JSON without [MOMENTS_KNOWN] was written by a Tep before 1.11.0: it knew none of the later moments.
         */
        fun fromStored(o: JsonObject): TepSettings? = try {
            stored.decodeFromJsonElement(serializer(), olderMomentsUnknown(o)).withNewApps()
        } catch (e: Exception) {
            null
        }

        /** [o] with an empty [MOMENTS_KNOWN] when it has none (settings of a Tep before 1.11.0). */
        fun olderMomentsUnknown(o: JsonObject): JsonObject =
            if (MOMENTS_KNOWN in o) o else JsonObject(o + (MOMENTS_KNOWN to JsonArray(emptyList())))

        fun hashPin(pin: String): String =
            MessageDigest.getInstance("SHA-256").digest("tep-pin:$pin".toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
