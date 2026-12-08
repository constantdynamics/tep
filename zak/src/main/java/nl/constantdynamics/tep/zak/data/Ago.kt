package nl.constantdynamics.tep.zak.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Short Dutch times: "zojuist", "5 min geleden", "om 14:05", "gisteren om 14:05", "3 december om 14:05". */
object Ago {
    private val NL = Locale("nl")

    fun text(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (at <= 0) return "nog nooit"
        val d = now - at
        if (d < 90_000) return "zojuist"
        if (d < 60 * 60_000) return "${d / 60_000} min geleden"
        val t = Instant.ofEpochMilli(at).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val hm = "%02d:%02d".format(t.hour, t.minute)
        return when (t.toLocalDate()) {
            today -> "om $hm"
            today.minusDays(1) -> "gisteren om $hm"
            else -> t.format(DateTimeFormatter.ofPattern("d MMMM", NL)) + " om $hm"
        }
    }
}
