package nl.constantdynamics.tep.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * The live signal of appsync (PROTOCOL.md §4.4): after every push that changes a space, the server broadcasts
 * `{rev}` on a Supabase Realtime channel whose name only paired devices can work out. Tep listens and pulls that
 * space right away, so a check-in on the phone shows within seconds instead of at the next round.
 *
 * The signal is a courtesy: no content travels with it, a missed one only delays an update until the next pull,
 * and while the socket is down [connected] is false so the caller can pull more often.
 */
class LiveSignal(
    private val scope: CoroutineScope,
    /** The channel topics to join, each with the source it belongs to. Read again on every (re)connect. */
    private val topics: () -> Map<String, SourceId>,
    /** Called on the socket thread when a space changed; [rev] is the space's new revision. */
    private val onChanged: (SourceId, Long) -> Unit,
    private val baseUrl: String = Rpc.SUPABASE_URL,
    private val anonKey: String = Rpc.SUPABASE_ANON_KEY,
) {
    companion object {
        private const val HEARTBEAT_MS = 25_000L
        private val BACKOFF_MS = longArrayOf(1_000, 2_000, 5_000, 10_000, 30_000, 60_000)

        /** "as-" + the first 32 hex characters of sha256(sha256(utf8(auth)) || "tep-live"). */
        fun topic(auth: String): String {
            val inner = MessageDigest.getInstance("SHA-256").digest(auth.toByteArray(Charsets.UTF_8))
            val outer = MessageDigest.getInstance("SHA-256").digest(inner + "tep-live".toByteArray(Charsets.UTF_8))
            return "as-" + outer.joinToString("") { "%02x".format(it) }.take(32)
        }

        /** The source and new revision in one incoming Phoenix message, or null when it is not a change signal. */
        fun parse(text: String, joined: Map<String, SourceId>): Pair<SourceId, Long>? {
            val o = try {
                Json.parseToJsonElement(text).jsonObject
            } catch (e: Exception) {
                return null
            }
            if (o.str("event") != "broadcast") return null
            val source = joined[o.str("topic")?.removePrefix("realtime:")] ?: return null
            val payload = o["payload"] as? JsonObject ?: return null
            if (payload.str("event") != "changed") return null
            val rev = (payload["payload"] as? JsonObject)?.get("rev")?.jsonPrimitive?.longOrNull ?: return null
            return source to rev
        }

        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private var job: Job? = null
    @Volatile private var socket: WebSocket? = null
    @Volatile private var joined: Map<String, SourceId> = emptyMap()
    private var ref = 0

    /** Connects and keeps the connection alive (with backoff) until [stop]. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var attempt = 0
            while (isActive) {
                val want = topics()
                if (want.isEmpty()) {
                    _connected.value = false
                    delay(30_000)
                    continue
                }
                val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
                val ws = open(want, onOpen = { attempt = 0 }, onClosed = { closed.complete(Unit) })
                socket = ws
                // Heartbeats until the socket closes.
                val beat = launch {
                    while (isActive) {
                        delay(HEARTBEAT_MS)
                        ws.send(message("phoenix", "heartbeat", JsonObject(emptyMap())))
                    }
                }
                closed.await()
                beat.cancel()
                socket = null
                _connected.value = false
                delay(BACKOFF_MS[minOf(attempt, BACKOFF_MS.size - 1)])
                attempt++
            }
        }
    }

    /** Leaves and joins again, for when the paired apps changed. */
    fun refresh() {
        socket?.close(1000, "refresh")
    }

    fun stop() {
        job?.cancel()
        job = null
        socket?.close(1000, "stop")
        socket = null
        _connected.value = false
    }

    private fun open(want: Map<String, SourceId>, onOpen: () -> Unit, onClosed: () -> Unit): WebSocket {
        val url = baseUrl.replaceFirst("https://", "wss://") + "/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        return client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            private var pending = mutableMapOf<String, String>()

            override fun onOpen(webSocket: WebSocket, response: Response) {
                pending = mutableMapOf()
                for (t in want.keys) {
                    val r = nextRef()
                    pending[r] = t
                    webSocket.send(join(t, r))
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = try {
                    Json.parseToJsonElement(text).jsonObject
                } catch (e: Exception) {
                    return
                }
                if (o.str("event") == "phx_reply") {
                    val t = pending.remove(o.str("ref") ?: "") ?: return
                    val ok = (o["payload"] as? JsonObject)?.str("status") == "ok"
                    if (ok) {
                        joined = joined + (t to want.getValue(t))
                        if (joined.keys.containsAll(want.keys)) {
                            onOpen()
                            _connected.value = true
                        }
                    } else {
                        // The server refused the channel (for example: public channels switched off). Fall back.
                        webSocket.close(1000, "join refused")
                    }
                    return
                }
                parse(text, joined)?.let { (s, rev) -> onChanged(s, rev) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                joined = emptyMap()
                onClosed()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                joined = emptyMap()
                onClosed()
            }
        })
    }

    @Synchronized
    private fun nextRef(): String = (++ref).toString()

    private fun join(topic: String, r: String): String = Json.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("topic", "realtime:$topic")
        put("event", "phx_join")
        putJsonObject("payload") {
            putJsonObject("config") {
                putJsonObject("broadcast") { put("ack", false); put("self", false) }
                putJsonObject("presence") { put("key", "") }
                put("private", false)
            }
            put("access_token", anonKey)
        }
        put("ref", r)
        put("join_ref", r)
    })

    private fun message(topic: String, event: String, payload: JsonObject): String =
        Json.encodeToString(JsonObject.serializer(), buildJsonObject {
            put("topic", topic)
            put("event", event)
            put("payload", payload)
            put("ref", nextRef())
        })
}
