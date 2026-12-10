package nl.constantdynamics.geheugen.ui.tablet

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.geheugen.logic.Challenge
import nl.constantdynamics.geheugen.logic.Coach
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Outcome
import nl.constantdynamics.geheugen.logic.Phase
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.geheugen.logic.Trial
import nl.constantdynamics.geheugen.ui.CountdownBar
import nl.constantdynamics.geheugen.ui.Mem
import nl.constantdynamics.geheugen.ui.Pill
import nl.constantdynamics.geheugen.ui.ResponseInput
import nl.constantdynamics.geheugen.ui.Reveal
import nl.constantdynamics.geheugen.ui.StaticStimulus
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The wall clock, ticking every [stepMs] while on screen. */
@Composable
private fun clock(stepMs: Long = 250): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(stepMs)
        }
    }
    return now
}

private fun minutes(n: Int) = if (n == 1) "1 minuut" else "$n minuten"

/** What the challenge asks to keep: "4 cijfers", "6 vakjes". */
private fun what(t: Trial) = t.kind.amount(t.n)

@Composable
private fun Kicker(text: String) {
    Text(text.uppercase(Locale("nl")), color = Mem.Accent, fontSize = 18.sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
}

@Composable
private fun Big(text: String, size: TextUnit = 64.sp) {
    Text(text, color = Mem.Text, fontSize = size, fontFamily = Mem.Font, fontWeight = FontWeight.Medium, lineHeight = size * 1.1f)
}

@Composable
private fun Line(text: String, size: TextUnit = 24.sp, modifier: Modifier = Modifier) {
    Text(text, color = Mem.Dim, fontSize = size, fontFamily = Mem.Font, lineHeight = size * 1.35f, modifier = modifier)
}

/** The left column of both screens: the words; the right side holds the picture or the answer. */
@Composable
private fun TwoSides(left: @Composable () -> Unit, right: @Composable (Dp, Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Mem.Bg).padding(horizontal = 56.dp, vertical = 44.dp)) {
        val leftW = maxWidth * 0.36f
        val rightW = maxWidth - leftW
        val h = maxHeight
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(leftW).fillMaxHeight(), verticalArrangement = Arrangement.Center) { left() }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { right(rightW, h) }
        }
    }
}

/**
 * Tep's "Onthoud dit": the picture with a quiet countdown, then "Houd het vast" for a few seconds before the
 * dashboard moves on. [challenge] null or past: nothing to remember (the dashboard is about to move on).
 */
@Composable
fun RememberScreen(challenge: Challenge?) {
    val now = clock()
    val phase = challenge?.phase(now)
    Crossfade(targetState = phase == Phase.SHOW, animationSpec = tween(700), label = "remember") { showing ->
        when {
            challenge == null -> Box(Modifier.fillMaxSize().background(Mem.Bg))
            showing -> TwoSides(
                left = {
                    Kicker("Onthoud dit")
                    Big(what(challenge.trial).replaceFirstChar { it.uppercase() }, 56.sp)
                    Line(
                        when (challenge.trial.kind) {
                            Game.PATTERN -> "Welke vakjes zijn gekleurd?"
                            Game.CHANGE -> "Hoe ziet elke vorm eruit?"
                            Game.PLACES -> "Welke letter staat waar?"
                            Game.BIND -> "Welke vorm heeft welke kleur?"
                            Game.COLOURS -> "In deze volgorde."
                            else -> "In deze volgorde."
                        },
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Line(
                        "Over ±${minutes(challenge.trial.delayMin)} vraag ik ernaar.",
                        size = 20.sp, modifier = Modifier.padding(top = 28.dp),
                    )
                    val left = (challenge.shownAt + challenge.viewMs - now).coerceAtLeast(0)
                    CountdownBar(left.toFloat() / challenge.viewMs, Modifier.padding(top = 18.dp).width(260.dp))
                },
                right = { w, h ->
                    val grid = min(min(w, h), 480.dp)
                    StaticStimulus(challenge.trial, grid, chip = 92.dp, perLine = 6)
                },
            )
            else -> Box(Modifier.fillMaxSize().background(Mem.Bg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Kicker("Houd het vast")
                    Big("Over ±${minutes(challenge.trial.delayMin)} vraag ik ernaar", 48.sp)
                    val tip = Coach.tepTips[abs(challenge.id.hashCode()) % Coach.tepTips.size]
                    Line(tip, modifier = Modifier.padding(top = 18.dp))
                }
            }
        }
    }
}

/**
 * Tep's "Wat was het?": the answer pad until it is answered, skipped ("Niet gezien") or the time is up; then a few
 * seconds of how it went. [onAnswer] gets null for "Niet gezien".
 */
@Composable
fun AskScreen(challenge: Challenge?, last: Outcome?, onAnswer: (List<String>?) -> Unit) {
    val now = clock(1_000)
    val asking = challenge?.takeIf { it.phase(now) == Phase.ASK }
    when {
        asking != null -> TwoSides(
            left = {
                Kicker("Wat was het?")
                Big(what(asking.trial).replaceFirstChar { it.uppercase() }, 56.sp)
                val ago = ((now - asking.shownAt) / 60_000.0).roundToInt().coerceAtLeast(1)
                Line("Je zag het ±${minutes(ago)} geleden.", modifier = Modifier.padding(top = 10.dp))
                val left = ((asking.expiresAt - now) / 60_000.0).roundToInt().coerceAtLeast(1)
                Line("Nog ${minutes(left)} om te antwoorden.", size = 18.sp, modifier = Modifier.padding(top = 28.dp))
                Pill("Niet gezien", { onAnswer(null) }, size = 20.sp, modifier = Modifier.padding(top = 18.dp))
            },
            right = { w, h ->
                ResponseInput(
                    asking.trial, onSubmit = { onAnswer(it) }, modifier = Modifier.width(min(w, 640.dp)),
                    maxKey = 92.dp, maxGrid = min(h * 0.62f, 440.dp), promptSize = 24.sp,
                )
            },
        )
        last != null -> Verdict(last)
        else -> Box(Modifier.fillMaxSize().background(Mem.Bg))
    }
}

@Composable
private fun Verdict(o: Outcome) {
    val game = o.trial.kind
    TwoSides(
        left = {
            val (icon, tint, word) = when (o.ok) {
                true -> Triple(Icons.Rounded.Check, Mem.Good, "Goed!")
                false -> Triple(Icons.Rounded.Close, Mem.Bad, "Net niet")
                null -> Triple(Icons.Rounded.Remove, Mem.Dim, "Overgeslagen")
            }
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(72.dp))
            Big(word)
            Line(
                when (o.ok) {
                    true -> "Volgende keer: ${TepPlan.describe(game, o.nextLevel)}."
                    false -> "Volgende keer iets makkelijker: ${TepPlan.describe(game, o.nextLevel)}."
                    null -> "Telt niet mee."
                },
                modifier = Modifier.padding(top = 12.dp),
            )
        },
        right = { w, h ->
            if (o.ok != true && o.given.isNotEmpty()) {
                Reveal(o.trial, o.given, grid = min(min(w, h) * 0.8f, 380.dp), chip = 64.dp)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    StaticStimulus(o.trial, min(min(w, h) * 0.8f, 380.dp), chip = 72.dp, perLine = 6)
                    Text(
                        "Zo was het", color = Mem.Dim, fontSize = 18.sp, fontFamily = Mem.Font, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        },
    )
}
