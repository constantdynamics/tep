package nl.constantdynamics.tep.zak.data

import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.sync.SourceDocs

/**
 * Waiting for the tablet's screenshot after a SHOT command: the tablet answers with a `shots` doc under the
 * command's id. The live signal usually brings it within seconds; without it the phone pulls more often.
 */
object ShotWait {
    const val TIMEOUT_MS = 60_000L
    /** After this long the phone says it is taking a while. */
    const val SLOW_MS = 15_000L

    sealed interface Phase {
        /** [progress] runs 0..1 towards the timeout. */
        data class Waiting(val progress: Float, val slow: Boolean) : Phase
        data class Ready(val shot: TepSpace.Shot) : Phase
        data object TimedOut : Phase
    }

    fun phase(docs: SourceDocs, commandId: String, startedAt: Long, now: Long, hasFile: (String) -> Boolean): Phase {
        val shot = TepSpace.shots(docs).firstOrNull { it.id == commandId }
        if (shot != null && hasFile(shot.id)) return Phase.Ready(shot)
        val waited = (now - startedAt).coerceAtLeast(0)
        if (waited >= TIMEOUT_MS) return Phase.TimedOut
        return Phase.Waiting((waited.toFloat() / TIMEOUT_MS).coerceIn(0f, 1f), waited >= SLOW_MS)
    }

    /** How long to wait before pulling again: the live signal does the work when it is connected. */
    fun pollDelay(liveConnected: Boolean): Long = if (liveConnected) 8_000L else 2_500L
}
