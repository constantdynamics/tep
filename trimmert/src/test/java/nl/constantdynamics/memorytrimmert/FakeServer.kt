package nl.constantdynamics.memorytrimmert

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import nl.constantdynamics.tep.sync.Rpc
import nl.constantdynamics.tep.sync.SyncException

/** In-memory stand-in for the appsync RPCs (same contract as the SQL), including making and deleting a space. */
class FakeServer : Rpc("http://fake", "anon") {
    data class Row(val k: String, val updatedAt: String, val blob: String, val rev: Long)
    class Space(val auth: String, val app: String, val rows: HashMap<String, Row> = HashMap())

    val spaces = HashMap<String, Space>()
    var rev = 0L
    val calls = mutableListOf<String>()
    var offline = false
    private var next = 0

    override suspend fun call(fn: String, args: JsonObject): JsonElement {
        calls += fn
        if (offline) throw SyncException(SyncException.Kind.NETWORK, "Geen verbinding")
        if (fn == "appsync_create_space") {
            val id = "0f1e2d3c-4b5a-4987-a6b5-c4d3e2f1%04d".format(next++)
            spaces[id] = Space(args["p_auth"]!!.jsonPrimitive.content, args["p_app"]!!.jsonPrimitive.content)
            return buildJsonObject { put("space", JsonPrimitive(id)) }
        }
        val space = args["p_space"]?.jsonPrimitive?.content
        val auth = args["p_auth"]?.jsonPrimitive?.content
        val s = spaces[space]
        if (s == null || s.auth != auth) throw SyncException(SyncException.Kind.AUTH, "Deze koppeling werkt niet meer")
        return when (fn) {
            "appsync_check" -> buildJsonObject { put("app", JsonPrimitive(s.app)); put("docs", JsonPrimitive(s.rows.size)) }
            "appsync_delete_space" -> {
                spaces.remove(space)
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }
            "appsync_push" -> {
                val results = (args["p_docs"] as JsonArray).map { e ->
                    val o = e as JsonObject
                    val k = o["k"]!!.jsonPrimitive.content
                    val u = o["updated_at"]!!.jsonPrimitive.content
                    val cur = s.rows[k]
                    if (cur != null && cur.updatedAt >= u) "stale" else {
                        s.rows[k] = Row(k, u, o["blob"]!!.jsonPrimitive.content, ++rev)
                        "ok"
                    }
                }
                buildJsonObject { put("results", JsonArray(results.map { JsonPrimitive(it) })); put("rev", JsonPrimitive(rev)) }
            }
            "appsync_pull" -> {
                val since = args["p_since"]!!.jsonPrimitive.long
                val limit = args["p_limit"]!!.jsonPrimitive.long.toInt()
                val page = s.rows.values.filter { it.rev > since }.sortedBy { it.rev }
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
