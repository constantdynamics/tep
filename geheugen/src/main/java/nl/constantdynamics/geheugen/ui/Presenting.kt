package nl.constantdynamics.geheugen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Sum
import nl.constantdynamics.geheugen.logic.Trial

/** Timings on the phone, from the classic tasks: about one item a second. */
object Timing {
    const val ITEM_ON = 800L
    const val ITEM_OFF = 200L
    const val BLOCK_ON = 700L
    const val BLOCK_OFF = 300L
    const val SUM_MAX = 4_000L
    const val READY = 700L
    const val BLANK = 900L

    /** How long a picture of shapes or letters is shown. */
    fun arrayMs(t: Trial): Long = when (t.kind) {
        Game.CHANGE -> 500L + 150L * t.n
        else -> 500L + 800L * t.n
    }
}

private sealed interface Frame {
    data object Ready : Frame
    data object Blank : Frame
    data class Token(val i: Int) : Frame
    data class Cell(val i: Int) : Frame
    data object Array : Frame
    data class Ask(val sum: Sum) : Frame
}

/**
 * The phone's presentation of a trial: items one after the other (or the picture for a moment), then [onDone] with
 * the number of sums answered wrong or too late ("Met afleiding").
 */
@Composable
fun PhonePresentation(trial: Trial, onDone: (sumErrors: Int) -> Unit, modifier: Modifier = Modifier) {
    var frame by remember(trial) { mutableStateOf<Frame>(Frame.Ready) }
    var answer by remember(trial) { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var shown by remember(trial) { mutableIntStateOf(0) }
    LaunchedEffect(trial) {
        delay(Timing.READY)
        var errors = 0
        when (trial.kind) {
            Game.BLOCKS -> trial.seq.forEach {
                frame = Frame.Cell(it.toInt())
                delay(Timing.BLOCK_ON)
                frame = Frame.Blank
                delay(Timing.BLOCK_OFF)
            }
            Game.CHANGE, Game.PLACES, Game.BIND, Game.PATTERN -> {
                frame = Frame.Array
                delay(Timing.arrayMs(trial))
                frame = Frame.Blank
                delay(Timing.BLANK)
            }
            else -> trial.seq.forEachIndexed { i, _ ->
                frame = Frame.Token(i)
                shown = i + 1
                delay(Timing.ITEM_ON)
                frame = Frame.Blank
                delay(Timing.ITEM_OFF)
                trial.sums.getOrNull(i)?.let { s ->
                    val d = CompletableDeferred<Boolean>()
                    answer = d
                    frame = Frame.Ask(s)
                    val said = withTimeoutOrNull(Timing.SUM_MAX) { d.await() }
                    if (said != s.right) errors++
                    answer = null
                    frame = Frame.Blank
                    delay(Timing.ITEM_OFF)
                }
            }
        }
        onDone(errors)
    }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val grid = min(maxWidth, 360.dp)
        when (val f = frame) {
            Frame.Ready -> Text("Let op…", color = Mem.Dim, fontSize = 22.sp, fontFamily = Mem.Font)
            Frame.Blank -> if (trial.kind == Game.BLOCKS) CellGrid(trial.side, grid, { CellLook() }) else Box(Modifier.size(1.dp))
            is Frame.Token -> {
                val t = trial.seq[f.i]
                if (trial.kind == Game.COLOURS) TokenChip(t, trial.kind, 140.dp, fill = Mem.Card)
                else Text(t, color = Mem.Text, fontSize = 112.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
            }
            is Frame.Cell -> CellGrid(trial.side, grid, { i -> if (i == f.i) CellLook(fill = Mem.Accent) else CellLook() })
            Frame.Array -> StaticStimulus(trial, grid, 56.dp)
            is Frame.Ask -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(f.sum.text, color = Mem.Text, fontSize = 48.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
                Text("Klopt dit?", color = Mem.Dim, fontSize = 18.sp, fontFamily = Mem.Font, modifier = Modifier.padding(vertical = 18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Pill("Nee", { answer?.complete(false) }, size = 22.sp)
                    Pill("Ja", { answer?.complete(true) }, size = 22.sp)
                }
            }
        }
    }
}

/** A trial shown all at once: Tep's "Onthoud dit", and the pictures of the array games on the phone. */
@Composable
fun StaticStimulus(trial: Trial, grid: Dp, chip: Dp, perLine: Int = 8) {
    when (trial.kind) {
        Game.PATTERN -> CellGrid(trial.side, grid, { i -> if (i in trial.cells) CellLook(fill = Mem.Accent) else CellLook() })
        Game.BLOCKS -> CellGrid(trial.side, grid, { i ->
            val at = trial.seq.indexOf(i.toString())
            if (at >= 0) CellLook(fill = Mem.Accent, text = "${at + 1}", textColour = Mem.Bg) else CellLook()
        })
        Game.CHANGE, Game.PLACES, Game.BIND -> CellGrid(trial.side, grid, itemsLook(trial.items))
        else -> TokenRow(trial.seq, trial.kind, chip, perLine)
    }
}

/** A round countdown in [fraction] (1 → 0), the quiet clock of "Onthoud dit". */
@Composable
fun CountdownBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Mem.Line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Mem.Accent))
    }
}

/** Fills the screen with the app's background. */
@Composable
fun MemBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Mem.Bg)) { content() }
}
