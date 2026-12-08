package nl.constantdynamics.tep.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.tep.sync.SourceDocs

fun j(x: Any?): JsonElement = when (x) {
    null -> JsonNull
    is JsonElement -> x
    is String -> JsonPrimitive(x)
    is Number -> JsonPrimitive(x)
    is Boolean -> JsonPrimitive(x)
    is List<*> -> JsonArray(x.map { j(it) })
    is Map<*, *> -> JsonObject(x.entries.associate { it.key.toString() to j(it.value) })
    else -> error("unsupported $x")
}

fun doc(id: String, vararg f: Pair<String, Any?>): JsonObject =
    JsonObject(mapOf("id" to j(id), "updatedAt" to j("2026-12-01T08:00:00.000Z"), "deletedAt" to JsonNull) + f.associate { it.first to j(it.second) })

fun docs(vararg colls: Pair<String, List<JsonObject>>) =
    SourceDocs(colls.associate { (c, l) -> c to l.associateBy { (it["id"] as JsonPrimitive).content } })
