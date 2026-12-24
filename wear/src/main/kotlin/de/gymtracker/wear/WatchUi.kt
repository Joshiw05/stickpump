package de.gymtracker.wear

import de.gymtracker.core.i18n.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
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
import de.gymtracker.core.watch.edit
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

/** Neuere Uhr-App, passend zur Version des Handys. */
data class UpdateOffer(val version: String, val status: UpdateStatus, val install: () -> Unit)

@Composable
fun WatchUi(client: WatchClient, bpm: Int?, offer: UpdateOffer?, update: Update) {
    val state = remember(client) { client.view() }
    val workout = state?.workout
    // Am Handy gestartet: Dort wird die Spindnummer schon abgefragt.
    var startedHere by rememberSaveable { mutableStateOf<Long?>(null) }
    AppScaffold {
        val finished = if (state?.finished == null) null else client.finishedToShow(tickingNow())
        when {
            state == null -> Message(tr("Stickpump auf dem Handy öffnen", "Open Stickpump on your phone"), tr("Die Uhr holt sich dann deinen Plan.", "The watch then fetches your plan."))
            state.protocol > WatchCodec.PROTOCOL -> WatchList {
                item { ListHeader { Text(tr("Uhr-App veraltet", "Watch app outdated"), textAlign = TextAlign.Center) } }
                if (offer != null) item { UpdateButton(offer) }
            }
            workout != null -> WorkoutPages(state, workout, bpm, waiting = client.outbox.size, askLocker = startedHere == workout.startedAtMs, update)
            finished != null -> FinishedScreen(finished, state.unit) { update { it.copy(dismissed = finished.startedAtMs) } }
            state.days.isEmpty() -> Message(tr("Kein aktiver Plan", "No active plan"), tr("Wähle auf dem Handy einen Plan aus oder starte dort ein Training.", "Choose a plan on your phone or start a workout there."))
            else -> DaysScreen(state, client.outbox.size, offer, onStart = { day ->
                val now = nowMs()
                startedHere = now
                update { it.start(day, now) }
            })
        }
    }
}

@Composable
private fun UpdateButton(offer: UpdateOffer) = FilledTonalButton(
    onClick = offer.install,
    modifier = Modifier.fillMaxWidth(),
    enabled = !offer.status.busy,
    icon = { Icon(Icons.Filled.Download, null) },
    secondaryLabel = { Text(offer.status.message ?: if (offer.status.busy) tr("Wird geladen", "Loading") else "Version ${offer.version}", maxLines = 5) },
    label = { Text(tr("Uhr-App aktualisieren", "Update watch app"), maxLines = 2) },
)

/**
 * Für Bildschirme ohne Scrollen: Sehr große Systemschrift passt dort nicht auf die runde Fläche, deshalb wächst sie nur
 * bis [MAX_FIXED_FONT_SCALE]. Listen folgen der Einstellung der Uhr ganz.
 */
@Composable
private fun FixedScreen(showTime: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    ScreenScaffold(timeText = if (showTime) null else ({})) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_FIXED_FONT_SCALE))) {
            Box(Modifier.fillMaxSize(), content = content)
        }
    }
}

private const val MAX_FIXED_FONT_SCALE = 1.1f

/** Gleich breite Ziffern, damit laufende Zahlen nicht hin und her rücken. */
private val TextStyle.steady get() = copy(fontFeatureSettings = "tnum")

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
    // Die Uhrzeit nur am Listenanfang, sonst liegt sie auf der obersten Karte.
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    ScreenScaffold(list, timeText = if (scrolled) ({}) else null) { padding ->
        ScalingLazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, autoCentering = null, content = content)
    }
}

/** Hinweis, solange das Handy Eingaben noch nicht bestätigt hat. */
private fun waitingText(count: Int) = if (count == 1) tr("1 Eingabe wartet auf das Handy", "1 entry waiting for the phone") else tr("$count Eingaben warten auf das Handy", "$count entries waiting for the phone")

@Composable
private fun DaysScreen(state: WatchState, waiting: Int, offer: UpdateOffer?, onStart: (Long) -> Unit) = WatchList {
    item { ListHeader { Text(tr("Training starten", "Start workout")) } }
    if (offer != null) item { UpdateButton(offer) }
    items(state.days.sortedByDescending { it.suggested }, key = { it.dayId }) { day ->
        val label: @Composable () -> Unit = {
            Text(listOf(day.label, tr("${day.exercises.size} Übungen", "${day.exercises.size} exercises")).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun WorkoutPages(state: WatchState, workout: WatchWorkout, bpm: Int?, waiting: Int, askLocker: Boolean, update: Update) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(workout.startedAtMs) { mutableStateOf<Long?>(null) }
    var undo by remember(workout.startedAtMs) { mutableStateOf<WatchUndo?>(null) }
    var opened by rememberSaveable(workout.startedAtMs) { mutableStateOf<Long?>(null) }
    // Beim Start einmal nach der Spindnummer fragen, wie das Handy.
    var lockerPad by rememberSaveable(workout.startedAtMs) {
        mutableStateOf(askLocker && workout.locker == null)
    }
    if (lockerPad) {
        LockerPad(workout.locker.orEmpty(), onDone = { number ->
            lockerPad = false
            if (number != null) update { it.setLocker(number) }
        })
        return
    }
    opened?.let(workout::exercise)?.let { e ->
        ExerciseSets(
            state, workout, e, bpm,
            onBack = { opened = null },
            onNext = {
                selected = e.id
                opened = null
                scope.launch { pager.scrollToPage(0) }
            },
            onEdit = { set, weight, reps, rir -> update { it.edit(e, set, weight, reps, rir, nowMs()) } },
        )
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
                1 -> ExercisesPage(workout, exercise) { e ->
                    // Schon Sätze gemacht: erst die Liste zeigen, dort lassen sie sich ändern.
                    if (e.sets.any { it.done }) opened = e.id else {
                        selected = e.id
                        scope.launch { pager.animateScrollToPage(0) }
                    }
                }
                else -> ControlsPage(
                    workout, waiting,
                    undoLabel = undo?.takeIf { u -> workout.done(u) }?.let { tr("Letzten Satz zurücknehmen", "Undo last set") },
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
    val now = if (workout.rest == null) 0 else tickingNow()
    val rest = workout.rest?.takeIf { it.endAtMs > now }
    val set = exercise?.let(WatchFlow::nextSet)
    when {
        rest != null -> RestScreen(rest, now, bpm, next = set?.let { "${exercise.name}\n${setLabel(exercise, it)} · ${load(it, state.unit)}" }, onExtendRest, onEndRest)
        exercise == null -> Message(tr("Noch keine Übung", "No exercise yet"), tr("Füge auf dem Handy eine hinzu.", "Add one on your phone."))
        set == null -> FixedScreen { Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(tr("Alle Sätze erledigt", "All sets done"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Button(onClick = onFinish, label = { Text(tr("Beenden", "Stop")) })
        } }
        else -> SetInput(state, workout, exercise, set, bpm, onLog)
    }
}

private fun setLabel(exercise: WatchExercise, set: WatchSet): String = when (set.type) {
    SetType.WORKING -> exercise.sets.filter { it.type == SetType.WORKING }.let { tr("Satz ${it.indexOf(set) + 1}/${it.size}", "Set ${it.indexOf(set) + 1}/${it.size}") }
    SetType.WARMUP -> tr("Aufwärmen", "Warm-up")
    SetType.DROP -> tr("Drop-Satz", "Drop set")
}

private fun load(set: WatchSet, unit: WeightUnit) =
    if (set.weightKg > 0) "${unit.display(set.weightKg)} ${unit.symbol} × ${set.reps}" else "${set.reps} Wdh."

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
    FixedScreen {
        Column(Modifier.fillMaxSize().padding(top = 24.dp, bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(setLabel(exercise, set), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Pulse(bpm)
            }
            Text(
                exercise.name, Modifier.fillMaxWidth(0.78f).basicMarquee(), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, textAlign = TextAlign.Center,
            )
            Stepper(
                value = if (weight > 0) unit.display(weight) else "–", unit = unit.symbol, name = tr("Gewicht", "Weight"), Modifier.weight(1f),
                onStep = { up -> weight = WatchFlow.step(weight, up, unit) },
            )
            Stepper(value = reps.toString(), unit = tr("Wdh.", "Reps"), name = tr("Wiederholungen", "Reps"), Modifier.weight(1f), onStep = { up -> reps = (reps + if (up) 1 else -1).coerceIn(0, 100) })
        }
        EdgeButton(
            onClick = { if (state.showRir && set.type != SetType.WARMUP) askRir = true else log(set.rir) },
            modifier = Modifier.align(Alignment.BottomCenter),
            enabled = reps > 0,
            buttonSize = EdgeButtonSize.ExtraSmall,
        ) { Icon(Icons.Filled.Check, tr("Satz erledigt", "Set done")) }
    }
}

@Composable
private fun Pulse(bpm: Int?) {
    if (bpm == null) return
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = if (bpm > 0) tr("Puls $bpm", "Heart rate $bpm") else tr("Puls wird gemessen", "Measuring heart rate") }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Favorite, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(2.dp))
        Text(if (bpm > 0) bpm.toString() else "–", style = MaterialTheme.typography.labelMedium.steady)
    }
}

/** Wert mit Minus und Plus links und rechts, weit genug auseinander zum blinden Treffen. */
@Composable
private fun Stepper(value: String, unit: String, name: String, modifier: Modifier, onStep: (Boolean) -> Unit) {
    val tight = value.length > 5 || LocalConfiguration.current.screenWidthDp < 205
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Filled.Remove, tr("$name verringern", "Decrease $name")) { onStep(false) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
            Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.run { if (tight) numeralExtraSmall else numeralSmall }.steady, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        StepButton(Icons.Filled.Add, tr("$name erhöhen", "Increase $name")) { onStep(true) }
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
        var count = 0
        delay(450)
        while (true) {
            repeated = true
            step()
            // Bei kleinen Schritten ist der Weg weit, darum wird es schneller.
            delay(if (++count < 10) 110 else 45)
        }
    }
    FilledTonalIconButton(onClick = { if (!repeated) onStep() }, modifier = Modifier.width(BUTTON).heightIn(max = BUTTON).fillMaxHeight(), interactionSource = source) { Icon(icon, description) }
}

private val BUTTON: Dp = 48.dp

@Composable
private fun RirScreen(target: Int?, onBack: () -> Unit, onPick: (Int) -> Unit) {
    BackHandler(onBack = onBack)
    FixedScreen { Column(Modifier.fillMaxSize().padding(top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("Wie viele noch?", "How many more?"), style = MaterialTheme.typography.labelMedium)
        listOf(0..1, 2..4, 5..6).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { rir ->
                    TextButton(
                        onClick = { onPick(rir) },
                        modifier = Modifier.width(BUTTON).heightIn(max = BUTTON).fillMaxHeight(),
                        colors = if (rir == target) TextButtonDefaults.filledTextButtonColors() else TextButtonDefaults.filledTonalTextButtonColors(),
                    ) { Text(Rir.of(rir).label) }
                }
            }
        }
    } }
}

@Composable
private fun RestScreen(rest: WatchRest, now: Long, bpm: Int?, next: String?, onExtend: () -> Unit, onEnd: () -> Unit) {
    val timer = RestTimerState(rest.totalSeconds, rest.endAtMs)
    FixedScreen {
        CircularProgressIndicator(progress = { 1f - timer.progress(now) }, modifier = Modifier.fillMaxSize().padding(2.dp))
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Pause", "Rest"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Pulse(bpm)
            }
            Text(TimeFormat.duration(timer.remainingSeconds(now).toLong()), style = MaterialTheme.typography.numeralMedium.steady)
            if (next != null) {
                Text(next, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onExtend, Modifier.size(BUTTON), colors = TextButtonDefaults.filledTonalTextButtonColors()) { Text("+30") }
                TextButton(onEnd, Modifier.size(width = 72.dp, height = BUTTON), colors = TextButtonDefaults.filledTextButtonColors()) { Text(tr("Weiter", "Continue")) }
            }
        }
    }
}

@Composable
private fun ExercisesPage(workout: WatchWorkout, current: WatchExercise?, onSelect: (WatchExercise) -> Unit) = WatchList {
    item { ListHeader { Text(tr("Übungen", "Exercises")) } }
    items(workout.exercises, key = { it.id }) { e ->
        val done = e.sets.count { it.done }
        val complete = done == e.sets.size
        Button(
            onClick = { onSelect(e) },
            modifier = Modifier.fillMaxWidth(),
            colors = if (e.id == current?.id && !complete) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
            secondaryLabel = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (complete) Icon(Icons.Filled.Check, tr("Erledigt", "Done"), Modifier.padding(end = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Text(tr("$done von ${e.sets.size} Sätzen", "$done of ${e.sets.size} sets"))
                }
            },
            label = { Text(e.name, maxLines = 4, overflow = TextOverflow.Ellipsis) },
        )
    }
}

/** Sätze einer Übung. Erledigte lassen sich antippen und ändern. */
@Composable
private fun ExerciseSets(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise,
    bpm: Int?,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onEdit: (WatchSet, Double, Int, Int?) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val set = editing?.let(exercise::set)?.takeIf { it.done }
    BackHandler { if (set != null) editing = null else onBack() }
    if (set != null) {
        SetInput(state, workout, exercise, set, bpm) { s, weight, reps, rir ->
            editing = null
            onEdit(s, weight, reps, rir)
        }
        return
    }
    WatchList {
        item { ListHeader { Text(exercise.name, maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
        items(exercise.sets.filter { it.done }, key = { it.id }) { done ->
            FilledTonalButton(
                onClick = { editing = done.id },
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Filled.Edit, tr("Ändern", "Change")) },
                secondaryLabel = { Text(setLabel(exercise, done)) },
                label = { Text(load(done, state.unit)) },
            )
        }
        WatchFlow.nextSet(exercise)?.let { next ->
            item { Button(onNext, Modifier.fillMaxWidth(), secondaryLabel = { Text(setLabel(exercise, next)) }, label = { Text(tr("Weiter", "Continue")) }) }
        }
        item { FilledTonalButton(onBack, Modifier.fillMaxWidth(), label = { Text(tr("Zurück", "Back")) }) }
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
        item { ListHeader { Text(TimeFormat.duration((now - workout.startedAtMs) / 1000), style = MaterialTheme.typography.titleMedium.steady) } }
        if (undoLabel != null) item {
            FilledTonalButton(onUndo, Modifier.fillMaxWidth(), icon = { Icon(Icons.AutoMirrored.Filled.Undo, null) }, label = { Text(undoLabel) })
        }
        item { SwitchButton(workout.restEnabled, onRest, Modifier.fillMaxWidth(), label = { Text(tr("Pausentimer", "Rest timer")) }) }
        item {
            FilledTonalButton(onLocker, Modifier.fillMaxWidth(), secondaryLabel = { Text(workout.locker ?: tr("Nicht eingetragen", "Not entered")) }, label = { Text(tr("Spindnummer", "Locker number")) })
        }
        item { Button({ confirm = true }, Modifier.fillMaxWidth(), label = { Text(tr("Training beenden", "Finish workout")) }) }
        if (waiting > 0) item { Hint(waitingText(waiting)) }
    }
    AlertDialog(
        visible = confirm,
        onDismissRequest = { confirm = false },
        confirmButton = { AlertDialogDefaults.ConfirmButton({ confirm = false; onFinish() }) },
        title = { Text(tr("Training beenden?", "Finish workout?"), textAlign = TextAlign.Center) },
        text = { Text(tr("Offene Sätze werden nicht gespeichert.", "Open sets are not saved."), textAlign = TextAlign.Center) },
    )
}

/** Ziffernfeld. Buchstaben sind selten, dafür gibt es das Handy. [onDone] bekommt null, wenn nichts geändert wurde. */
@Composable
private fun LockerPad(initial: String, onDone: (String?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    BackHandler { onDone(null) }
    FixedScreen(showTime = false) {
        Column(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text.ifEmpty { tr("Spindnummer?", "Locker number?") }, maxLines = 1,
                style = if (text.isEmpty()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                color = if (text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
            listOf("123", "456", "789", "<0>").forEach { row ->
                Row(Modifier.weight(1f)) {
                    row.forEach { key ->
                        val size = Modifier.width(KEY_WIDTH).fillMaxHeight()
                        when (key) {
                            '<' -> TextButton({ text = text.dropLast(1) }, size, enabled = text.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Backspace, tr("Löschen", "Delete"), Modifier.size(20.dp)) }
                            '>' -> Box(size, contentAlignment = Alignment.CenterStart) {
                                val done = { onDone(text.takeIf { it != initial }) }
                                // Etwas zur Mitte gerückt, sonst schneidet der runde Rand den Knopf an.
                                if (text.isEmpty()) TextButton(done, Modifier.width(42.dp).fillMaxHeight()) {
                                    Text(tr("Ohne", "None"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                } else TextButton(done, Modifier.size(38.dp), colors = TextButtonDefaults.filledTextButtonColors()) {
                                    Icon(Icons.Filled.Check, "OK", Modifier.size(22.dp))
                                }
                            }
                            else -> TextButton({ text = (text + key).take(12) }, size) { Text(key.toString(), style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                }
            }
        }
    }
}

private val KEY_WIDTH = 54.dp

@Composable
private fun FinishedScreen(finished: WatchFinished, unit: WeightUnit, onDismiss: () -> Unit) = FixedScreen {
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val minutes = (finished.endedAtMs - finished.startedAtMs) / 60_000
        val summary = tr("$minutes Min. · ${finished.workingSets} Sätze\n${unit.formatTonnage(finished.tonnageKg)}", "$minutes min · ${finished.workingSets} sets\n${unit.formatTonnage(finished.tonnageKg)}")
        val locker = finished.locker
        if (locker != null) {
            Text(tr("Deine Spindnummer", "Your locker number"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                locker, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (locker.length <= 4) MaterialTheme.typography.numeralExtraLarge else MaterialTheme.typography.numeralSmall,
            )
        } else {
            Text(tr("Geschafft!", "Done!"), style = MaterialTheme.typography.titleLarge)
        }
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    EdgeButton(onDismiss, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text(tr("Fertig", "Done")) }
}
