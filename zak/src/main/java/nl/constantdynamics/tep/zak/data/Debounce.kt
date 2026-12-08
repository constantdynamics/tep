package nl.constantdynamics.tep.zak.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs [action] once, [delayMs] after the last [poke]: a slider dragged across ten values gives one write, not ten.
 */
class Debounce(private val scope: CoroutineScope, private val delayMs: Long, private val action: suspend () -> Unit) {
    private var job: Job? = null

    val pending: Boolean
        @Synchronized get() = job?.isActive == true

    @Synchronized
    fun poke() {
        job?.cancel()
        var me: Job? = null
        me = scope.launch(start = CoroutineStart.LAZY) {
            delay(delayMs)
            synchronized(this@Debounce) { if (job === me) job = null }
            action()
        }
        job = me
        me.start()
    }

    /** Runs a pending action now (for example when leaving the screen); nothing happens when none is pending. */
    @Synchronized
    fun flush() {
        if (job?.isActive != true) return
        job?.cancel()
        job = null
        scope.launch { action() }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
    }
}
