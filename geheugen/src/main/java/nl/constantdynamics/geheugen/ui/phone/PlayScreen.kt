package nl.constantdynamics.geheugen.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.geheugen.logic.Coach
import nl.constantdynamics.geheugen.logic.Ctx
import nl.constantdynamics.geheugen.logic.Game
import nl.constantdynamics.geheugen.logic.Result
import nl.constantdynamics.geheugen.logic.Staircase
import nl.constantdynamics.geheugen.logic.Trial
import nl.constantdynamics.geheugen.logic.Trials
import nl.constantdynamics.geheugen.ui.Mem
import nl.constantdynamics.geheugen.ui.PhonePresentation
import nl.constantdynamics.geheugen.ui.Pill
import nl.constantdynamics.geheugen.ui.ResponseInput
import nl.constantdynamics.geheugen.ui.Reveal
import kotlin.random.Random

const val ROUND = 12

private sealed interface Stage {
    data object Intro : Stage
    data class Show(val trial: Trial) : Stage
    data class Answer(val trial: Trial, val sumErrors: Int) : Stage
    data class Feedback(val trial: Trial, val given: List<String>, val ok: Boolean, val sumErrors: Int) : Stage
    data object Summary : Stage
}

/**
 * A round of [ROUND] trials of one game, at the level the staircase gives: two right in a row is one more, one wrong
 * is one less. Every result is saved right away.
 */
@Composable
fun PlayScreen(game: Game, daily: Boolean, model: PhoneModel, actions: PhoneActions, onClose: () -> Unit, random: Random = remember { Random.Default }) {
    val startState = remember(game) { Staircase.replay(model.entries, Ctx.PHONE, game) }
    var state by remember(game) { mutableStateOf(startState) }
    var stage by remember(game) { mutableStateOf<Stage>(Stage.Intro) }
    var round by remember(game) { mutableIntStateOf(0) }
    val results = remember(game) { mutableStateListOf<Boolean>() }
    var roundStart by remember(game) { mutableIntStateOf(startState.level) }
    val tip = remember(game) { Coach.tip(game, model.rounds) }
    val range = Staircase.range(Ctx.PHONE, game)

    fun nextTrial() {
        stage = if (round >= ROUND) {
            actions.roundDone()
            Stage.Summary
        } else Stage.Show(Trials.phone(game, state.level, random))
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(game.title, onBack = onClose) {
            if (stage !is Stage.Intro && stage !is Stage.Summary) {
                Text("${(round + 1).coerceAtMost(ROUND)} / $ROUND · niveau ${state.level}", color = Mem.Dim, fontSize = 14.sp, fontFamily = Mem.Font)
            }
        }
        if (stage !is Stage.Intro && stage !is Stage.Summary) {
            RoundBar(results, Modifier.padding(horizontal = 20.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            when (val s = stage) {
                Stage.Intro -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (daily) Kicker("Uitdaging van vandaag")
                    Title(game.title, size = 30.sp, modifier = Modifier.padding(top = 6.dp), align = TextAlign.Center)
                    Body(game.how, color = Mem.Text, size = 17.sp, modifier = Modifier.padding(top = 10.dp), align = TextAlign.Center)
                    Body("Niveau ${state.level}: ${game.amount(state.level)}. Twee keer goed is één erbij; fout is één eraf.", modifier = Modifier.padding(top = 10.dp), align = TextAlign.Center)
                    Card(Modifier.padding(top = 22.dp), fill = Mem.Card2) {
                        Kicker("Tip", color = Mem.Accent2)
                        Body(tip, color = Mem.Text, modifier = Modifier.padding(top = 6.dp))
                    }
                    Pill("Start", { roundStart = state.level; nextTrial() }, primary = true, size = 19.sp, modifier = Modifier.padding(top = 28.dp))
                }
                is Stage.Show -> PhonePresentation(s.trial, onDone = { e -> stage = Stage.Answer(s.trial, e) })
                is Stage.Answer -> ResponseInput(s.trial, onSubmit = { given ->
                    val ok = s.trial.correct(given, s.sumErrors)
                    actions.save(listOf(Result(game.id, System.currentTimeMillis(), s.trial.level, ok, s.trial.n, dc = daily)))
                    results += ok
                    state = Staircase.step(state, ok, range)
                    stage = Stage.Feedback(s.trial, given, ok, s.sumErrors)
                })
                is Stage.Feedback -> {
                    LaunchedEffect(s) {
                        delay(if (s.ok) 900 else 3_200)
                        round++
                        nextTrial()
                    }
                    Feedback(s.trial, s.given, s.ok, s.sumErrors) {
                        round++
                        nextTrial()
                    }
                }
                Stage.Summary -> Summary(game, results, roundStart, state.level, again = {
                    results.clear()
                    round = 0
                    roundStart = state.level
                    nextTrial()
                }, close = onClose)
            }
        }
    }
}

@Composable
private fun RoundBar(results: List<Boolean>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(ROUND) { i ->
            val c = when (results.getOrNull(i)) {
                true -> Mem.Good
                false -> Mem.Bad
                null -> Mem.Line
            }
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c))
        }
    }
}

@Composable
private fun Feedback(trial: Trial, given: List<String>, ok: Boolean, sumErrors: Int, onNext: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onNext), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            if (ok) Icons.Rounded.Check else Icons.Rounded.Close, contentDescription = if (ok) "Goed" else "Fout",
            tint = if (ok) Mem.Good else Mem.Bad, modifier = Modifier.size(64.dp),
        )
        Text(if (ok) "Goed!" else "Net niet", color = Mem.Text, fontSize = 26.sp, fontFamily = Mem.Font, fontWeight = FontWeight.Medium)
        if (!ok) {
            if (trial.kind == Game.DISTRACT && sumErrors > 1 && trial.correct(given)) {
                Body("De letters waren goed, maar $sumErrors sommen niet. Antwoord sneller op de sommen.", color = Mem.Text, modifier = Modifier.padding(top = 8.dp), align = TextAlign.Center)
            }
            Reveal(trial, given, Modifier.padding(top = 12.dp))
            Body("Tik om verder te gaan", size = 13.sp, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun Summary(game: Game, results: List<Boolean>, from: Int, to: Int, again: () -> Unit, close: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Kicker("Ronde klaar")
        Text("${results.count { it }} van ${results.size} goed", color = Mem.Text, fontSize = 34.sp, fontFamily = Mem.Font, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Body(
            when {
                to > from -> "Je ging van niveau $from naar $to. Volgende keer begin je op $to."
                to < from -> "Je zakte van niveau $from naar $to. Dat hoort erbij: zo blijf je op je grens oefenen."
                else -> "Je bleef op niveau $to: precies op je grens. Daar word je beter van."
            },
            color = Mem.Text, size = 17.sp, modifier = Modifier.padding(top = 10.dp), align = TextAlign.Center,
        )
        Card(Modifier.padding(top = 20.dp), fill = Mem.Card2) {
            Kicker("Probeer volgende keer", color = Mem.Accent2)
            Body(Coach.tip(game, results.size + to), color = Mem.Text, modifier = Modifier.padding(top = 6.dp))
        }
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Pill("Klaar", close)
            Pill("Nog een ronde", again, primary = true)
        }
        Spacer(Modifier.height(20.dp))
    }
}
