package nl.constantdynamics.tep.data

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.constantdynamics.tep.feedback.Composite
import nl.constantdynamics.tep.feedback.FeedbackClient
import nl.constantdynamics.tep.feedback.FeedbackException
import nl.constantdynamics.tep.feedback.Mark
import nl.constantdynamics.tep.feedback.Marks
import nl.constantdynamics.tep.feedback.SendState
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.Protocol
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.sync.SpaceKeys

/**
 * "Stuur naar Claude" from the tablet (PROTOCOL.md §8): the circles go into the feedback inbox with the credentials
 * of Tep's own space, then the Claude routine set in Tep op zak is woken. When only waking failed, a second tap
 * wakes it again without sending the picture twice.
 */
class TabletFeedback(private val store: TepStore, private val client: FeedbackClient = FeedbackClient()) {
    private var sent: Triple<List<Mark>, FeedbackClient.Sent, String>? = null

    /** Why sending is not possible yet, or null. */
    fun blocked(): String? = when {
        !store.state.value.paired(SourceId.TEP) -> "Koppel eerst Tep op zak (tandwiel → Koppelen). Daar stel je ook de Claude-koppeling in."
        store.host.routine() == null -> "Stel in Tep op zak de Claude-koppeling in; daarna kun je hier versturen."
        else -> null
    }

    suspend fun send(base: Bitmap, marks: List<Mark>, screen: Screen?): SendState {
        val link = store.state.value.links[SourceId.TEP] ?: return SendState.Failed(blocked() ?: "Niet gekoppeld")
        val routine = store.host.routine() ?: return SendState.Failed(blocked() ?: "Geen Claude-koppeling")
        return try {
            val again = sent?.takeIf { it.first == marks }
            val (item, text) = if (again != null) again.second to again.third else {
                val composite = withContext(Dispatchers.Default) { Composite.render(base, marks) }
                val jpeg = withContext(Dispatchers.Default) { Composite.jpeg(composite) }
                val auth = SpaceKeys.derive(Protocol.APPSYNC, link.master).auth
                val json = Marks.json(marks, composite.width, composite.height, screen?.name)
                val s = client.submit(link.space, auth, "tablet", screen?.name, jpeg, json)
                val t = Marks.fireText(s.id, s.token, "tablet", screen?.label, marks)
                sent = Triple(marks, s, t)
                s to t
            }
            client.fire(routine, text)
            sent = null
            SendState.Sent
        } catch (e: FeedbackException) {
            SendState.Failed(e.message ?: "Versturen mislukt")
        }
    }
}
