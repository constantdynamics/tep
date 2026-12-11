package nl.constantdynamics.tep.sync

import kotlinx.coroutines.delay
import nl.constantdynamics.tep.sync.orbit.Cpace
import java.net.URLDecoder

/** What a scanned QR code or typed text means. */
sealed interface Scanned {
    /** appsync link `tep://koppel?v=1&app=…&s=…&m=…` (PROTOCOL.md §5). */
    data class AppLink(val source: SourceId, val space: String, val master: String) : Scanned

    /** Power Booster `tep://koppel?v=1&app=powerbooster&m=…`: a link in the home network, without a server. */
    data class LanLink(val master: String) : Scanned

    /** Orbit pairing code `XXXX-XXXX`, bare or inside Orbit's link `…/orbit/#/koppel?c=…`. */
    data class OrbitCode(val code: String) : Scanned {
        val lookup get() = code.substring(0, 3)
        val prs get() = code.substring(3)
    }

    data class Invalid(val why: String) : Scanned

    companion object {
        private val CODE_RE = Regex("^[A-HJ-NP-Z2-9]{8}$")
        private val STRIP_RE = Regex("[\\s\\-‐-―−]")
        private val SPACE_RE = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

        fun orbitCode(input: String): OrbitCode? {
            if (input.length > 64) return null
            val c = input.uppercase().replace(STRIP_RE, "")
            return if (CODE_RE.matches(c)) OrbitCode(c) else null
        }

        private fun query(q: String): Map<String, String> = q.split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i) to URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }.toMap()

        fun parse(text: String): Scanned {
            val raw = text.trim()
            orbitCode(raw)?.let { return it }
            if (raw.startsWith("tep://koppel?")) {
                val q = query(raw.substringAfter('?'))
                if (q["v"] != "1") return Invalid("Deze QR-code is voor een nieuwere versie van Tep. Werk Tep bij.")
                if (q["app"] == SourceId.POWERBOOSTER.id) {
                    val master = q["m"]?.takeIf { B64u.decode(it, 32) != null } ?: return Invalid("Deze QR-code is beschadigd.")
                    return LanLink(master)
                }
                val source = q["app"]?.let { SourceId.byId(it) }?.takeIf { it.protocol == Protocol.APPSYNC }
                    ?: return Invalid("Deze app kent Tep (nog) niet.")
                val space = q["s"]?.takeIf { SPACE_RE.matches(it) } ?: return Invalid("Deze QR-code is beschadigd.")
                val master = q["m"]?.takeIf { B64u.decode(it, 32) != null } ?: return Invalid("Deze QR-code is beschadigd.")
                return AppLink(source, space, master)
            }
            val hash = raw.indexOf("#")
            if (hash >= 0 && raw.contains("koppel")) {
                val q = query(raw.substring(hash).substringAfter('?', ""))
                q["c"]?.let { orbitCode(it) }?.let { return it }
            }
            return Invalid("Dit is geen koppelcode van Orbit, HabitRacer, Habit Battle, Daily Happy Drawing, Power Booster, Memorytrimmert, Ffeerder of Tep op zak.")
        }
    }
}

class PairException(message: String, val canRetry: Boolean = false) : Exception(message)

/**
 * Orbit pairing as the responder B (orbit/src/sync/pairing/responder.ts): peek → CPace share and ISK → join with
 * tag_b → poll pair_fetch every 1.5 s until A's box arrives → open the box with the ISK.
 */
class OrbitResponder(private val rpc: Rpc, private val pollMs: Long = 1_500, private val clock: () -> Long = System::currentTimeMillis) {
    suspend fun pair(code: Scanned.OrbitCode, onWaiting: (hint: Boolean) -> Unit = {}): Cpace.BoxPayload {
        val peek = rpc.orbitPairPeek(code.lookup)
        if (peek.state != "open") throw PairException("Deze code werkt niet (meer). Vraag in Orbit een nieuwe code.")
        val sid = B64u.decode(peek.nonce, 16) ?: throw PairException("Deze code werkt niet (meer).")
        val ya = B64u.decode(peek.msgA, 32) ?: throw PairException("Deze code werkt niet (meer).")

        val g = Cpace.generator(code.prs.toByteArray(), sid)
        val y = Cpace.sampleScalar()
        val yb = Cpace.scalarMult(y, g)
        val isk = try {
            Cpace.isk(sid, Cpace.scalarMultVfy(y, ya), ya, yb)
        } catch (e: Cpace.InvalidShare) {
            throw PairException("Deze code werkt niet (meer).")
        } finally {
            y.fill(0)
        }
        val tag = Cpace.tagB(sid, isk, yb)
        val msgB = B64u.encode(yb)
        var expiresAt = clock() + (peek.expiresIn ?: 120) * 1000L

        var joined: Rpc.PairState? = null
        for (attempt in 0 until 4) {
            try {
                joined = rpc.orbitPairJoin(code.lookup, peek.nonce!!, msgB, B64u.encode(tag))
                break
            } catch (e: SyncException) {
                if (e.kind != SyncException.Kind.NETWORK && e.kind != SyncException.Kind.RATE || attempt == 3 || clock() >= expiresAt) throw e
                delay(1_000L shl attempt)
            }
        }
        val j = joined!!
        j.expiresIn?.let { expiresAt = clock() + it * 1000L }
        if (j.state == "rejected") throw PairException("Orbit heeft het koppelen geweigerd. Probeer het opnieuw met een nieuwe code.", true)
        if (j.state !in setOf("joined", "delivered", "fetched")) throw PairException("Deze code werkt niet (meer).")

        val joinedAt = clock()
        var failures = 0
        try {
            while (true) {
                val res = try {
                    rpc.orbitPairFetch(code.lookup, msgB).also { failures = 0 }
                } catch (e: SyncException) {
                    if (e.kind != SyncException.Kind.NETWORK && e.kind != SyncException.Kind.RATE) throw e
                    if (clock() >= expiresAt) throw PairException("Geen verbinding. Probeer het opnieuw.", true)
                    failures++
                    delay(minOf(10_000L, 1_000L shl minOf(failures, 4)))
                    continue
                }
                res.expiresIn?.let { expiresAt = clock() + it * 1000L }
                if ((res.state == "fetched" || res.state == "delivered") && res.box != null) {
                    return Cpace.openBox(isk, code.lookup, res.box)
                        ?: throw PairException("Koppelen mislukt: de code klopt niet. Controleer de code en probeer opnieuw.", true)
                }
                if (res.state == "rejected") throw PairException("Orbit heeft het koppelen geweigerd.", true)
                if (res.state != "joined") throw PairException("De code is verlopen. Vraag in Orbit een nieuwe code.", true)
                onWaiting(clock() - joinedAt >= 20_000)
                delay(pollMs)
            }
        } finally {
            isk.fill(0)
        }
    }
}
