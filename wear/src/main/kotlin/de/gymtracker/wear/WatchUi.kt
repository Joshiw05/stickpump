package de.gymtracker.wear

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import androidx.wear.compose.material3.TextButtonDefaults
import de.gymtracker.core.model.Rir
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.watch.WatchClient
import de.gymtracker.core.watch.WatchCodec
import de.gymtracker.core.watch.WatchExercise
import de.gymtracker.core.watch.WatchFinished
import de.gymtracker.core.watch.WatchFlow
import de.gymtracker.core.watch.WatchRest
import de.gymtracker.core.watch.WatchSet
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WatchUndo
import de.gymtracker.core.watch.WatchWorkout
import de.gymtracker.core.watch.endRest
import de.gymtracker.core.watch.exercise
import de.gymtracker.core.watch.extendRest
import de.gymtracker.core.watch.finish
import de.gymtracker.core.watch.log
import de.gymtracker.core.watch.reopen
import de.gymtracker.core.watch.set
import de.gymtracker.core.watch.setLocker
import de.gymtracker.core.watch.setRestEnabled
import de.gymtracker.core.watch.start
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.core.workout.TimeFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ändert den Stand der Uhr, siehe [WatchStore.update]. */
typealias Update = ((WatchClient) -> WatchClient) -> Unit

private fun nowMs() = System.currentTimeMillis()

@Composable
private fun tickingNow(): Long = produceState(nowMs()) {
    while (true) {
        value = nowMs()
        delay(250)
    }
}.value

@Composable
fun WatchUi(client: WatchClient, bpm: Int?, update: Update) {
    val state = client.view()
    val workout = state?.workout
    AppScaffold {
        val finished = client.finishedToShow(tickingNow())
        when {
            state == null -> Message("Stickpump auf dem Handy öffnen", "Die Uhr holt sich dann deinen Plan.")
            state.protocol > WatchCodec.PROTOCOL -> Message("Uhr-App veraltet", "Bitte die neue Version installieren.")
            workout != null -> WorkoutPages(state, workout, bpm, waiting = client.outbox.size, update)
            finished != null -> FinishedScreen(finished, state.unit) { update { it.copy(dismissed = finished.startedAtMs) } }
            state.days.isEmpty() -> Message("Kein aktiver Plan", "Wähle auf dem Handy einen Plan aus oder starte dort ein Training.")
            else -> DaysScreen(state, client.outbox.size, onStart = { day -> update { it.start(day, nowMs()) } })
        }
    }
}

@Composable
private fun Message(title: String, text: String) = ScreenScaffold { padding ->
    Column(
        Modifier.fillMaxSize().padding(padding),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun WatchList(content: ScalingLazyListScope.() -> Unit) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    ScreenScaffold(list) { padding ->
        ScalingLazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, autoCentering = null, content = content)
    }
}

/** Hinweis, solange das Handy Eingaben noch nicht bestätigt hat. */
private fun waitingText(count: Int) = if (count == 1) "1 Eingabe wartet auf das Handy" else "$count Eingaben warten auf das Handy"

@Composable
private fun DaysScreen(state: WatchState, waiting: Int, onStart: (Long) -> Unit) = WatchList {
    item { ListHeader { Text("Training starten") } }
    items(state.days.sortedByDescending { it.suggested }, key = { it.dayId }) { day ->
        val label: @Composable () -> Unit = {
            Text(listOf(day.label, "${day.exercises.size} Übungen").filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val name: @Composable () -> Unit = { Text(day.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (day.suggested) {
            Button(onClick = { onStart(day.dayId) }, modifier = Modifier.fillMaxWidth(), secondaryLabel = { label() }, label = { name() })
        } else {
            FilledTonalButton(onClick = { onStart(day.dayId) }, modifier = Modifier.fillMaxWidth(), secondaryLabel = { label() }, label = { name() })
        }
    }
    if (waiting > 0) item { Hint(waitingText(waiting)) }
}

@Composable
private fun Hint(text: String) =
    Text(text, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

/** Drei Seiten zum Wischen: Satz (oder Pause), Übungen, Steuerung. */
@Composable
private fun WorkoutPages(state: WatchState, workout: WatchWorkout, bpm: Int?, waiting: Int, update: Update) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(workout.startedAtMs) { mutableStateOf<Long?>(null) }
    var undo by remember(workout.startedAtMs) { mutableStateOf<WatchUndo?>(null) }
    // Beim Start einmal nach der Spindnummer fragen, wie das Handy.
    var lockerPad by rememberSaveable(workout.startedAtMs) {
        mutableStateOf(workout.locker == null && nowMs() - workout.startedAtMs < ASK_LOCKER_MS && workout.exercises.none { e -> e.sets.any { it.done } })
    }
    if (lockerPad) {
        LockerPad(workout.locker.orEmpty(), onDone = { number ->
            lockerPad = false
            if (number != null) update { it.setLocker(number) }
        })
        return
    }
    val exercise = WatchFlow.current(workout, selected)
    // Die Seitenpunkte blenden sich aus, sonst liegen sie auf dem Knopf am unteren Rand.
    HorizontalPagerScaffold(pager, pageIndicatorAnimationSpec = PagerScaffoldDefaults.FadeOutAnimationSpec) {
        HorizontalPager(pager) { page ->
            when (page) {
                0 -> SetPage(
                    state, workout, exercise, bpm,
                    onLog = { set, weight, reps, rir ->
                        val e = exercise ?: return@SetPage
                        update { client ->
                            client.log(e, set, weight, reps, rir, nowMs()).also { after ->
                                val view = after.view()
                                val next = view?.workout?.let { WatchFlow.afterSet(view, it, set.id, nowMs()).nextExercise }
                                selected = next ?: e.id
                            }
                        }
                        undo = WatchUndo(workout.startedAtMs, e.id, set.id)
                    },
                    onExtendRest = { update { it.extendRest(30, nowMs()) } },
                    onEndRest = { update { it.endRest() } },
                    onFinish = { scope.launch { pager.animateScrollToPage(2) } },
                )
                1 -> ExercisesPage(workout, exercise) {
                    selected = it
                    scope.launch { pager.animateScrollToPage(0) }
                }
                else -> ControlsPage(
                    workout, waiting,
                    undoLabel = undo?.takeIf { u -> workout.done(u) }?.let { "Letzten Satz zurücknehmen" },
                    onUndo = {
                        undo?.let { u ->
                            update { it.reopen(u) }
                            selected = u.exercise
                        }
                        undo = null
                        scope.launch { pager.animateScrollToPage(0) }
                    },
                    onRest = { on -> update { it.setRestEnabled(on) } },
                    onLocker = { lockerPad = true },
                    onFinish = { update { it.finish(nowMs()) } },
                )
            }
        }
    }
}

private const val ASK_LOCKER_MS = 120_000L

private fun WatchWorkout.done(u: WatchUndo) = exercise(u.exercise)?.set(u.set)?.done == true

@Composable
private fun SetPage(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise?,
    bpm: Int?,
    onLog: (WatchSet, Double, Int, Int?) -> Unit,
    onExtendRest: () -> Unit,
    onEndRest: () -> Unit,
    onFinish: () -> Unit,
) {
    val now = tickingNow()
    val rest = workout.rest?.takeIf { it.endAtMs > now }
    val set = exercise?.let(WatchFlow::nextSet)
    when {
        rest != null -> RestScreen(rest, now, bpm, next = set?.let { "${exercise.name}\n${setLabel(exercise, it)} · ${load(it, state.unit)}" }, onExtendRest, onEndRest)
        exercise == null -> Message("Noch keine Übung", "Füge auf dem Handy eine hinzu.")
        set == null -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Alle Sätze erledigt", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Button(onClick = onFinish, label = { Text("Beenden") })
        }
        else -> SetInput(state, workout, exercise, set, bpm, onLog)
    }
}

private fun setLabel(exercise: WatchExercise, set: WatchSet): String = when (set.type) {
    SetType.WORKING -> exercise.sets.filter { it.type == SetType.WORKING }.let { "Satz ${it.indexOf(set) + 1}/${it.size}" }
    SetType.WARMUP -> "Aufwärmen"
    SetType.DROP -> "Drop-Satz"
}

private fun load(set: WatchSet, unit: WeightUnit) =
    if (set.weightKg > 0) "${unit.format(set.weightKg)} ${unit.symbol} × ${set.reps}" else "${set.reps} Wdh."

@Composable
private fun SetInput(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise,
    set: WatchSet,
    bpm: Int?,
    onLog: (WatchSet, Double, Int, Int?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Über die Stelle statt die ID: Nach einem Start ohne Handy ändern sich die IDs, die Eingabe soll bleiben.
    val place = "${workout.exercises.indexOf(exercise)}/${exercise.sets.indexOf(set)}/${set.weightKg}/${set.reps}"
    // Geändertes Gewicht gilt auch für die nächsten Sätze, für die der Plan dasselbe vorgesehen hatte.
    var changed by remember(exercise.exerciseId) { mutableStateOf<Pair<Double, Double>?>(null) }
    var weight by remember(place) { mutableStateOf(changed?.takeIf { set.type == SetType.WORKING && it.first == set.weightKg }?.second ?: set.weightKg) }
    var reps by remember(place) { mutableStateOf(set.reps) }
    var askRir by remember(place) { mutableStateOf(false) }
    fun log(rir: Int?) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (set.type == SetType.WORKING) changed = set.weightKg to weight
        onLog(set, weight, reps, rir)
    }
    if (askRir) {
        RirScreen(set.rir, onBack = { askRir = false }, onPick = ::log)
        return
    }
    val unit = state.unit
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = 26.dp, bottom = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(setLabel(exercise, set), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Pulse(bpm)
            }
            Text(
                exercise.name, Modifier.fillMaxWidth(0.78f), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            Stepper(
                value = if (weight > 0) unit.format(weight) else "–", unit = unit.symbol, name = "Gewicht", Modifier.weight(1f),
                onStep = { up -> weight = WatchFlow.step(exercise.weights, weight, up) },
            )
            Stepper(value = reps.toString(), unit = "Wdh.", name = "Wiederholungen", Modifier.weight(1f), onStep = { up -> reps = (reps + if (up) 1 else -1).coerceIn(0, 100) })
        }
        EdgeButton(
            onClick = { if (state.showRir && set.type != SetType.WARMUP) askRir = true else log(set.rir) },
            modifier = Modifier.align(Alignment.BottomCenter),
            enabled = reps > 0,
            buttonSize = EdgeButtonSize.ExtraSmall,
        ) { Icon(Icons.Filled.Check, "Satz erledigt") }
    }
}

@Composable
private fun Pulse(bpm: Int?) {
    if (bpm == null) return
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Puls $bpm" }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Favorite, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(2.dp))
        Text(bpm.toString(), style = MaterialTheme.typography.labelMedium)
    }
}

/** Wert mit Minus und Plus links und rechts, weit genug auseinander zum blinden Treffen. */
@Composable
private fun Stepper(value: String, unit: String, name: String, modifier: Modifier, onStep: (Boolean) -> Unit) {
    val tight = value.length > 5 || LocalConfiguration.current.screenWidthDp < 205
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Filled.Remove, "$name verringern") { onStep(false) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
            Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.run { if (tight) numeralExtraSmall else numeralSmall }, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        StepButton(Icons.Filled.Add, "$name erhöhen") { onStep(true) }
    }
}

/** Gedrückt halten zählt weiter. */
@Composable
private fun StepButton(icon: ImageVector, description: String, onStep: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated = false
        delay(450)
        while (true) {
            repeated = true
            step()
            delay(110)
        }
    }
    FilledTonalIconButton(onClick = { if (!repeated) onStep() }, modifier = Modifier.size(BUTTON), interactionSource = source) { Icon(icon, description) }
}

private val BUTTON: Dp = 48.dp

@Composable
private fun RirScreen(target: Int?, onBack: () -> Unit, onPick: (Int) -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Wie viele noch?", style = MaterialTheme.typography.labelMedium)
        listOf(0..1, 2..4, 5..6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { rir ->
                    TextButton(
                        onClick = { onPick(rir) },
                        modifier = Modifier.size(BUTTON),
                        colors = if (rir == target) TextButtonDefaults.filledTextButtonColors() else TextButtonDefaults.filledTonalTextButtonColors(),
                    ) { Text(Rir.of(rir).label) }
                }
            }
        }
    }
}

@Composable
private fun RestScreen(rest: WatchRest, now: Long, bpm: Int?, next: String?, onExtend: () -> Unit, onEnd: () -> Unit) {
    val timer = RestTimerState(rest.totalSeconds, rest.endAtMs)
    Box(Modifier.fillMaxSize()) {
        CircularProgressIndicator(progress = { 1f - timer.progress(now) }, modifier = Modifier.fillMaxSize().padding(2.dp))
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pause", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Pulse(bpm)
            }
            Text(TimeFormat.duration(timer.remainingSeconds(now).toLong()), style = MaterialTheme.typography.numeralMedium)
            if (next != null) {
                Text(next, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onExtend, Modifier.size(BUTTON), colors = TextButtonDefaults.filledTonalTextButtonColors()) { Text("+30") }
                TextButton(onEnd, Modifier.size(width = 72.dp, height = BUTTON), colors = TextButtonDefaults.filledTextButtonColors()) { Text("Weiter") }
            }
        }
    }
}

@Composable
private fun ExercisesPage(workout: WatchWorkout, current: WatchExercise?, onSelect: (Long) -> Unit) = WatchList {
    item { ListHeader { Text("Übungen") } }
    items(workout.exercises, key = { it.id }) { e ->
        val done = e.sets.count { it.done }
        val complete = done == e.sets.size
        Button(
            onClick = { onSelect(e.id) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !complete,
            colors = if (e.id == current?.id) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
            icon = if (complete) ({ Icon(Icons.Filled.Check, "Erledigt", tint = MaterialTheme.colorScheme.tertiary) }) else null,
            secondaryLabel = { Text("$done von ${e.sets.size} Sätzen") },
            label = { Text(e.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        )
    }
}

@Composable
private fun ControlsPage(
    workout: WatchWorkout,
    waiting: Int,
    undoLabel: String?,
    onUndo: () -> Unit,
    onRest: (Boolean) -> Unit,
    onLocker: () -> Unit,
    onFinish: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val now = tickingNow()
    WatchList {
        item { ListHeader { Text(TimeFormat.duration((now - workout.startedAtMs) / 1000)) } }
        if (undoLabel != null) item {
            FilledTonalButton(onUndo, Modifier.fillMaxWidth(), icon = { Icon(Icons.AutoMirrored.Filled.Undo, null) }, label = { Text(undoLabel) })
        }
        item { SwitchButton(workout.restEnabled, onRest, Modifier.fillMaxWidth(), label = { Text("Pausentimer") }) }
        item {
            FilledTonalButton(onLocker, Modifier.fillMaxWidth(), secondaryLabel = { Text(workout.locker ?: "Nicht eingetragen") }, label = { Text("Spindnummer") })
        }
        item { Button({ confirm = true }, Modifier.fillMaxWidth(), label = { Text("Training beenden") }) }
        if (waiting > 0) item { Hint(waitingText(waiting)) }
    }
    AlertDialog(
        visible = confirm,
        onDismissRequest = { confirm = false },
        confirmButton = { AlertDialogDefaults.ConfirmButton({ confirm = false; onFinish() }) },
        title = { Text("Training beenden?", textAlign = TextAlign.Center) },
        text = { Text("Offene Sätze werden nicht gespeichert.", textAlign = TextAlign.Center) },
    )
}

/** Ziffernfeld. Buchstaben sind selten, dafür gibt es das Handy. [onDone] bekommt null, wenn nichts geändert wurde. */
@Composable
private fun LockerPad(initial: String, onDone: (String?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    BackHandler { onDone(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (text.isEmpty()) {
                Text("Spindnummer?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(text, style = MaterialTheme.typography.numeralExtraSmall, maxLines = 1)
            }
            listOf("123", "456", "789", " 0<").forEach { row ->
                Row {
                    row.forEach { key ->
                        when (key) {
                            ' ' -> Spacer(Modifier.size(KEY_WIDTH, KEY_HEIGHT))
                            '<' -> TextButton({ text = text.dropLast(1) }, Modifier.size(KEY_WIDTH, KEY_HEIGHT)) { Icon(Icons.AutoMirrored.Filled.Backspace, "Löschen", Modifier.size(18.dp)) }
                            else -> TextButton({ text = (text + key).take(12) }, Modifier.size(KEY_WIDTH, KEY_HEIGHT)) { Text(key.toString(), style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                }
            }
        }
        EdgeButton({ onDone(text.takeIf { it != initial }) }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) {
            Text(if (text.isEmpty()) "Ohne" else "OK")
        }
    }
}

private val KEY_WIDTH = 50.dp
private val KEY_HEIGHT = 32.dp

@Composable
private fun FinishedScreen(finished: WatchFinished, unit: WeightUnit, onDismiss: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val minutes = (finished.endedAtMs - finished.startedAtMs) / 60_000
        val summary = "$minutes Min. · ${finished.workingSets} Sätze\n${unit.formatTonnage(finished.tonnageKg)}"
        val locker = finished.locker
        if (locker != null) {
            Text("Deine Spindnummer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                locker, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (locker.length <= 4) MaterialTheme.typography.numeralExtraLarge else MaterialTheme.typography.numeralSmall,
            )
        } else {
            Text("Geschafft!", style = MaterialTheme.typography.titleLarge)
        }
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    EdgeButton(onDismiss, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text("Fertig") }
}
