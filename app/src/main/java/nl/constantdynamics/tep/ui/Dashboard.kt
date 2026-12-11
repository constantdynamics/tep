package nl.constantdynamics.tep.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import nl.constantdynamics.geheugen.logic.Phase
import nl.constantdynamics.geheugen.logic.TepMemory
import nl.constantdynamics.geheugen.logic.TepPlan
import nl.constantdynamics.geheugen.ui.tablet.AskScreen
import nl.constantdynamics.geheugen.ui.tablet.RememberScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.constantdynamics.tep.data.Demo
import nl.constantdynamics.tep.data.TepState
import nl.constantdynamics.tep.domain.Battle
import nl.constantdynamics.tep.domain.Dhd
import nl.constantdynamics.tep.domain.Orbit
import nl.constantdynamics.tep.domain.OrbitDay
import nl.constantdynamics.tep.domain.OrbitPlus
import nl.constantdynamics.tep.racer.GrandPrix
import nl.constantdynamics.tep.domain.PowerBooster
import nl.constantdynamics.tep.ui.screens.PbTaps
import nl.constantdynamics.tep.ui.screens.PbUndo
import nl.constantdynamics.tep.ui.screens.PowerBoosterBanner
import nl.constantdynamics.tep.ui.screens.PowerBoosterScreen
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.racer.RacerStopwatch
import nl.constantdynamics.tep.rotation.Rotation
import nl.constantdynamics.tep.rotation.Screen
import nl.constantdynamics.tep.sync.SourceId
import nl.constantdynamics.tep.system.BatteryState
import nl.constantdynamics.tep.system.Done
import nl.constantdynamics.tep.system.InstallState
import nl.constantdynamics.tep.system.Update
import nl.constantdynamics.tep.ui.screens.BattleScreen
import nl.constantdynamics.tep.ui.screens.DhdScreen
import nl.constantdynamics.tep.ui.screens.PhotoScreen
import nl.constantdynamics.tep.ui.screens.TijdlijnScreen
import nl.constantdynamics.tep.ui.screens.warmTijdlijn
import nl.constantdynamics.tep.ui.screens.WisdomScreen
import nl.constantdynamics.tep.space.TepSpace
import nl.constantdynamics.tep.ui.screens.OrbitAgendaScreen
import nl.constantdynamics.tep.ui.screens.OrbitCountdownScreen
import nl.constantdynamics.tep.ui.screens.OrbitGoalsScreen
import nl.constantdynamics.tep.ui.screens.OrbitNowScreen
import nl.constantdynamics.tep.ui.screens.OrbitPlanScreen
import nl.constantdynamics.tep.ui.screens.OrbitTasksScreen
import nl.constantdynamics.tep.ui.screens.RacerScreen
import nl.constantdynamics.tep.ui.screens.RacerStopwatchScreen
import kotlinx.serialization.json.JsonObject
import nl.constantdynamics.lessen.ui.tablet.FfeerderTepScreen
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/** Whether [s] has something to show right now. */
fun hasContent(state: TepState, s: Screen, now: LocalDateTime, imageFile: (String) -> File?, photoFile: (String) -> File? = { null }): Boolean {
    // The Tijdlijn brings its own events: always something to show, paired or not.
    if (s == Screen.TIJDLIJN) return true
    val docs = state.docsFor(s.source) ?: return false
    val today = now.toLocalDate()
    return when (s) {
        Screen.ORBIT_NOW -> true
        Screen.ORBIT_TASKS -> Orbit.todayTasks(docs, today).isNotEmpty()
        Screen.ORBIT_AGENDA -> OrbitDay.week(docs, today).blocks.isNotEmpty()
        Screen.ORBIT_PLAN -> OrbitDay.day(docs, now).items.isNotEmpty()
        Screen.ORBIT_GOALS -> OrbitPlus.week(docs, today) != null
        Screen.ORBIT_COUNTDOWN -> OrbitPlus.countdowns(docs, now).isNotEmpty()
        Screen.RACER -> RacerCircuit.hasHabits(docs)
        Screen.RACER_STOPWATCH -> RacerStopwatch.running(docs).isNotEmpty()
        Screen.BATTLE -> Battle.activeHabits(docs).isNotEmpty()
        Screen.DHD -> Dhd.pick(docs, today, { it.startsWith(Demo.IMAGE_PREFIX) || imageFile(it) != null }) != null
        Screen.WISDOM -> TepSpace.wisdom(docs).isNotEmpty()
        Screen.PHOTOS -> state.paired(SourceId.TEP) && TepSpace.photos(docs).any { photoFile(it.id) != null }
        Screen.POWERBOOSTER -> PowerBooster.view(docs)?.current(now) == true
        Screen.TIJDLIJN -> true
        // Ffeerder brings its 200 tips: there is always one (unless every subject is marked "niet interessant").
        Screen.FFEERDER -> true
        // Memorytrimmert's screens are moments only: never drawn in the rotation (see the Dashboard below).
        Screen.MEMORY_REMEMBER, Screen.MEMORY_ASK -> false
    }
}

class DashboardActions(
    val completeTask: (String) -> Unit,
    val answerBattle: (Int, Map<String, String>) -> Unit,
    val pbAction: (type: String, momentId: String, minutes: Int, choiceId: String?) -> Unit,
    val pbUndo: (momentId: String) -> Unit,
    val pbWake: (java.time.LocalTime) -> Unit = {},
    val imageFile: (String) -> File?,
    val photoFile: (String) -> File?,
    val openSettings: () -> Unit,
    val openUpdate: () -> Unit,
    /** The pen: circle what is on screen now and send it to Claude. */
    val openMark: () -> Unit = {},
    /** Told whenever another screen comes up (for Tep op zak's status and screenshots). */
    val onScreen: (Screen?) -> Unit = {},
    /** Screens Tep op zak asked to show now. */
    val show: Flow<Screen> = emptyFlow(),
    /** The microphone: speak a note for Orbit. Null while Orbit is not paired. */
    val openVoice: (() -> Unit)? = null,
    /** Check in for HabitRacer, offered on its screens. Null while HabitRacer is not paired. */
    val openCheckIn: (() -> Unit)? = null,
    /** Memorytrimmert: today's open challenge and the last outcome; a step of its plan; an answer (null: "Niet gezien"). */
    val memory: StateFlow<TepMemory> = MutableStateFlow(TepMemory()),
    val memoryTick: () -> Unit = {},
    val memoryAnswer: (List<String>?) -> Unit = {},
    /** Ffeerder: Bewaar and Niet interessant on Tep, written into its space. */
    val ffeerderWrite: (List<Pair<String, JsonObject>>) -> Unit = {},
    /** "Gezien" on the card of the check by the pen. */
    val dismissDone: () -> Unit = {},
)

@Composable
fun Dashboard(
    state: TepState,
    now: LocalDateTime,
    battery: BatteryState?,
    update: Update?,
    actions: DashboardActions,
    /** How far Tep is with fetching and installing [update]. */
    install: InstallState = InstallState.Idle,
    /** Something circled that is in the version that runs now: a check by the pen. */
    done: Done? = null,
) {
    val settings = state.settings
    val rotation = remember { Rotation() }
    var current by remember { mutableStateOf<Screen?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    val screenTurns = remember { mutableStateMapOf<Screen, Int>() }
    var kick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var gearUntil by remember { mutableLongStateOf(0L) }
    // The turn on which an overtake brought the race screen to the front: that turn shows the day lap.
    var racerDayTurn by remember { mutableIntStateOf(-1) }

    // Weights only change when data or settings do; checked once a minute via `now`.
    val weights = remember(state.docs, state.settings, state.links, state.imagesRev, now.toLocalDate(), now.hour, now.minute / 10) {
        val enabled = { s: Screen -> settings.screenOn(s) }
        val w = Rotation.weights(settings::weight, enabled) { hasContent(state, it, now, actions.imageFile, actions.photoFile) }
        // Nothing has content: still show the enabled screens of paired apps (with their quiet empty state).
        w.ifEmpty { Rotation.weights(settings::weight, enabled) { state.docsFor(it.source) != null } }
    }
    val latestWeights by rememberUpdatedState(weights)

    fun go(s: Screen?) {
        if (s == null) return
        // A screen that held the rotation (an open sheet, a touch) lets go when another one comes up.
        busy = false
        current = s
        turn++
        screenTurns[s] = (screenTurns[s] ?: 0) + 1
        kick++
    }

    LaunchedEffect(current) { actions.onScreen(current) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { if (settings.weight(Screen.TIJDLIJN.weightKey) > 0) warmTijdlijn(context) }
    LaunchedEffect(actions.show) { actions.show.collect { if (!it.momentOnly) go(rotation.jump(it)) } }

    // The very first screen, and recovery when the current screen was switched off. Memorytrimmert's screens have
    // no weight by design: they leave by themselves.
    LaunchedEffect(weights) {
        val cur = current
        if (cur == null || (!cur.momentOnly && (weights[cur] ?: 0.0) <= 0.0)) go(rotation.next(weights))
    }

    // A Memorytrimmert screen stays until its moment is over (see below).
    val memHold = current?.momentOnly == true

    // Calm automatic rotation; any manual step restarts the timer.
    LaunchedEffect(kick, settings.intervalSec, busy, memHold) {
        if (busy || memHold) return@LaunchedEffect
        delay(settings.intervalSec.coerceAtLeast(10) * 1000L)
        go(rotation.next(latestWeights))
    }

    // What was just ticked off for Power Booster: ten seconds to undo it, top left.
    var pbUndo by remember { mutableStateOf<PbUndo?>(null) }
    LaunchedEffect(pbUndo) {
        if (pbUndo != null) {
            delay(10_000)
            pbUndo = null
        }
    }

    // Important moments jump to the front, once each. HabitRacer: a ghost that passes you brings the race screen with
    // the day lap (HabitRacer 2.8). Power Booster does not jump: its moment is a banner top left (see below).
    val seen = remember { HashSet<String>() }
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(Unit) {
        while (true) {
            val st = latestState
            val t = LocalDateTime.now()
            // First, so a moment below that comes up in the same round wins the screen.
            if (st.settings.momentsFor(SourceId.HABITRACER) && st.settings.weight(SourceId.HABITRACER) > 0 && st.settings.screenOn(Screen.RACER)) {
                st.docsFor(SourceId.HABITRACER)?.let { docs ->
                    // A ghost that passed you (in the last 20 minutes, and still ahead): the day lap, once per overtake.
                    val passed = RacerCircuit.jumps(RacerCircuit.day(docs, t), t.atZone(ZoneId.systemDefault()).toInstant())
                    if (passed.count { seen.add("racer@${it.kind}@${it.at}") } > 0) {
                        go(rotation.jump(Screen.RACER))
                        racerDayTurn = turn
                    }
                }
            }
            if (st.settings.momentsFor(SourceId.HABITBATTLE) && st.settings.weight(SourceId.HABITBATTLE) > 0 && st.settings.screenOn(Screen.BATTLE)) {
                st.docsFor(SourceId.HABITBATTLE)?.let { docs ->
                    val due = Battle.today(docs, t).dueMinute
                    if (due != null && Battle.activeHabits(docs).isNotEmpty() && seen.add("battle@${t.toLocalDate()}@$due")) go(rotation.jump(Screen.BATTLE))
                }
            }
            if (st.settings.momentsFor(SourceId.ORBIT) && st.settings.weight(SourceId.ORBIT) > 0) {
                st.docsFor(SourceId.ORBIT)?.let { docs ->
                    val soon = Orbit.startingSoon(docs, t)
                    // The countdown screen, when it is on and counts down to this very start.
                    val counting = soon != null && st.settings.screenOn(Screen.ORBIT_COUNTDOWN) &&
                        OrbitPlus.countdowns(docs, t).firstOrNull()?.time == OrbitDay.hm(soon.at.hour * 60 + soon.at.minute)
                    when (soon) {
                        // Nu shows "Zo meteen" in Wat nu?, Je dag rings it; the week grid is the fallback.
                        is Orbit.Soon.Moment -> if (seen.add("occ@${soon.occ.key}")) {
                            when {
                                counting -> go(rotation.jump(Screen.ORBIT_COUNTDOWN))
                                st.settings.screenOn(Screen.ORBIT_NOW) -> go(rotation.jump(Screen.ORBIT_NOW))
                                st.settings.screenOn(Screen.ORBIT_PLAN) -> go(rotation.jump(Screen.ORBIT_PLAN))
                                st.settings.screenOn(Screen.ORBIT_AGENDA) -> go(rotation.jump(Screen.ORBIT_AGENDA))
                            }
                        }
                        is Orbit.Soon.DueTask -> if (seen.add("task@${soon.task.id}@${soon.at}")) {
                            when {
                                counting -> go(rotation.jump(Screen.ORBIT_COUNTDOWN))
                                st.settings.screenOn(Screen.ORBIT_TASKS) -> go(rotation.jump(Screen.ORBIT_TASKS))
                            }
                        }
                        null -> {}
                    }
                }
            }
            delay(20_000)
        }
    }

    // Memorytrimmert: "Onthoud dit" when a challenge starts, "Wat was het?" when its time has come (again after a
    // while when swiped away unanswered). "Onthoud dit" leaves after the picture and "Houd het vast"; "Wat was het?"
    // after the answer and a few seconds of how it went, or when the question expires.
    val memory by actions.memory.collectAsState()
    LaunchedEffect(Unit) {
        var askShownAt = 0L
        while (true) {
            actions.memoryTick()
            val m = actions.memory.value
            val a = m.active
            val nowMs = System.currentTimeMillis()
            when (a?.phase(nowMs)) {
                Phase.SHOW -> if (seen.add("mem@${a.id}")) go(rotation.jump(Screen.MEMORY_REMEMBER))
                Phase.ASK -> {
                    val first = seen.add("ask@${a.id}")
                    val away = current != Screen.MEMORY_ASK && nowMs - askShownAt > latestState.settings.intervalSec * 1000L
                    if (first || away) {
                        go(rotation.jump(Screen.MEMORY_ASK))
                        askShownAt = nowMs
                    }
                }
                else -> {}
            }
            val phase = a?.phase(System.currentTimeMillis())
            val leave = when (current) {
                Screen.MEMORY_REMEMBER -> phase != Phase.SHOW && phase != Phase.HOLD
                Screen.MEMORY_ASK -> phase != Phase.ASK && m.last?.let { nowMs - it.at <= TepPlan.FEEDBACK_MS } != true
                else -> false
            }
            if (leave) go(rotation.next(latestWeights))
            delay(1_000)
        }
    }

    // Pixel shift: the whole picture wanders a few pixels every two minutes, so nothing sits still for hours.
    val shift = remember(now.hour, now.minute / 2) {
        if (settings.pixelShift) Random.nextInt(-6, 7) to Random.nextInt(-5, 6) else 0 to 0
    }

    Box(
        Modifier.fillMaxSize().background(Tep.Bg)
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        if (dx < -80f) go(rotation.next(latestWeights))
                        else if (dx > 80f) rotation.back(latestWeights)?.let { go(it) }
                    },
                ) { _, amount -> dx += amount }
            }
            .pointerInput(Unit) { detectTapGestures { gearUntil = System.currentTimeMillis() + 6_000 } },
    ) {
        Box(Modifier.fillMaxSize().offset(shift.first.dp, shift.second.dp)) {
            val fadeMs = (settings.fadeSec * 1000).toInt().coerceIn(300, 5000)
            Crossfade(targetState = current to turn, animationSpec = tween(fadeMs), label = "screen") { (screen, t) ->
                ScreenContent(
                    screen, t, screenTurns, state, now, actions, memory, onBusy = { busy = it },
                    // Only the screen that is up may move on (the one fading out may still call this).
                    onDone = { if (t == turn) go(rotation.next(latestWeights)) },
                    onPbActed = { pbUndo = it },
                    racerDay = t == racerDayTurn,
                )
            }
            // Power Booster: the moment at hand as a small banner top left, over every screen but its own (that one has
            // the buttons already). The rotation goes on; a tap on the banner opens Gedaan, Later and Andere optie.
            // After Gedaan or Andere optie (here or on the Power Booster screen) the same place offers to undo it.
            val pbDemo = !state.paired(SourceId.POWERBOOSTER)
            PowerBoosterBanner(
                pbAtHand(state, now)?.takeIf { current != Screen.POWERBOOSTER }, now,
                PbTaps(
                    action = { type, id, minutes, choice -> if (!pbDemo) actions.pbAction(type, id, minutes, choice) },
                    undo = { if (!pbDemo) actions.pbUndo(it) },
                ),
                pbUndo, { pbUndo = it },
                Modifier.align(Alignment.TopStart).padding(start = 32.dp, top = 22.dp),
            )
            BatteryIcon(battery, settings.batteryThreshold, Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 40.dp))
            Dots(
                weights.keys.sortedBy { it.ordinal }, current, current?.let { Styles.of(it).accent } ?: Tep.Blue,
                onTap = { go(rotation.jump(it)) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            )
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.End) {
                var doneOpen by remember { mutableStateOf(false) }
                if (done != null && doneOpen) {
                    DoneCard(done, onSeen = { doneOpen = false; actions.dismissDone() }, Modifier.padding(bottom = 10.dp))
                }
                // A new version: a banner above the row of buttons (so it never covers the dots), until it is installed.
                if (update != null) UpdateBanner(update, install, actions.openUpdate, Modifier.padding(bottom = 8.dp))
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (done != null) DoneCheck(onClick = { doneOpen = !doneOpen })
                    val gearVisible = gearUntil > System.currentTimeMillis()
                    LaunchedEffect(gearUntil) {
                        if (gearUntil > System.currentTimeMillis()) {
                            delay(gearUntil - System.currentTimeMillis())
                            gearUntil = 0
                        }
                    }
                    AnimatedVisibility(gearVisible, enter = fadeIn(tween(400)), exit = fadeOut(tween(800))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val checkIn = actions.openCheckIn
                            if (checkIn != null && current?.source == SourceId.HABITRACER) {
                                Text(
                                    "INCHECKEN",
                                    color = GrandPrix.Ink, fontSize = 26.sp, fontFamily = TepFonts.Bebas, letterSpacing = 1.sp,
                                    modifier = Modifier.padding(end = 16.dp).clip(RoundedCornerShape(10.dp)).background(GrandPrix.Gold)
                                        .clickable { gearUntil = 0; checkIn() }.padding(horizontal = 22.dp, vertical = 10.dp),
                                )
                            }
                            actions.openVoice?.let { open ->
                                Icon(
                                    Icons.Rounded.Mic, contentDescription = "Inspreken voor Orbit", tint = Tep.Dim,
                                    modifier = Modifier.size(56.dp).clickable { gearUntil = 0; open() }.padding(12.dp),
                                )
                            }
                            Icon(
                                Icons.Rounded.Edit, contentDescription = "Omcirkel en stuur naar Claude", tint = Tep.Dim,
                                modifier = Modifier.size(56.dp).clickable { gearUntil = 0; actions.openMark() }.padding(12.dp),
                            )
                            Icon(
                                Icons.Rounded.Settings, contentDescription = "Instellingen", tint = Tep.Dim,
                                modifier = Modifier.size(56.dp).clickable { actions.openSettings() }.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenContent(
    screen: Screen?,
    turn: Int,
    screenTurns: Map<Screen, Int>,
    state: TepState,
    now: LocalDateTime,
    actions: DashboardActions,
    memory: TepMemory,
    onBusy: (Boolean) -> Unit,
    onDone: () -> Unit,
    /** Power Booster: something was tapped there; the dashboard moves on and offers the undo top left. */
    onPbActed: (PbUndo?) -> Unit = {},
    /** The race screen shows the day lap whatever the turn: an overtake brought it to the front. */
    racerDay: Boolean = false,
) {
    val sTurn = screen?.let { screenTurns[it] } ?: 0
    if (screen == Screen.TIJDLIJN) return TijdlijnScreen(turn, onBusy, onDone)
    val docs = screen?.let { state.docsFor(it.source) }
    if (screen == null || docs == null) return Welcome(state)
    val demo = !state.paired(screen.source)
    when (screen) {
        Screen.ORBIT_NOW -> OrbitNowScreen(docs, now)
        Screen.ORBIT_TASKS -> OrbitTasksScreen(docs, now) { if (!demo) actions.completeTask(it) }
        Screen.ORBIT_AGENDA -> OrbitAgendaScreen(docs, now)
        Screen.ORBIT_PLAN -> OrbitPlanScreen(docs, now)
        Screen.ORBIT_GOALS -> OrbitGoalsScreen(docs, now)
        Screen.ORBIT_COUNTDOWN -> OrbitCountdownScreen(docs, now)
        Screen.RACER -> RacerScreen(docs, now, turn, day = racerDay)
        Screen.RACER_STOPWATCH -> RacerStopwatchScreen(docs, now)
        Screen.BATTLE -> BattleScreen(docs, now, { m, a -> if (!demo) actions.answerBattle(m, a) }, onBusy)
        Screen.DHD -> DhdScreen(docs, now, sTurn, state.imagesRev, actions.imageFile)
        Screen.WISDOM -> WisdomScreen(docs, sTurn)
        Screen.PHOTOS -> PhotoScreen(docs, sTurn, state.imagesRev, actions.photoFile)
        Screen.POWERBOOSTER -> PowerBoosterScreen(
            docs, now,
            PbTaps(
                action = { type, id, minutes, choice -> if (!demo) actions.pbAction(type, id, minutes, choice) },
                undo = { if (!demo) actions.pbUndo(it) },
                wake = { if (!demo) actions.pbWake(it) },
            ),
            onBusy,
            onActed = { undo ->
                if (undo != null) onPbActed(undo)
                onDone()
            },
        )
        Screen.TIJDLIJN -> TijdlijnScreen(turn, onBusy, onDone)
        Screen.FFEERDER -> FfeerderTepScreen(docs, turn, now.toLocalDate(), { if (!demo) actions.ffeerderWrite(it) }, onBusy, onDone)
        Screen.MEMORY_REMEMBER -> RememberScreen(memory.active)
        Screen.MEMORY_ASK -> AskScreen(memory.active, memory.last, actions.memoryAnswer)
    }
}

/** The Power Booster moment at hand now, for the banner: when its moments are on and the app is in the rotation. */
private fun pbAtHand(state: TepState, now: LocalDateTime): PowerBooster.Moment? {
    val s = state.settings
    if (!s.momentsFor(SourceId.POWERBOOSTER) || s.weight(SourceId.POWERBOOSTER) <= 0 || !s.screenOn(Screen.POWERBOOSTER)) return null
    val docs = state.docsFor(SourceId.POWERBOOSTER) ?: return null
    return PowerBooster.view(docs)?.takeIf { it.current(now) }?.atHand(now)
}

/** Nothing paired and no demo: a calm explanation instead of an empty screen. */
@Composable
fun Welcome(state: TepState) {
    Box(Modifier.fillMaxSize().background(Tep.Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tep", color = Tep.Text, fontSize = 72.sp)
            Text(
                if (state.links.isEmpty()) "Tik op het scherm en kies het tandwiel om een app te koppelen,\nof zet de demo aan."
                else "Er staat nu niets om te laten zien.",
                color = Tep.Dim, fontSize = 24.sp, lineHeight = 34.sp, modifier = Modifier.padding(top = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Outside the screen times: black. A tap shows Tep for five minutes. */
@Composable
fun SleepScreen(message: String?, onTap: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures(onTap = { onTap() })
        },
    ) {
        if (message != null) {
            Text(message, color = Color(0xFF2E2E36), fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
        }
    }
}
