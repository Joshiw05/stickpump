package de.gymtracker.wear

import de.gymtracker.core.i18n.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clip
import androidx.wear.compose.foundation.LocalReduceMotion
import de.gymtracker.core.watch.removeSet
import de.gymtracker.core.watch.canRemove
import de.gymtracker.core.watch.WatchIds
import de.gymtracker.core.watch.addSet
import de.gymtracker.core.watch.WorkoutVitals
import kotlin.math.roundToInt
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import de.gymtracker.core.watch.WatchCardio
import de.gymtracker.core.watch.WatchCardioLog
import de.gymtracker.core.watch.WatchCardioRun
import de.gymtracker.core.watch.changeCardio
import de.gymtracker.core.watch.discardCardio
import de.gymtracker.core.watch.doneSets
import de.gymtracker.core.watch.edit
import de.gymtracker.core.watch.endRest
import de.gymtracker.core.watch.exercise
import de.gymtracker.core.watch.extendRest
import de.gymtracker.core.watch.finish
import de.gymtracker.core.watch.log
import de.gymtracker.core.watch.reopen
import de.gymtracker.core.watch.saveCardio
import de.gymtracker.core.watch.set
import de.gymtracker.core.watch.setLocker
import de.gymtracker.core.watch.setRestEnabled
import de.gymtracker.core.watch.start
import de.gymtracker.core.watch.startCardio
import de.gymtracker.core.watch.stopCardio
import de.gymtracker.core.workout.CardioMath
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

/** Wiederholungszähler (Beta). */
data class RepCounting(val enabled: Boolean, val count: RepCount?, val onEnable: (Boolean) -> Unit)

/** null = die Uhr hat kein Gyroskop. */
private val LocalRepCounting = compositionLocalOf<RepCounting?> { null }

@Composable
fun WatchUi(client: WatchClient, bpm: Int?, vitals: WorkoutVitals?, cardio: CardioLive, offer: UpdateOffer?, update: Update, counting: RepCounting? = null) =
    CompositionLocalProvider(LocalRepCounting provides counting) { WatchContent(client, bpm, vitals, cardio, offer, update) }

@Composable
private fun WatchContent(client: WatchClient, bpm: Int?, vitals: WorkoutVitals?, cardio: CardioLive, offer: UpdateOffer?, update: Update) {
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
            workout != null && client.cardio?.workout == workout.startedAtMs -> CardioScreen(workout, client.cardio!!, cardio, bpm, update)
            workout != null -> WorkoutPages(client, state, workout, bpm, vitals, waiting = client.outbox.size, askLocker = startedHere == workout.startedAtMs, update)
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

private const val PAGE_STATUS = 0
private const val PAGE_SET = 1
private const val PAGE_EXERCISES = 2
private const val PAGE_CONTROLS = 3

/** Vier Seiten zum Wischen: Zeit und Körperdaten, Satz (oder Pause, Startseite), Übungen, Steuerung. */
@Composable
private fun WorkoutPages(client: WatchClient, state: WatchState, workout: WatchWorkout, bpm: Int?, vitals: WorkoutVitals?, waiting: Int, askLocker: Boolean, update: Update) {
    val pager = rememberPagerState(PAGE_SET) { 4 }
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(workout.startedAtMs) { mutableStateOf<Long?>(null) }
    var undo by remember(workout.startedAtMs) { mutableStateOf<WatchUndo?>(null) }
    var opened by rememberSaveable(workout.startedAtMs) { mutableStateOf<Long?>(null) }
    // Der neue Satz hängt hinten an, alles andere bleibt, wo es ist.
    val add = { e: WatchExercise ->
        if (selected == null) selected = WatchFlow.current(workout, selected)?.id
        update { it.addSet(e, nowMs()) }
    }
    // Geändertes Gewicht je Übung (Plan zu neu): gilt auch für die nächsten Sätze, für die der Plan dasselbe vorgesehen hatte.
    val changed = remember(workout.startedAtMs) { mutableStateMapOf<Long, Pair<Double, Double>>() }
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
    val startCardio = { e: WatchExercise ->
        opened = null
        selected = e.id
        update { it.startCardio(e, nowMs()) }
    }
    opened?.let(workout::exercise)?.let { e ->
        if (e.cardio != null) {
            BackHandler { opened = null }
            return CardioStart(e) { startCardio(e) }
        }
        ExerciseSets(
            state, workout, e, bpm, changed,
            onBack = { opened = null },
            onAdd = { add(e) },
            removable = { client.canRemove(e, it) },
            onRemove = { set -> update { it.removeSet(e, set) } },
            onNext = {
                selected = e.id
                opened = null
                scope.launch { pager.scrollToPage(PAGE_SET) }
            },
            onEdit = { set, type, weight, reps, rir -> update { it.edit(e, set, weight, reps, rir, nowMs(), type) } },
        )
        return
    }
    val exercise = WatchFlow.current(workout, selected)
    // Die Seitenpunkte blenden sich aus, sonst liegen sie auf dem Knopf am unteren Rand.
    HorizontalPagerScaffold(pager, pageIndicatorAnimationSpec = PagerScaffoldDefaults.FadeOutAnimationSpec) {
        HorizontalPager(pager) { page ->
            when (page) {
                PAGE_STATUS -> StatusPage(workout, bpm, vitals)
                PAGE_SET -> SetPage(
                    state, workout, exercise, bpm, changed,
                    onLog = { e, set, type, weight, reps, rir ->
                        update { client ->
                            client.log(e, set, weight, reps, rir, nowMs(), type).also { after ->
                                val view = after.view()
                                val next = view?.workout?.let { WatchFlow.afterSet(view, it, set.id, nowMs()).nextExercise }
                                selected = next ?: e.id
                            }
                        }
                        undo = WatchUndo(workout.startedAtMs, e.id, set.id)
                    },
                    onExtendRest = { update { it.extendRest(30, nowMs()) } },
                    onEndRest = { update { it.endRest() } },
                    onFinish = { scope.launch { pager.animateScrollToPage(PAGE_CONTROLS) } },
                    onStartCardio = startCardio,
                    onAdd = add,
                )
                PAGE_EXERCISES -> ExercisesPage(workout, exercise, onAdd = add) { e ->
                    // Schon Sätze gemacht oder hinzugefügt: erst die Liste zeigen, dort lassen sie sich ändern oder entfernen.
                    if (e.cardio != null || e.sets.any { it.done || WatchIds.isAdded(it.id) }) opened = e.id else {
                        selected = e.id
                        scope.launch { pager.animateScrollToPage(PAGE_SET) }
                    }
                }
                else -> ControlsPage(
                    workout, waiting,
                    // Der letzte offene Satz der Übung, an der man gerade ist.
                    remove = exercise?.let { e -> e.sets.lastOrNull { !it.done && client.canRemove(e, it) }?.let { e to it } },
                    onRemove = { e, set -> update { it.removeSet(e, set) } },
                    undoLabel = undo?.takeIf { u -> workout.done(u) }?.let { tr("Letzten Satz zurücknehmen", "Undo last set") },
                    onUndo = {
                        undo?.let { u ->
                            update { it.reopen(u) }
                            selected = u.exercise
                        }
                        undo = null
                        scope.launch { pager.animateScrollToPage(PAGE_SET) }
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

/** Was die Satzseite zeigt. Ein eigener Wert, damit das alte Bild beim Übergang stehen bleibt. */
private data class SetView(val exercise: WatchExercise?, val set: WatchSet?, val rest: WatchRest?, val place: String)

@Composable
private fun SetPage(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise?,
    bpm: Int?,
    changed: MutableMap<Long, Pair<Double, Double>>,
    onLog: (WatchExercise, WatchSet, SetType, Double, Int, Int?) -> Unit,
    onExtendRest: () -> Unit,
    onEndRest: () -> Unit,
    onFinish: () -> Unit,
    onStartCardio: (WatchExercise) -> Unit,
    onAdd: (WatchExercise) -> Unit,
) {
    val now = if (workout.rest == null) 0 else tickingNow()
    val rest = workout.rest?.takeIf { it.endAtMs > now }
    val set = exercise?.let(WatchFlow::nextSet)
    // Über die Stelle statt die ID: Nach einem Start ohne Handy ändern sich die IDs.
    val view = SetView(exercise, set, rest, if (rest != null) "rest" else "${workout.exercises.indexOf(exercise)}/${exercise?.sets?.indexOf(set)}/${exercise?.cardio?.logs?.size}")
    val still = LocalReduceMotion.current
    AnimatedContent(
        view,
        contentKey = { it.place },
        transitionSpec = {
            if (still) EnterTransition.None togetherWith ExitTransition.None
            else (slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(tween(140)) { -it / 4 } + fadeOut(tween(100)))
        },
        label = "set",
    ) { shown ->
        // Das ausblendende Bild nimmt keine Eingaben mehr an, sonst zählte ein Doppeltipp denselben Satz zweimal.
        val live = shown.place == view.place
        SetContent(state, workout, shown, now, bpm, changed, { e, s, t, w, r, rir -> if (live) onLog(e, s, t, w, r, rir) }, onExtendRest, onEndRest, onFinish, onStartCardio, onAdd)
    }
}

@Composable
private fun SetContent(
    state: WatchState,
    workout: WatchWorkout,
    view: SetView,
    now: Long,
    bpm: Int?,
    changed: MutableMap<Long, Pair<Double, Double>>,
    onLog: (WatchExercise, WatchSet, SetType, Double, Int, Int?) -> Unit,
    onExtendRest: () -> Unit,
    onEndRest: () -> Unit,
    onFinish: () -> Unit,
    onStartCardio: (WatchExercise) -> Unit,
    onAdd: (WatchExercise) -> Unit,
) {
    val (exercise, set, rest) = view
    when {
        rest != null -> RestScreen(rest, now, bpm, next = if (exercise?.cardio != null && WatchFlow.isOpen(exercise)) exercise.name else if (exercise == null || set == null) null else "${exercise.name}\n${setLabel(exercise, set)} · ${load(set, state.unit)}", onExtendRest, onEndRest)
        exercise == null -> Message(tr("Noch keine Übung", "No exercise yet"), tr("Füge auf dem Handy eine hinzu.", "Add one on your phone."))
        exercise.cardio != null && WatchFlow.isOpen(exercise) -> CardioStart(exercise) { onStartCardio(exercise) }
        set == null -> FixedScreen { Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(tr("Alles erledigt", "All done"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Button(onClick = onFinish, label = { Text(tr("Beenden", "Stop")) })
            if (exercise.cardio == null) FilledTonalButton({ onAdd(exercise) }, icon = { Icon(Icons.Filled.Add, null) }, label = { Text(tr("Satz", "Set")) })
        } }
        else -> SetInput(state, workout, exercise, set, bpm, changed) { s, type, weight, reps, rir -> onLog(exercise, s, type, weight, reps, rir) }
    }
}

private fun typeLabel(type: SetType): String = when (type) {
    SetType.WORKING -> tr("Arbeitssatz", "Working set")
    SetType.WARMUP -> tr("Aufwärmen", "Warm-up")
    SetType.DROP -> tr("Drop-Satz", "Drop set")
}

private fun setLabel(exercise: WatchExercise, set: WatchSet): String = when {
    set.type != SetType.WORKING -> typeLabel(set.type)
    else -> exercise.sets.filter { it.type == SetType.WORKING }.let { tr("Satz ${it.indexOf(set) + 1}/${it.size}", "Set ${it.indexOf(set) + 1}/${it.size}") }
}

private fun load(set: WatchSet, unit: WeightUnit) =
    if (set.weightKg > 0) "${unit.display(set.weightKg)} ${unit.symbol} × ${set.reps}" else "${set.reps} " + tr("Wdh.", "reps")

@Composable
private fun SetInput(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise,
    set: WatchSet,
    bpm: Int?,
    changed: MutableMap<Long, Pair<Double, Double>>,
    onLog: (WatchSet, SetType, Double, Int, Int?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Über die Stelle statt die ID: Nach einem Start ohne Handy ändern sich die IDs, die Eingabe soll bleiben.
    val place = "${workout.exercises.indexOf(exercise)}/${exercise.sets.indexOf(set)}/${set.weightKg}/${set.reps}"
    var weight by remember(place) { mutableStateOf(changed[exercise.exerciseId]?.takeIf { !set.done && set.type == SetType.WORKING && it.first == set.weightKg }?.second ?: set.weightKg) }
    var type by remember(place) { mutableStateOf(set.type) }
    // Von Hand geändert gilt vor gezählt, gezählt vor geplant.
    var typedReps by remember(place) { mutableStateOf<Int?>(null) }
    val counted = LocalRepCounting.current?.takeIf { it.enabled && !set.done }?.count?.takeIf { it.doneSets == workout.doneSets }?.reps
    val reps = typedReps ?: counted ?: set.reps
    var ask by remember(place) { mutableStateOf<Ask?>(null) }
    fun log(rir: Int?) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (!set.done && type == SetType.WORKING && set.type == type) changed[exercise.exerciseId] = set.weightKg to weight
        onLog(set, type, weight, reps, rir)
    }
    val unit = state.unit
    when (ask) {
        Ask.RIR -> return RirScreen(set.rir, onBack = { ask = null }, onPick = ::log)
        Ask.TYPE -> return TypeScreen(type, onBack = { ask = null }) { type = it; ask = null }
        Ask.WEIGHT -> return NumberPad("${unit.display(weight)} ${unit.symbol}", decimal = true) { text ->
            text?.let(unit::parse)?.let { weight = it }
            ask = null
        }
        Ask.REPS -> return NumberPad("$reps ${tr("Wdh.", "Reps")}", decimal = false) { text ->
            text?.toIntOrNull()?.let { typedReps = it.coerceIn(0, 100) }
            ask = null
        }
        null -> Unit
    }
    FixedScreen {
        Column(Modifier.fillMaxSize().padding(top = 18.dp, bottom = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(CircleShape).clickable(onClickLabel = tr("Satzart ändern", "Change set type")) { ask = Ask.TYPE }.padding(start = 8.dp, top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (type == set.type) setLabel(exercise, set) else typeLabel(type), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Pulse(bpm)
            }
            Text(
                exercise.name, Modifier.fillMaxWidth(0.78f).basicMarquee(), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, textAlign = TextAlign.Center,
            )
            Stepper(
                value = if (weight > 0) unit.display(weight) else "–", unit = unit.symbol, name = tr("Gewicht", "Weight"), Modifier.weight(1f), onType = { ask = Ask.WEIGHT },
                onStep = { up -> weight = WatchFlow.step(weight, up, unit) },
            )
            Stepper(value = reps.toString(), unit = if (typedReps == null && counted != null) tr("gezählt", "counted") else tr("Wdh.", "Reps"), name = tr("Wiederholungen", "Reps"), Modifier.weight(1f), onType = { ask = Ask.REPS }, onStep = { up -> typedReps = (reps + if (up) 1 else -1).coerceIn(0, 100) })
        }
        EdgeButton(
            onClick = {
                // Ab jetzt steht die Zahl fest, die Hand bewegt sich weiter.
                typedReps = reps
                if (state.showRir && type != SetType.WARMUP) ask = Ask.RIR else log(set.rir)
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            enabled = reps > 0,
            buttonSize = EdgeButtonSize.ExtraSmall,
        ) { Icon(Icons.Filled.Check, tr("Satz erledigt", "Set done")) }
    }
}

/** Was die Satzeingabe gerade auf einer eigenen Seite abfragt. */
private enum class Ask { WEIGHT, REPS, TYPE, RIR }

@Composable
private fun TypeScreen(current: SetType, onBack: () -> Unit, onPick: (SetType) -> Unit) {
    BackHandler(onBack = onBack)
    FixedScreen {
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Satzart", "Set type"), style = MaterialTheme.typography.labelMedium)
            SetType.entries.forEach { type ->
                Button(
                    { onPick(type) }, Modifier.weight(1f).fillMaxWidth(),
                    colors = if (type == current) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                ) { Text(typeLabel(type), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }
            }
        }
    }
}

private fun cardioLine(cardio: WatchCardio): String =
    cardio.logs.lastOrNull()?.let(::logLine) ?: cardio.targetMinutes?.let { tr("Ziel $it min", "Target $it min") } ?: "Cardio"

private fun logLine(log: WatchCardioLog) =
    listOfNotNull(TimeFormat.duration(log.durationSeconds.toLong()), log.distanceMeters?.let { CardioMath.kilometers(it) + " km" }).joinToString(" · ")

/** Vor dem Start. Schon eingetragene Einheiten stehen darunter, eine weitere ist möglich. */
@Composable
private fun CardioStart(exercise: WatchExercise, onStart: () -> Unit) = FixedScreen {
    val cardio = exercise.cardio ?: return@FixedScreen
    Column(
        Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text("Cardio", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(exercise.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(cardioLine(cardio), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
    EdgeButton(onStart, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.Small) { Icon(Icons.Filled.PlayArrow, tr("Cardio starten", "Start cardio")) }
}

/** Laufende Einheit mit Zeit, Distanz und Puls, nach dem Stoppen die Bestätigung. */
@Composable
private fun CardioScreen(workout: WatchWorkout, run: WatchCardioRun, live: CardioLive, bpm: Int?, update: Update) {
    val exercise = workout.exercise(run.exercise)
    val name = exercise?.name ?: CardioMath.label(run.activity)
    run.stopped?.let { return CardioReview(name, it, update) }
    val seconds = (tickingNow() - run.startedAtMs).coerceAtLeast(0) / 1000
    // Als Zustand, siehe [RestScreen].
    val elapsed by rememberUpdatedState(seconds)
    var confirm by remember { mutableStateOf(false) }
    // Zurück darf eine laufende Einheit nicht beenden.
    BackHandler { }
    FixedScreen {
        exercise?.cardio?.targetMinutes?.let { target ->
            CircularProgressIndicator(progress = { (elapsed / (target * 60f)).coerceAtMost(1f) }, modifier = Modifier.fillMaxSize().padding(2.dp))
        }
        Column(
            Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(name, Modifier.fillMaxWidth(0.8f).basicMarquee(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, textAlign = TextAlign.Center)
            Text(TimeFormat.duration(seconds), style = MaterialTheme.typography.numeralMedium.steady)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Fact("km", live.distanceMeters?.let(CardioMath::kilometers))
                Fact(tr("Puls", "HR"), bpm?.takeIf { it > 0 }?.toString())
                Fact("kcal", live.kcal?.toString())
            }
        }
        EdgeButton({ confirm = true }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.Small) { Icon(Icons.Filled.Stop, tr("Cardio stoppen", "Stop cardio")) }
    }
    AlertDialog(
        visible = confirm,
        onDismissRequest = { confirm = false },
        confirmButton = { AlertDialogDefaults.ConfirmButton({ confirm = false; update { it.stopCardio(live.distanceMeters, live.kcal, nowMs()) } }) },
        title = { Text(tr("Cardio stoppen?", "Stop cardio?"), textAlign = TextAlign.Center) },
    )
}

/** Dauer und Distanz lassen sich vor dem Speichern berichtigen: Am Gerät steht oft ein genauerer Wert als auf der Uhr. */
@Composable
private fun CardioReview(name: String, log: WatchCardioLog, update: Update) {
    var typing by remember { mutableStateOf<CardioField?>(null) }
    var discard by remember { mutableStateOf(false) }
    val km = log.distanceMeters?.let(CardioMath::kilometers) ?: "–"
    when (typing) {
        CardioField.MINUTES -> return NumberPad(TimeFormat.duration(log.durationSeconds.toLong()) + " min", decimal = false) { text ->
            text?.toIntOrNull()?.takeIf { it > 0 }?.let { m -> update { c -> c.changeCardio { it.copy(durationSeconds = m * 60) } } }
            typing = null
        }
        CardioField.KILOMETERS -> return NumberPad("$km km", decimal = true) { text ->
            if (text != null) update { c -> c.changeCardio { it.copy(distanceMeters = CardioMath.parsePositive(text)?.times(1000)) } }
            typing = null
        }
        null -> Unit
    }
    BackHandler { discard = true }
    FixedScreen {
        Column(
            Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 50.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(name, Modifier.fillMaxWidth(0.75f).basicMarquee(), style = MaterialTheme.typography.titleSmall, maxLines = 1, textAlign = TextAlign.Center)
            ReviewRow(TimeFormat.duration(log.durationSeconds.toLong()), "min", tr("Dauer eintippen", "Type duration"), Modifier.weight(1f)) { typing = CardioField.MINUTES }
            ReviewRow(km, "km", tr("Distanz eintippen", "Type distance"), Modifier.weight(1f)) { typing = CardioField.KILOMETERS }
        }
        EdgeButton({ update { it.saveCardio() } }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Icon(Icons.Filled.Check, tr("Cardio speichern", "Save cardio")) }
    }
    AlertDialog(
        visible = discard,
        onDismissRequest = { discard = false },
        confirmButton = { AlertDialogDefaults.ConfirmButton({ discard = false; update { it.discardCardio() } }) },
        title = { Text(tr("Einheit verwerfen?", "Discard session?"), textAlign = TextAlign.Center) },
    )
}

private enum class CardioField { MINUTES, KILOMETERS }

@Composable
private fun ReviewRow(value: String, unit: String, action: String, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(onClickLabel = action, onClick = onClick).wrapContentHeight(),
    horizontalArrangement = Arrangement.Center,
) {
    Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.numeralSmall.steady, maxLines = 1)
    Spacer(Modifier.width(4.dp))
    Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Trainingszeit und Körperdaten. */
@Composable
private fun StatusPage(workout: WatchWorkout, bpm: Int?, vitals: WorkoutVitals?) {
    val now = tickingNow()
    FixedScreen {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(tr("Trainingszeit", "Workout time"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(TimeFormat.duration((now - workout.startedAtMs) / 1000), style = MaterialTheme.typography.numeralMedium.steady)
            if (bpm == null) Hint(tr("Keine Pulsmessung", "No heart rate")) else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Favorite, tr("Puls", "Heart rate"), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(if (bpm > 0) bpm.toString() else "–", style = MaterialTheme.typography.numeralSmall.steady)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Fact("Ø", vitals?.averageBpm?.toString())
                    Fact("Max", vitals?.maxBpm?.toString())
                    Fact("kcal", vitals?.kcal?.roundToInt()?.toString())
                }
            }
        }
    }
}

@Composable
private fun Fact(name: String, value: String?) = Column(Modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value ?: "–", style = MaterialTheme.typography.titleMedium.steady)
    Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** Wert mit Minus und Plus links und rechts, weit genug auseinander zum blinden Treffen. Ein Tipp auf den Wert öffnet das Ziffernfeld. */
@Composable
private fun Stepper(value: String, unit: String, name: String, modifier: Modifier, onType: () -> Unit, onStep: (Boolean) -> Unit) {
    val small = LocalConfiguration.current.screenWidthDp < 200
    val tight = value.length > 4 || LocalConfiguration.current.screenWidthDp < 205
    Row(modifier.fillMaxWidth().padding(horizontal = if (small) 7.dp else 11.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Filled.Remove, tr("$name verringern", "Decrease $name")) { onStep(false) }
        Row(
            Modifier.weight(1f).padding(horizontal = 3.dp).heightIn(max = BUTTON).fillMaxHeight().clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(onClickLabel = tr("$name eintippen", "Type $name"), onClick = onType)
                .wrapContentHeight(),
            horizontalArrangement = Arrangement.Center,
        ) {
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
    // Der Ring merkt sich den ersten Lambda-Ausdruck, darum liest er den Stand als Zustand.
    val left by rememberUpdatedState(1f - timer.progress(now))
    FixedScreen {
        CircularProgressIndicator(progress = { left }, modifier = Modifier.fillMaxSize().padding(2.dp))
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
private fun ExercisesPage(workout: WatchWorkout, current: WatchExercise?, onAdd: (WatchExercise) -> Unit, onSelect: (WatchExercise) -> Unit) = WatchList {
    item { ListHeader { Text(tr("Übungen", "Exercises")) } }
    items(workout.exercises, key = { it.id }) { e ->
        val done = e.sets.count { it.done }
        val complete = !WatchFlow.isOpen(e)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { onSelect(e) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                colors = if (e.id == current?.id && !complete) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                secondaryLabel = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (complete) Icon(Icons.Filled.Check, tr("Erledigt", "Done"), Modifier.padding(end = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                        Text(e.cardio?.let(::cardioLine) ?: tr("$done/${e.sets.size} Sätze", "$done/${e.sets.size} sets"))
                    }
                },
                label = { Text(e.name, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            )
            // Ein Satz mehr mit einem Tipp, die Satzzahl daneben zählt mit.
            if (e.cardio == null) FilledTonalIconButton({ onAdd(e) }, Modifier.size(width = 40.dp, height = BUTTON)) {
                Icon(Icons.Filled.Add, tr("Satz hinzufügen: ${e.name}", "Add set: ${e.name}"))
            }
        }
    }
}

/** Sätze einer Übung. Erledigte lassen sich antippen und ändern, weitere hinzufügen. */
@Composable
private fun ExerciseSets(
    state: WatchState,
    workout: WatchWorkout,
    exercise: WatchExercise,
    bpm: Int?,
    changed: MutableMap<Long, Pair<Double, Double>>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    removable: (WatchSet) -> Boolean,
    onRemove: (WatchSet) -> Unit,
    onNext: () -> Unit,
    onEdit: (WatchSet, SetType, Double, Int, Int?) -> Unit,
) {
    var confirm by remember { mutableStateOf<Long?>(null) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val set = editing?.let(exercise::set)?.takeIf { it.done }
    BackHandler { if (set != null) editing = null else onBack() }
    if (set != null) {
        SetInput(state, workout, exercise, set, bpm, changed) { s, type, weight, reps, rir ->
            editing = null
            onEdit(s, type, weight, reps, rir)
        }
        return
    }
    WatchList {
        item { ListHeader { Text(exercise.name, maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
        items(exercise.sets.filter { it.done }, key = { it.id }) { done ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = { editing = done.id },
                    modifier = Modifier.weight(1f),
                    icon = { Icon(Icons.Filled.Edit, tr("Ändern", "Change")) },
                    secondaryLabel = { Text(setLabel(exercise, done)) },
                    label = { Text(load(done, state.unit)) },
                )
                // Ein erledigter Satz ist erst beim zweiten Tipp weg.
                if (removable(done)) FilledTonalIconButton({ if (confirm == done.id) onRemove(done) else confirm = done.id }, Modifier.size(width = 40.dp, height = BUTTON)) {
                    if (confirm == done.id) Icon(Icons.Filled.Check, tr("Wirklich entfernen: ${setLabel(exercise, done)}", "Really remove: ${setLabel(exercise, done)}"))
                    else Icon(Icons.Filled.Delete, tr("Entfernen: ${setLabel(exercise, done)}", "Remove: ${setLabel(exercise, done)}"))
                }
            }
        }
        WatchFlow.nextSet(exercise)?.let { next ->
            item { Button(onNext, Modifier.fillMaxWidth(), secondaryLabel = { Text(setLabel(exercise, next)) }, label = { Text(tr("Weiter", "Continue")) }) }
        }
        item {
            FilledTonalButton(onAdd, Modifier.fillMaxWidth(), icon = { Icon(Icons.Filled.Add, null) }, label = { Text(tr("Satz hinzufügen", "Add set")) })
        }
        exercise.sets.lastOrNull { !it.done && removable(it) }?.let { open ->
            item { FilledTonalButton({ onRemove(open) }, Modifier.fillMaxWidth(), icon = { Icon(Icons.Filled.Delete, null) }, label = { Text(tr("Satz entfernen", "Remove set")) }) }
        }
        item { FilledTonalButton(onBack, Modifier.fillMaxWidth(), label = { Text(tr("Zurück", "Back")) }) }
    }
}

@Composable
private fun ControlsPage(
    workout: WatchWorkout,
    waiting: Int,
    remove: Pair<WatchExercise, WatchSet>?,
    onRemove: (WatchExercise, WatchSet) -> Unit,
    undoLabel: String?,
    onUndo: () -> Unit,
    onRest: (Boolean) -> Unit,
    onLocker: () -> Unit,
    onFinish: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val now = tickingNow()
    val counting = LocalRepCounting.current
    WatchList {
        item { ListHeader { Text(TimeFormat.duration((now - workout.startedAtMs) / 1000), style = MaterialTheme.typography.titleMedium.steady) } }
        if (undoLabel != null) item {
            FilledTonalButton(onUndo, Modifier.fillMaxWidth(), icon = { Icon(Icons.AutoMirrored.Filled.Undo, null) }, label = { Text(undoLabel) })
        }
        if (remove != null) item {
            FilledTonalButton(
                { onRemove(remove.first, remove.second) }, Modifier.fillMaxWidth(), icon = { Icon(Icons.Filled.Delete, null) },
                secondaryLabel = { Text(remove.first.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                label = { Text(tr("Satz entfernen", "Remove set")) },
            )
        }
        item { SwitchButton(workout.restEnabled, onRest, Modifier.fillMaxWidth(), label = { Text(tr("Pausentimer", "Rest timer")) }) }
        if (counting != null) item {
            SwitchButton(
                counting.enabled, counting.onEnable, Modifier.fillMaxWidth(),
                secondaryLabel = { Text(tr("Beta, über das Handgelenk", "Beta, from wrist motion"), maxLines = 2) },
                label = { Text(tr("Wdh. zählen", "Count reps")) },
            )
        }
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
        Column(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
                                } else TextButton(done, Modifier.size(36.dp), colors = TextButtonDefaults.filledTextButtonColors()) {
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

/** Schmal genug, dass der runde Rand den OK-Knopf unten rechts nicht anschneidet. */
private val KEY_WIDTH = 50.dp

/** Ziffernfeld für Gewicht und Wiederholungen. [current] steht da, bis die erste Taste kommt. [onDone] bekommt null, wenn nichts eingetippt wurde. */
@Composable
private fun NumberPad(current: String, decimal: Boolean, onDone: (String?) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    BackHandler { onDone(null) }
    FixedScreen(showTime = false) {
        Column(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Beim Gewicht belegt das Komma den Platz der Löschtaste, sie sitzt dann hinter der Zahl.
            val erase = decimal && text.isNotEmpty()
            Row(
                if (erase) Modifier.clip(CircleShape).clickable(onClickLabel = tr("Löschen", "Delete")) { text = text.dropLast(1) }.padding(horizontal = 12.dp) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (text.isEmpty()) current else text.localComma(), maxLines = 1, style = MaterialTheme.typography.titleLarge.steady,
                    color = if (text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
                if (erase) Icon(Icons.AutoMirrored.Filled.Backspace, tr("Löschen", "Delete"), Modifier.size(20.dp))
            }
            listOf("123", "456", "789", if (decimal) ",0>" else "<0>").forEach { row ->
                Row(Modifier.weight(1f)) {
                    row.forEach { key ->
                        val size = Modifier.width(KEY_WIDTH).fillMaxHeight()
                        when (key) {
                            '<' -> TextButton({ text = text.dropLast(1) }, size, enabled = text.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Backspace, tr("Löschen", "Delete"), Modifier.size(20.dp)) }
                            '>' -> Box(size, contentAlignment = Alignment.CenterStart) {
                                TextButton({ onDone(text.ifEmpty { null }) }, Modifier.size(36.dp), colors = TextButtonDefaults.filledTextButtonColors()) { Icon(Icons.Filled.Check, "OK", Modifier.size(22.dp)) }
                            }
                            else -> TextButton({ text = WatchFlow.typed(text, key, decimal) }, size) { Text(key.toString().localComma(), style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                }
            }
        }
    }
}

private fun String.localComma() = replace(',', tr(",", ".").single())

@Composable
private fun FinishedScreen(finished: WatchFinished, unit: WeightUnit, onDismiss: () -> Unit) = FixedScreen {
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val minutes = (finished.endedAtMs - finished.startedAtMs) / 60_000
        val summary = if (finished.workingSets == 0) tr("$minutes Min.", "$minutes min") else tr("$minutes Min. · ${finished.workingSets} Sätze\n${unit.formatTonnage(finished.tonnageKg)}", "$minutes min · ${finished.workingSets} sets\n${unit.formatTonnage(finished.tonnageKg)}")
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
