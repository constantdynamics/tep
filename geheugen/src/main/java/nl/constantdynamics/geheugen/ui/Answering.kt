package nl.constantdynamics.geheugen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.geheugen.logic.Answer
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Trial
import nl.constantdynamics.geheugen.logic.Trials

/** A key of a pad: the token it gives, its label, and for colours the colour. */
data class PadKey(val token: String, val label: String, val colour: Color? = null)

fun padKeys(game: Game): List<PadKey> {
    val digits = (1..9).map { PadKey(it.toString(), it.toString()) }
    val letters = Trials.LETTERS.map { PadKey(it.toString(), it.toString()) }
    return when (game) {
        Game.DIGITS, Game.DIGITS_BACK -> digits
        Game.LETTERS, Game.DISTRACT -> letters
        Game.SORT -> digits + letters
        else -> Mem.Colours.indices.map { PadKey(it.toString(), Mem.ColourNames[it], Mem.colour(it)) }
    }
}

private fun padColumns(game: Game) = when (game) {
    Game.DIGITS, Game.DIGITS_BACK -> 3
    Game.LETTERS, Game.DISTRACT -> 4
    Game.SORT -> 7
    else -> 3
}

/** What to do, above the answer. */
fun prompt(t: Trial, probe: Int = 0): String = when (t.kind) {
    Game.DIGITS -> "Tik de cijfers in, in dezelfde volgorde"
    Game.DIGITS_BACK -> "Achterstevoren: begin bij het laatste cijfer"
    Game.LETTERS, Game.DISTRACT -> "Tik de letters in, in dezelfde volgorde"
    Game.SORT -> "Eerst de cijfers van klein naar groot, dan de letters op alfabet"
    Game.COLOURS -> "Tik de kleuren aan, in dezelfde volgorde"
    Game.BLOCKS -> "Tik de vakjes aan, in dezelfde volgorde"
    Game.PATTERN -> "Tik de ${t.n} vakjes aan die oplichtten"
    Game.CHANGE -> "Eén vorm is veranderd. Welke?"
    Game.PLACES -> t.probes.getOrNull(probe)?.let { "Waar stond de ${t.items[it].letter}?" } ?: ""
    Game.BIND -> "Welke kleur had deze vorm?"
}

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = false, size: TextUnit = 17.sp) {
    val bg = when {
        !enabled -> Mem.Key.copy(alpha = 0.5f)
        primary -> Mem.Accent
        else -> Mem.Key
    }
    val fg = when {
        !enabled -> Mem.Faint
        primary -> Color(0xFF071210)
        else -> Mem.Text
    }
    Box(
        modifier.clip(RoundedCornerShape(50)).background(bg).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = size, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
    }
}

/** A pad of keys in [columns] columns, each key at most [maxKey] wide. */
@Composable
fun KeyPad(keys: List<PadKey>, columns: Int, width: Dp, maxKey: Dp, onKey: (PadKey) -> Unit) {
    val gap = 8.dp
    val key = min((width - gap * (columns - 1)) / columns, maxKey)
    val colour = keys.any { it.colour != null }
    Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
        keys.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { k ->
                    Column(
                        Modifier.width(key).clip(RoundedCornerShape(14.dp)).background(Mem.Key).clickable { onKey(k) }
                            .padding(vertical = if (colour) 8.dp else 0.dp)
                            .semantics { contentDescription = k.label },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (k.colour != null) {
                            Box(Modifier.size(key * 0.46f).clip(CircleShape).background(k.colour))
                            Text(k.label, color = Mem.Dim, fontSize = 13.sp, fontFamily = Mem.Font, modifier = Modifier.padding(top = 4.dp))
                        } else {
                            Box(Modifier.height(key * 0.78f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(k.label, color = Mem.Text, fontSize = (key.value * 0.4f).coerceIn(16f, 34f).sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The places of the answer so far: filled chips and empty slots. */
@Composable
fun AnswerSlots(game: Game, given: List<String>, total: Int, size: Dp) {
    val perLine = 8
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        (0 until total).chunked(perLine).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { i ->
                    val t = given.getOrNull(i)
                    if (t != null) TokenChip(t, game, size)
                    else Box(Modifier.size(size).border(2.dp, Mem.Line, RoundedCornerShape(size * 0.22f)))
                }
            }
        }
    }
}

/**
 * Answering a trial, the same for every game on the phone and on Tep: a pad or the grid, with the answer so far.
 * [onSubmit] gets the answer as tokens (see [Trial.answer]). Fits in the width it gets; [maxKey] caps the key size.
 */
@Composable
fun ResponseInput(trial: Trial, onSubmit: (List<String>) -> Unit, modifier: Modifier = Modifier, maxKey: Dp = 84.dp, maxGrid: Dp = 360.dp, promptSize: TextUnit = 18.sp) {
    val given = remember(trial) { mutableStateListOf<String>() }
    var probe by remember(trial) { mutableStateOf(0) }
    var sent by remember(trial) { mutableStateOf(false) }
    fun submit() {
        if (!sent) {
            sent = true
            onSubmit(given.toList())
        }
    }
    // A sequence or probes complete: check it a moment later, so the last tap shows first.
    val autoDone = trial.kind.answer != Answer.CELLS && given.size >= trial.answerSize && trial.answerSize > 0
    LaunchedEffect(autoDone) {
        if (autoDone) {
            delay(350)
            submit()
        }
    }
    BoxWithConstraints(modifier) {
        val w = maxWidth
        val grid = min(w, maxGrid)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                prompt(trial, probe), color = Mem.Text, fontSize = promptSize, fontFamily = Mem.Font, textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            when (trial.kind) {
                Game.BLOCKS -> CellGrid(trial.side, grid, { i ->
                    val at = given.indexOf(i.toString())
                    if (at >= 0) CellLook(fill = Mem.Accent.copy(alpha = 0.85f), text = "${at + 1}", textColour = Color(0xFF071210)) else CellLook()
                }, onTap = { i -> if (!sent && i.toString() !in given && given.size < trial.answerSize) given += i.toString() })
                Game.PATTERN -> {
                    CellGrid(trial.side, grid, { i ->
                        if (i.toString() in given) CellLook(fill = Mem.Accent.copy(alpha = 0.85f)) else CellLook()
                    }, onTap = { i ->
                        if (!sent) {
                            val s = i.toString()
                            if (s in given) given.remove(s) else if (given.size < trial.n) given += s
                        }
                    })
                }
                Game.CHANGE -> CellGrid(trial.side, grid, itemsLook(trial.testItems), onTap = { i ->
                    val idx = trial.testItems.indexOfFirst { it.cell == i }
                    if (idx >= 0 && !sent && given.isEmpty()) given += idx.toString()
                })
                Game.PLACES -> {
                    val letter = trial.probes.getOrNull(probe)?.let { trial.items[it].letter }
                    if (letter != null) {
                        TokenChip(letter, Game.LETTERS, 56.dp, fill = Mem.Accent2.copy(alpha = 0.35f))
                        Spacer(Modifier.height(12.dp))
                    }
                    CellGrid(trial.side, grid, { i ->
                        val at = given.indexOf(i.toString())
                        if (at >= 0) CellLook(fill = Mem.Card2, text = trial.items[trial.probes[at]].letter, textColour = Mem.Dim) else CellLook()
                    }, onTap = { i ->
                        if (!sent && i.toString() !in given && probe < trial.probes.size) {
                            given += i.toString()
                            if (probe < trial.probes.size - 1) probe++
                        }
                    })
                }
                Game.BIND -> {
                    val asked = trial.probes.getOrNull(probe)
                    CellGrid(trial.side, min(grid, 300.dp), { i ->
                        val item = trial.items.firstOrNull { it.cell == i } ?: return@CellGrid CellLook()
                        val idx = trial.items.indexOf(item)
                        val done = trial.probes.indexOf(idx).let { it in 0 until given.size }
                        CellLook(
                            item = item,
                            itemColour = if (done) Mem.colour(given[trial.probes.indexOf(idx)].toInt()) else Mem.Neutral,
                            ring = if (idx == asked && !done) Mem.Accent else null,
                        )
                    })
                    Spacer(Modifier.height(14.dp))
                    KeyPad(padKeys(Game.COLOURS), 6, w, maxKey * 0.8f) { k ->
                        if (!sent && probe < trial.probes.size && given.size == probe) {
                            given += k.token
                            if (probe < trial.probes.size - 1) probe++
                        }
                    }
                }
                else -> {
                    AnswerSlots(trial.kind, given, trial.answerSize, if (trial.answerSize > 8) 34.dp else 40.dp)
                    Spacer(Modifier.height(16.dp))
                    KeyPad(padKeys(trial.kind), padColumns(trial.kind), w, maxKey) { k ->
                        if (!sent && given.size < trial.answerSize) given += k.token
                    }
                }
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val canUndo = given.isNotEmpty() && !sent && trial.kind != Game.CHANGE
                // One tap answers "Wat is er veranderd?": nothing to undo.
                if (trial.kind != Game.CHANGE) Pill("Wis", {
                    if (canUndo) {
                        given.removeAt(given.lastIndex)
                        if (trial.kind == Game.PLACES || trial.kind == Game.BIND) probe = given.size
                    }
                }, enabled = canUndo)
                if (trial.kind == Game.PATTERN) Pill("Klaar", { submit() }, enabled = given.size == trial.n && !sent, primary = true)
            }
        }
    }
}

/** After an answer: what you gave next to what was right. */
@Composable
fun Reveal(trial: Trial, given: List<String>, modifier: Modifier = Modifier, grid: Dp = 260.dp, chip: Dp = 40.dp) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when (trial.kind.answer) {
            Answer.SEQUENCE -> if (trial.kind == Game.BLOCKS) {
                CellGrid(trial.side, grid, { i ->
                    val at = trial.answer.indexOf(i.toString())
                    val yours = given.indexOf(i.toString())
                    when {
                        at >= 0 -> CellLook(fill = if (yours == at) Mem.Good.copy(alpha = 0.8f) else Mem.Accent.copy(alpha = 0.5f), text = "${at + 1}", textColour = Color(0xFF071210))
                        yours >= 0 -> CellLook(ring = Mem.Bad)
                        else -> CellLook()
                    }
                })
            } else {
                Label("Goed was")
                TokenRow(trial.answer, trial.kind, chip)
                if (given.isNotEmpty()) {
                    Label("Jij")
                    TokenRow(given, trial.kind, chip) { i -> Mem.Key to (if (trial.answer.getOrNull(i) == given[i]) Mem.Good else Mem.Bad) }
                }
            }
            Answer.CELLS -> CellGrid(trial.side, grid, { i ->
                val s = i.toString()
                when {
                    s in trial.answer && s in given -> CellLook(fill = Mem.Good.copy(alpha = 0.8f))
                    s in trial.answer -> CellLook(fill = Mem.Accent.copy(alpha = 0.45f))
                    s in given -> CellLook(ring = Mem.Bad)
                    else -> CellLook()
                }
            })
            Answer.CHANGED -> {
                Label("Zo was het eerst")
                val picked = given.firstOrNull()?.toIntOrNull()
                CellGrid(trial.side, grid, itemsLook(trial.items) { i ->
                    val idx = trial.items.indexOfFirst { it.cell == i }
                    CellLook(ring = when {
                        idx == trial.changed -> Mem.Good
                        idx == picked -> Mem.Bad
                        else -> null
                    })
                })
            }
            Answer.PLACES -> CellGrid(trial.side, grid, { i ->
                val item = trial.items.firstOrNull { it.cell == i }
                val yours = given.indexOf(i.toString()).takeIf { it >= 0 }?.let { trial.items[trial.probes[it]] }
                when {
                    item != null -> CellLook(item = item, itemColour = if (yours == item) Mem.Good else Mem.Text, ring = if (yours == item) Mem.Good else null)
                    yours != null -> CellLook(ring = Mem.Bad, text = yours.letter, textColour = Mem.Bad)
                    else -> CellLook()
                }
            })
            Answer.COLOURS_OF -> CellGrid(trial.side, grid, itemsLook(trial.items) { i ->
                val idx = trial.items.indexOfFirst { it.cell == i }
                val p = trial.probes.indexOf(idx)
                CellLook(ring = if (p >= 0) (if (given.getOrNull(p) == trial.answer[p]) Mem.Good else Mem.Bad) else null)
            })
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Mem.Dim, fontSize = 14.sp, fontFamily = Mem.Font, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
}
