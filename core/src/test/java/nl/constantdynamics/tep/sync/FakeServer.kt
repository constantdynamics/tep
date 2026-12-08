package nl.constantdynamics.tep.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** In-memory stand-in for the appsync / orbit2 document RPCs (same contract as the SQL). */
class FakeServer : Rpc("http://fake", "anon") {
    data class Row(val k: String, val updatedAt: String, val blob: String, val rev: Long)

    val spaces = HashMap<String, Pair<String, HashMap<String, Row>>>() // space → (auth, rows)
    var rev = 0L
    var calls = mutableListOf<String>()
    var app: String? = null
    var extra: (String, JsonObject) -> JsonElement? = { _, _ -> null }

    fun create(space: String, auth: String) {
        spaces[space] = auth to HashMap()
    }

    override suspend fun call(fn: String, args: JsonObject): JsonElement {
        calls += fn
        extra(fn, args)?.let { return it }
        val space = args["p_space"]?.jsonPrimitive?.content
        val auth = args["p_auth"]?.jsonPrimitive?.content
        val s = spaces[space]
        if (s == null || s.first != auth) throw SyncException(SyncException.Kind.AUTH, "auth")
        val rows = s.second
        return when (fn.substringAfter('_')) {
            "check" -> buildJsonObject { app?.let { put("app", JsonPrimitive(it)) } }
            "push" -> {
                val results = (args["p_docs"] as JsonArray).map { e ->
                    val o = e as JsonObject
                    val k = o["k"]!!.jsonPrimitive.content
                    val u = o["updated_at"]!!.jsonPrimitive.content
                    val cur = rows[k]
                    if (cur != null && cur.updatedAt >= u) "stale" else {
                        rows[k] = Row(k, u, o["blob"]!!.jsonPrimitive.content, ++rev)
                        "ok"
                    }
                }
                buildJsonObject { put("results", JsonArray(results.map { JsonPrimitive(it) })) }
            }
            "pull" -> {
                val since = args["p_since"]!!.jsonPrimitive.long
                val limit = args["p_limit"]!!.jsonPrimitive.long.toInt()
                val page = rows.values.filter { it.rev > since }.sortedBy { it.rev }
                val take = page.take(limit)
                buildJsonObject {
                    put("docs", buildJsonArray {
                        take.forEach { r ->
                            add(buildJsonObject {
                                put("k", JsonPrimitive(r.k)); put("updated_at", JsonPrimitive(r.updatedAt))
                                put("blob", JsonPrimitive(r.blob)); put("rev", JsonPrimitive(r.rev))
                            })
                        }
                    })
                    put("rev", JsonPrimitive(take.lastOrNull()?.rev ?: since))
                    put("more", JsonPrimitive(page.size > limit))
                }
            }
            else -> error("unknown $fn")
        }
    }
}
