package nl.constantdynamics.tep.sync.lan

/**
 * Tep's side of one request from Power Booster (docs/PROTOCOL.md §9): check the room and the sequence number,
 * open the request, and answer with what was tapped here and not yet confirmed by the phone.
 */
object PbExchange {
    /** What the store keeps after a good request. */
    data class Update(val seq: Long, val day: TabletDay?, val acked: List<String>)

    data class Result(val code: Int, val body: String, val update: Update? = null)

    fun handle(body: String, master: String?, lastSeq: Long, outbox: List<TabletAction>, tepVersion: String): Result {
        val env = runCatching { WireJson.decodeFromString(Envelope.serializer(), body) }.getOrNull() ?: return error(400, "bad")
        val keys = master?.let { runCatching { PbLan.keys(it) }.getOrNull() }
        if (keys == null || env.room != keys.room) return error(404, "unknown-room")
        val plain = env.blob?.let { PbLan.open(keys, "req", env.seq, it) } ?: return error(400, "bad")
        // Only after the seal checks out: a stranger cannot learn or move the counter.
        if (env.seq <= lastSeq) return Result(409, json(Envelope(error = "replay", last = lastSeq)))
        val req = runCatching { WireJson.decodeFromString(SyncRequest.serializer(), plain) }.getOrNull() ?: return error(400, "bad")
        val acked = req.acked.toSet()
        val send = outbox.filter { it.id !in acked }.sortedBy { it.at }
        val res = WireJson.encodeToString(SyncResponse.serializer(), SyncResponse(send, tepVersion))
        return Result(200, json(Envelope(blob = PbLan.seal(keys, "res", env.seq, res))), Update(env.seq, req.day, req.acked))
    }

    private fun error(code: Int, what: String) = Result(code, json(Envelope(error = what)))
    private fun json(e: Envelope) = WireJson.encodeToString(Envelope.serializer(), e)
}
