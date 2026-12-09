package nl.constantdynamics.geschiedenis.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import nl.constantdynamics.geschiedenis.logic.Zoom
import kotlin.math.exp
import kotlin.math.ln

/**
 * Where the timeline looks: the year in the middle and the zoom in years per dp (the web app's ViewState, with a
 * continuous zoom), plus how far the lanes are scrolled down. Animations and flings stop as soon as you touch it.
 */
@Stable
class TimelineState(center: Double = 1000.0, yearsPerDp: Double = 2.0) {
    var center by mutableDoubleStateOf(Zoom.clampCenter(center))
        private set
    var yearsPerDp by mutableDoubleStateOf(Zoom.clamp(yearsPerDp))
        private set

    /** Pixels the lanes are scrolled down. */
    var scrollY by mutableFloatStateOf(0f)
        private set

    /** The width of the timeline in dp, once it is laid out. */
    var widthDp by mutableFloatStateOf(0f)
        internal set

    /** Set while drawing: how far the lanes can scroll, and the room there is for them. */
    internal var maxScroll = 0f
    internal var lanesHeightPx = 0f

    /** An event whose lane should be scrolled into view (after a jump). */
    internal var reveal by mutableStateOf<String?>(null)

    private val mutex = MutatorMutex()

    val fromYear: Double get() = center - widthDp / 2 * yearsPerDp
    val toYear: Double get() = center + widthDp / 2 * yearsPerDp

    fun snapTo(center: Double, yearsPerDp: Double = this.yearsPerDp) {
        this.yearsPerDp = Zoom.clamp(yearsPerDp)
        this.center = Zoom.clampCenter(center)
    }

    fun panBy(dp: Float) {
        center = Zoom.clampCenter(center - dp * yearsPerDp)
    }

    /** Zoom in by [factor] (> 1) or out (< 1), keeping the year under [anchorDp] (from the left edge) in place. */
    fun zoomBy(factor: Float, anchorDp: Float) {
        val fromMid = anchorDp - widthDp / 2
        val year = center + fromMid * yearsPerDp
        val ypp = Zoom.clamp(yearsPerDp / factor)
        yearsPerDp = ypp
        center = Zoom.clampCenter(year - fromMid * ypp)
    }

    fun scrollBy(px: Float) {
        scrollY = (scrollY + px).coerceIn(0f, maxScroll.coerceAtLeast(0f))
    }

    internal fun scrollTo(px: Float) {
        scrollY = px.coerceIn(0f, maxScroll.coerceAtLeast(0f))
    }

    /** Glide to [center] at [yearsPerDp]: the year linearly, the zoom on a log scale. */
    suspend fun animateTo(center: Double, yearsPerDp: Double = this.yearsPerDp, durationMs: Int = 700) = mutex.mutate {
        val c0 = this.center
        val z0 = ln(this.yearsPerDp)
        val c1 = Zoom.clampCenter(center)
        val z1 = ln(Zoom.clamp(yearsPerDp))
        animate(0f, 1f, animationSpec = tween(durationMs, easing = FastOutSlowInEasing)) { p, _ ->
            this.center = c0 + (c1 - c0) * p
            this.yearsPerDp = exp(z0 + (z1 - z0) * p)
        }
    }

    /** Fit [from] … [to] in the width. */
    suspend fun animateFit(from: Double, to: Double, durationMs: Int = 700) {
        if (widthDp <= 0f) return snapTo((from + to) / 2, Zoom.fit(from, to, 360.0))
        animateTo((from + to) / 2, Zoom.fit(from, to, widthDp.toDouble()), durationMs)
    }

    /** The + and − buttons: twice as close or twice as far, around the middle. */
    suspend fun zoomStep(factor: Double) = animateTo(center, yearsPerDp / factor, 350)

    /**
     * Glide to an event (the web app's handleNavigateToEvent): at least as close as [maxYearsPerDp] (the web app
     * zooms in to "50 jaar"), but wide enough for the whole event; then scroll its lane into view.
     */
    suspend fun goTo(eventId: String, start: Int, end: Int, maxYearsPerDp: Double? = null) {
        val mid = (start + end) / 2.0
        var ypp = yearsPerDp
        if (maxYearsPerDp != null) ypp = minOf(ypp, maxYearsPerDp)
        if (widthDp > 0 && (end - start) / ypp > widthDp * 0.8) ypp = Zoom.fit(start.toDouble(), end.toDouble(), widthDp.toDouble())
        animateTo(mid, ypp)
        reveal = eventId
    }

    internal suspend fun fling(velocityPx: Offset, density: Float) = mutex.mutate {
        val anim = Animatable(Offset.Zero, Offset.VectorConverter)
        var last = Offset.Zero
        anim.animateDecay(velocityPx, exponentialDecay(frictionMultiplier = 1.4f)) {
            val d = value - last
            last = value
            panBy(d.x / density)
            scrollBy(-d.y)
        }
    }

    internal suspend fun animateScroll(target: Float) = mutex.mutate {
        val from = scrollY
        animate(from, target.coerceIn(0f, maxScroll.coerceAtLeast(0f)), animationSpec = tween(400)) { v, _ -> scrollY = v }
    }

    /** Stop an animation or fling (a finger came down). */
    suspend fun stop() = mutex.mutate(MutatePriority.UserInput) {}
}
