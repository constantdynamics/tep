package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate

/** Tolerant readers for documents written by other apps: a wrong type reads as null, never throws. */
fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
fun JsonObject.l(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
fun JsonObject.d(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
fun JsonObject.b(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
fun JsonObject.a(k: String): JsonArray? = this[k] as? JsonArray
fun JsonObject.isLive(): Boolean = this["deletedAt"].let { it == null || it is JsonNull }

fun JsonElement.asObj(): JsonObject? = this as? JsonObject

fun parseDate(s: String?): LocalDate? = try {
    if (s != null && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(s)) LocalDate.parse(s) else null
} catch (e: Exception) {
    null
}


private val ID_ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz"

/** Orbit-style id: prefix + 12 random base-36 characters. */
fun newId(prefix: String): String {
    val r = java.security.SecureRandom()
    return prefix + "-" + (1..12).map { ID_ALPHABET[r.nextInt(36)] }.joinToString("")
}
/** "HH:MM" → minutes of the day, null when malformed. */
fun parseHm(s: String?): Int? {
    val m = Regex("""^(\d{1,2}):(\d{2})$""").find(s ?: return null) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    return if (h in 0..23 && min in 0..59) h * 60 + min else null
}

fun hm(min: Int): String = "%02d:%02d".format((min / 60) % 24, min % 60)
