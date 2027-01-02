package de.gymtracker.ui.training

import de.gymtracker.core.i18n.exercisesText
import de.gymtracker.ui.common.nestedShape
import de.gymtracker.ui.common.Reveal
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.WorkoutScreenEffects
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.SYSTEM_TIMER_SHORTCUT
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.RepType
import de.gymtracker.core.model.Rir
import de.gymtracker.core.model.SetType
import de.gymtracker.core.progression.ProgressionAction
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.appColors
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    pickedExerciseId: Long?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onClose: () -> Unit,
    viewModel: WorkoutViewModel = appViewModel(),
) {
    val full by viewModel.session.collectAsState()
    val now by viewModel.nowMs.collectAsState()
    val rest by viewModel.restTimer.collectAsState()
    val previous by viewModel.previous.collectAsState()
    val lastOrder by viewModel.lastOrder.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val message by viewModel.message.collectAsState()
    val supersetHint by viewModel.supersetHint.collectAsState()
    val revisions by viewModel.revisions.collectAsState()
    val cardioTargets by viewModel.cardioTargets.collectAsState()
    val records by viewModel.records.collectAsState()
    val ready by viewModel.ready.collectAsState()
    val deleted by viewModel.deleted.collectAsState()
    var showFinish by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<WorkoutSummary?>(null) }
    var showLocker by remember { mutableStateOf(false) }
    /** Der Dialog kam von allein: Dann bietet er an, künftig nicht mehr zu fragen. */
    var lockerPrompt by remember { mutableStateOf(false) }
    var showCardio by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    WorkoutScreenEffects()

    LaunchedEffect(pickedExerciseId) {
        if (pickedExerciseId != null) {
            viewModel.onPicked(pickedExerciseId)
            onPickedConsumed()
        }
    }

    val session = full?.session
    // Session wurde beendet oder verworfen: zurück.
    var seenSession by remember { mutableStateOf(false) }
    LaunchedEffect(session) {
        if (session != null) seenSession = true else if (seenSession && !finishing) onClose()
    }
    // Beim frischen Start einmal nach der Spindnummer fragen.
    LaunchedEffect(session?.id) {
        val sess = session ?: return@LaunchedEffect
        val fresh = (Clock.System.now() - sess.startedAt).inWholeSeconds < 120
        if (fresh && viewModel.shouldAskLocker(sess.id) && sess.lockerNumber == null && full?.exercises?.all { it.sets.none { s -> s.isCompleted } } != false) {
            viewModel.lockerAsked(sess.id)
            lockerPrompt = true
            showLocker = true
        }
    }

    val motionLookup: MotionLookupViewModel = appViewModel()
    val selectedId by viewModel.selectedId.collectAsState()

    val appSettings by viewModel.appSettings.collectAsState()
    val restOn = appSettings.restEnabledFor(session?.id)
    androidx.compose.runtime.CompositionLocalProvider(LocalShowRir provides appSettings.showRir) {
    Scaffold(
        topBar = {
            val elapsed = session?.let { (Instant.fromEpochMilliseconds(now) - it.startedAt).inWholeSeconds } ?: 0
            WorkoutTopBar(
                elapsedText = TimeFormat.duration(elapsed),
                timer = rest,
                nowMs = now,
                onClose = onClose,
                restDefault = appSettings.restSeconds,
                restEnabled = restOn,
                onRestEnabled = viewModel::setRestEnabled,
                onStartRest = { seconds -> viewModel.setDefaultRest(seconds); viewModel.startRest(seconds) },
                onAdjustRest = viewModel::adjustRest,
                onSkipRest = viewModel::stopRest,
                onFinish = { showFinish = true },
                menu = {
                    Box {
                        IconButton(onClick = { topMenu = true }) { Icon(Icons.Filled.MoreVert, tr("Weitere Aktionen zum Training", "More workout actions")) }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.workout_warmups_all)) },
                                onClick = { viewModel.addWarmupsForAll(); topMenu = false },
                            )
                            DropdownMenuItem(
                                text = { Text(session?.lockerNumber?.let { tr("Spindnummer: $it", "Locker number: $it") } ?: tr("Spindnummer eintragen", "Enter locker number")) },
                                onClick = { lockerPrompt = false; showLocker = true; topMenu = false },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.workout_add_cardio)) },
                                onClick = { showCardio = true; topMenu = false },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SnackbarHost(snackbar)
                deleted?.let {
                    de.gymtracker.ui.common.UndoToast(
                        it.message, stringResource(Res.string.session_transfer_undo),
                        onUndo = viewModel::undoDelete,
                        onTimeout = { viewModel.deleted.value = null },
                        key = it,
                    )
                }
            }
        },
        bottomBar = {
            Column {
                supersetHint?.let { hint ->
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val exercises = full?.exercises.orEmpty().sortedBy { it.sessionExercise.position }
        val cardio = full?.cardio.orEmpty()
        val currentId = WorkoutSelection.resolve(
            order = exercises.map { it.sessionExercise.id },
            doneIds = exercises.filter { isExerciseDone(it, cardio) }.map { it.sessionExercise.id }.toSet(),
            selected = selectedId,
        )
        val current = exercises.firstOrNull { it.sessionExercise.id == currentId }
        // Tastatur bleibt offen: Gewicht → Wiederholungen → nächster Satz → erster Satz der nächsten Übung.
        val focusTarget = remember { mutableStateOf<SetFocusTarget?>(null) }
        val onRepsDone: (Long) -> Unit = { setId ->
            val cur = exercises.firstOrNull { it.sessionExercise.id == currentId }
            val group = cur?.sessionExercise?.supersetGroup
            // Supersatz: abwechselnd A1, B1, A2, B2 … bis beide fertig sind; sonst nur die Sätze dieser Übung.
            val members = if (cur == null) emptyList() else if (group == null) listOf(cur) else exercises.filter { it.sessionExercise.supersetGroup == group }
            val sorted = members.map { m -> m to m.orderedSets() }
            val rounds = sorted.maxOfOrNull { it.second.size } ?: 0
            val sequence = (0 until rounds).flatMap { r -> sorted.mapNotNull { (m, sets) -> sets.getOrNull(r)?.let { m to it } } }
            val at = sequence.indexOfFirst { it.second.id == setId }
            val next = sequence.getOrNull(at + 1)
            if (at >= 0 && next != null) {
                focusTarget.value = SetFocusTarget(next.second.id, reps = false)
                if (next.first.sessionExercise.id != currentId) viewModel.select(next.first.sessionExercise.id)
            } else if (members.isNotEmpty()) {
                // Ende der Übung bzw. des Supersatzes: erster Satz der nächsten Übung.
                val lastIdx = exercises.indexOfFirst { it.sessionExercise.id == members.last().sessionExercise.id }
                val nextEx = exercises.getOrNull(lastIdx + 1)
                val first = nextEx?.orderedSets()?.firstOrNull()
                if (nextEx != null && first != null) {
                    focusTarget.value = SetFocusTarget(first.id, reps = false)
                    viewModel.select(nextEx.sessionExercise.id)
                }
            }
        }
        // Ein abgebrochener Tausch aus der Bibliothek darf nicht am nächsten Hinzufügen hängen bleiben.
        val onAdd = { viewModel.prepareSwapFromLibrary(null); onAddExercise() }
        Column(Modifier.fillMaxSize().padding(padding)) {
            ExerciseStrip(
                exercises = exercises,
                cardio = cardio,
                currentId = currentId,
                catalog = motionLookup.catalog,
                onSelect = viewModel::select,
                onAdd = onAdd,
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (current != null && current.sessionExercise.id in ready) {
                    item(key = "exercise-${current.sessionExercise.id}") {
                        ExerciseCard(
                            ex = current,
                            cardio = cardio.of(current),
                            cardioTarget = cardioTargets[current.sessionExercise.id],
                            previous = previous[current.exercise.id].orEmpty(),
                            suggestion = suggestions[current.sessionExercise.id],
                            revision = revisions[current.sessionExercise.id] ?: 0,
                            records = records,
                            supersetGroup = current.sessionExercise.supersetGroup,
                            motion = motionLookup.catalog.motionFor(current.exercise, current.primary),
                            catalog = motionLookup.catalog,
                            onPickFromLibrary = {
                                viewModel.prepareSwapFromLibrary(current.sessionExercise.id)
                                onAddExercise()
                            },
                            viewModel = viewModel,
                            focusTarget = focusTarget,
                            onRepsDone = onRepsDone,
                        )
                    }
                    if (lastOrder.isNotEmpty()) item(key = "last-order") { LastOrderCard(lastOrder, current.exercise.name) }
                } else if (full != null && current == null) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(Res.string.workout_empty_day), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = onAdd, modifier = Modifier.padding(top = 12.dp)) {
                                Icon(Icons.Filled.Add, null)
                                Text(stringResource(Res.string.workout_add_exercise), modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
                items(cardio.loose(exercises), key = { "cardio-${it.id}" }) { log ->
                    CardioCard(log, onDelete = { viewModel.deleteCardio(log) })
                }
            }
        }
    }
    }

    if (showCardio) {
        CardioDialog(
            onDismiss = { showCardio = false },
            onSave = { viewModel.addCardio(it); showCardio = false },
        )
    }

    if (showLocker) {
        LockerDialog(
            initial = session?.lockerNumber.orEmpty(),
            onSave = { viewModel.setLocker(it); showLocker = false },
            onDismiss = { showLocker = false },
            onNeverAsk = { viewModel.stopAskingLocker(); showLocker = false }.takeIf { lockerPrompt },
        )
    }
    summary?.let { sum ->
        WorkoutSummaryDialog(sum, de.gymtracker.ui.common.LocalWeightUnit.current, onDone = { summary = null; onClose() })
    }

    if (showFinish) {
        val sets = full?.exercises.orEmpty().flatMap { it.sets }
        val open = sets.count { !it.isCompleted }
        val anyDone = open < sets.size || full?.cardio.orEmpty().isNotEmpty()
        AlertDialog(
            onDismissRequest = { showFinish = false },
            title = { Text(stringResource(Res.string.workout_finish_title)) },
            text = { Text(finishText(open, anyDone)) },
            confirmButton = {
                TextButton(onClick = {
                    showFinish = false
                    finishing = true
                    viewModel.finishWithSummary { _, sum ->
                        if (sum != null) summary = sum else onClose()
                    }
                }) { Text(stringResource(Res.string.workout_finish)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showFinish = false
                        viewModel.discard { onClose() }
                    }) { Text(stringResource(Res.string.workout_discard), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { showFinish = false }) { Text(stringResource(Res.string.cancel)) }
                }
            },
        )
    }
}

/** Was beim Beenden passiert: offene Sätze entfallen, Verworfenes liegt im Papierkorb. */
fun finishText(open: Int, anyDone: Boolean): String {
    if (!anyDone) return tr("Noch kein Satz ist abgehakt. Das Training wird nicht gespeichert.", "No set is checked off yet. The workout will not be saved.")
    val sets = when (open) {
        0 -> tr("Alle Sätze sind abgehakt.", "All sets are checked off.")
        1 -> tr("1 Satz ist noch offen und wird nicht gespeichert.", "1 set is still open and will not be saved.")
        else -> tr("$open Sätze sind noch offen und werden nicht gespeichert.", "$open sets are still open and will not be saved.")
    }
    return sets + " " + tr("„Verwerfen“ legt das ganze Training für 7 Tage in den Papierkorb.", "“Discard” moves the whole workout to the trash for 7 days.")
}

/** RIR im Training anzeigen (Einstellung, Standard aus). */
private val LocalShowRir = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun SuggestionCard(s: Suggestion, onApply: () -> Unit) {
    val unit = LocalWeightUnit.current
    var expanded by remember { mutableStateOf(false) }
    val reps = s.reps.distinct().let { if (it.size == 1) "${s.sets}×${it.single()}" else s.reps.joinToString("/") }
    val weight = if (s.weightKg > 0) unit.display(s.weightKg) + " ${unit.symbol} × " else ""
    val rir = s.targetRir?.takeIf { LocalShowRir.current }?.let { " @ RIR $it" } ?: ""
    val color = when (s.action) {
        ProgressionAction.INCREASE_WEIGHT, ProgressionAction.INCREASE_REPS -> MaterialTheme.colorScheme.primary
        ProgressionAction.DECREASE_WEIGHT, ProgressionAction.DELOAD -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = { expanded = !expanded },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = if (expanded) tr("Begründung offen", "Reasoning shown") else tr("Begründung zu", "Reasoning hidden") },
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Smart Progression: ${actionLabel(s.action)}", "Smart progression: ${actionLabel(s.action)}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                    )
                    Text("$weight$reps$rir", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
                Text("ⓘ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onApply) { Text(stringResource(Res.string.workout_apply_suggestion)) }
            }
            Reveal(expanded) { Text(LocalWeightUnit.current.inText(s.reason), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

fun actionLabel(a: ProgressionAction) = when (a) {
    ProgressionAction.START -> tr("Startgewicht wählen", "Choose starting weight")
    ProgressionAction.INCREASE_WEIGHT -> tr("Gewicht erhöhen", "Increase weight")
    ProgressionAction.INCREASE_REPS -> tr("Wdh. steigern", "Add reps")
    ProgressionAction.HOLD -> tr("Halten", "Hold")
    ProgressionAction.DECREASE_WEIGHT -> tr("Gewicht reduzieren", "Reduce weight")
    ProgressionAction.DELOAD -> tr("Deload", "Deload")
    ProgressionAction.REPEAT -> tr("Wiederholen", "Repeat")
}

private val plateEquipment = setOf(
    de.gymtracker.core.model.Equipment.BARBELL,
    de.gymtracker.core.model.Equipment.EZ_BAR,
    de.gymtracker.core.model.Equipment.SMITH_MACHINE,
)

@Composable
private fun WorkoutTopBar(
    elapsedText: String,
    timer: de.gymtracker.core.workout.RestTimerState?,
    nowMs: Long,
    onClose: () -> Unit,
    restDefault: Int,
    restEnabled: Boolean,
    onRestEnabled: (Boolean) -> Unit,
    onStartRest: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit,
    onFinish: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) }
            Text(elapsedText, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.weight(1f))
            // Pausentimer mit Balken. Tippen öffnet ein kleines Menü: Dauer wählen und starten,
            // oder bei laufender Pause -15/+15 Sekunden und Überspringen. Ersetzt die frühere Leiste unten.
            val finished = timer?.isFinished(nowMs) == true
            var restMenu by remember { mutableStateOf(false) }
            var systemTimerHelp by remember { mutableStateOf(false) }
            val platform = LocalAppGraph.current.platform
            if (systemTimerHelp) AlertDialog(
                onDismissRequest = { systemTimerHelp = false },
                title = { Text(tr("Systemtimer", "System timer")) },
                text = { Text(systemTimerHelpText()) },
                confirmButton = {
                    TextButton(onClick = { platform.startSystemTimer((timer?.remainingSeconds(nowMs) ?: restDefault).coerceAtLeast(1)); systemTimerHelp = false }) { Text(tr("Starten", "Start")) }
                },
                dismissButton = { TextButton(onClick = { systemTimerHelp = false }) { Text(tr("Abbrechen", "Cancel")) } },
            )
            Box {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(nestedShape(12.dp))
                        .clickable(onClickLabel = stringResource(Res.string.workout_rest_tap), onClick = { restMenu = true })
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Timer, null, modifier = Modifier.size(18.dp))
                    Text(
                        if (!restEnabled) tr("Aus", "Off") else if (timer == null) TimeFormat.duration(restDefault.toLong()) else if (finished) stringResource(Res.string.rest_over) else TimeFormat.duration(timer.remainingSeconds(nowMs).toLong()),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (timer == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (restEnabled) LinearProgressIndicator(
                        progress = { timer?.progress(nowMs) ?: 0f },
                        modifier = Modifier.width(56.dp).height(8.dp).clip(CircleShape),
                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
                DropdownMenu(expanded = restMenu, onDismissRequest = { restMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (restEnabled) tr("Pausen ausschalten", "Turn rests off") else tr("Pausen einschalten", "Turn rests on")) },
                        onClick = { onRestEnabled(!restEnabled); if (restEnabled) restMenu = false },
                    )
                    if (!restEnabled) {
                        // Pausen aus: nur der Schalter oben.
                    } else if (timer != null && !finished) {
                        DropdownMenuItem(text = { Text("-15 s") }, onClick = { onAdjustRest(-15) })
                        DropdownMenuItem(text = { Text("+15 s") }, onClick = { onAdjustRest(15) })
                        DropdownMenuItem(text = { Text(stringResource(Res.string.rest_skip)) }, onClick = { onSkipRest(); restMenu = false })
                        if (platform.hasSystemTimer) DropdownMenuItem(
                            text = { Text(tr("Systemtimer starten (Kurzbefehl)", "Start system timer (Shortcut)")) },
                            onClick = { systemTimerHelp = true; restMenu = false },
                        )
                    } else {
                        RestDefaults.PRESETS.forEach { s ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(Res.string.rest_label) + " " + TimeFormat.duration(s.toLong()),
                                        fontWeight = if (s == restDefault) androidx.compose.ui.text.font.FontWeight.Bold else null,
                                    )
                                },
                                onClick = { onStartRest(s); restMenu = false },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(tr("Standardpause: ", "Default rest: ") + TimeFormat.duration(restDefault.toLong())) },
                            enabled = false,
                            onClick = {},
                        )
                    }
                }
            }
            Button(onClick = onFinish, modifier = Modifier.padding(horizontal = 4.dp)) { Text(stringResource(Res.string.workout_finish)) }
            menu()
        }
    }
}

@Composable
private fun ActionTile(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Column(Modifier.padding(horizontal = 2.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionTile(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) =
    ActionTile(text, icon, Modifier.weight(1f), onClick)

/** Reihenfolge der Übungen vom letzten Mal, zugeklappt nur eine Zeile. */
@Composable
fun LastOrderCard(names: List<String>, current: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    de.gymtracker.ui.common.AppCard(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Reihenfolge letztes Mal", "Order last time"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                exercisesText(names.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
        }
        Reveal(open) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { i, name ->
                    val active = name == current
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(32.dp).background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, nestedShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    ex: SessionExerciseWithSets,
    /** Eingetragene Einheiten und Zieldauer (Minuten), nur bei Cardio. */
    cardio: List<CardioLogEntity>,
    cardioTarget: Int?,
    previous: List<SetHistoryRow>,
    suggestion: Suggestion?,
    revision: Int,
    records: Map<Long, Set<de.gymtracker.core.stats.RecordType>>,
    supersetGroup: Int?,
    motion: de.gymtracker.core.machines.MotionSpec,
    catalog: de.gymtracker.data.machines.MachineCatalog,
    onPickFromLibrary: () -> Unit,
    viewModel: WorkoutViewModel,
    focusTarget: MutableState<SetFocusTarget?>,
    onRepsDone: (Long) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var showSwap by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPlates by remember { mutableStateOf(false) }
    var showInfo by remember(ex.sessionExercise.id) { mutableStateOf(false) }
    var showNotes by remember(ex.sessionExercise.id) { mutableStateOf(ex.sessionExercise.notes.isNotEmpty()) }
    val sets = ex.orderedSets()
    val unit = LocalWeightUnit.current
    val (setNo, setTotal) = currentSetNumber(ex)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (supersetGroup != null) {
                val c = WorkoutMarks.supersetColor(supersetGroup)
                Surface(color = c.copy(alpha = 0.16f), shape = nestedShape(8.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                        Text(
                            stringResource(Res.string.workout_superset_label, WorkoutMarks.supersetLetter(supersetGroup).toString()),
                            style = MaterialTheme.typography.labelMedium,
                            color = c,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
            Text(
                ex.exercise.name + (ex.sessionExercise.replacedExerciseId?.let { " ⇄" } ?: ""),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            if (cardioTarget != null && ex.exercise.isCardio) {
                Text(
                    tr("Ziel: $cardioTarget min", "Target: $cardioTarget min"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (setTotal > 0) {
                Text(
                    stringResource(Res.string.workout_set_of, setNo, setTotal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionTile(stringResource(Res.string.workout_chip_info), Icons.Filled.BarChart) { showInfo = true }
            ActionTile(stringResource(Res.string.workout_chip_swap), Icons.Filled.SwapHoriz) { viewModel.loadAlternatives(ex.sessionExercise.id); showSwap = true }
            if (!ex.exercise.isCardio) ActionTile(tr("Verlauf", "History"), Icons.Filled.History) { viewModel.loadHistory(ex.exercise.id); showHistory = true }
            ActionTile(stringResource(Res.string.workout_chip_note), Icons.Filled.EditNote) { showNotes = !showNotes }
                Box(Modifier.weight(1f)) {
                    ActionTile(stringResource(Res.string.workout_chip_more), Icons.Filled.MoreHoriz, Modifier.fillMaxWidth()) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (ex.exercise.isCardio) {
                            // Cardio kennt keine Supersätze.
                        } else if (ex.sessionExercise.supersetGroup == null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.workout_superset_link)) },
                                onClick = { viewModel.linkSuperset(ex.sessionExercise.id); menu = false },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.workout_superset_unlink)) },
                                onClick = { viewModel.unlinkSuperset(ex.sessionExercise.id); menu = false },
                            )
                        }
                        if (ex.exercise.equipment in plateEquipment) {
                            DropdownMenuItem(
                                text = { Text(tr("Scheibenrechner", "Plate calculator")) },
                                onClick = { showPlates = true; menu = false },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.workout_remove_exercise)) },
                            onClick = { viewModel.deleteExercise(ex.sessionExercise); menu = false },
                        )
                    }
                }
        }
        if (previous.isNotEmpty()) {
            Text(
                stringResource(Res.string.workout_last_time) + " " + previous.take(5).joinToString(" · ") {
                    "${unit.display(it.weightKg)}×${it.reps}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (suggestion != null) SuggestionCard(suggestion, onApply = { viewModel.applySuggestion(ex.sessionExercise.id) })
        if (showInfo) {
            AlertDialog(
                onDismissRequest = { showInfo = false },
                title = { Text(ex.exercise.name) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        de.gymtracker.ui.common.ExerciseDemo(
                            motion,
                            Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(nestedShape(12.dp)),
                            contentDescription = tr("Bewegungsablauf: ${ex.exercise.name}", "Movement: ${ex.exercise.name}"),
                        )
                        Text(ex.exercise.equipment.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        if (ex.exercise.instructions.isNotBlank()) Text(ex.exercise.instructions, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = { TextButton(onClick = { showInfo = false }) { Text(stringResource(Res.string.back)) } },
            )
        }
        if (showHistory) {
            val days by viewModel.history.collectAsState()
            AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text(tr("Verlauf: ", "History: ") + ex.exercise.name) },
                text = { ExerciseHistoryList(days, Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { TextButton(onClick = { showHistory = false }) { Text(tr("Schließen", "Close")) } },
            )
        }
        if (showSwap) {
            val options by viewModel.alternatives.collectAsState()
            AlertDialog(
                onDismissRequest = { showSwap = false },
                title = { Text(stringResource(Res.string.workout_swap_title, ex.exercise.name)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!options.loaded) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
                        }
                        options.devices?.let { d ->
                            // Gleiche Übung, anderes Gerät: wie ein Attachment als Zusatz wählbar.
                            Text(tr("Gerät (optional)", "Machine (optional)"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                de.gymtracker.ui.common.FilterChip(
                                    selected = d.neutral?.exercise?.id == ex.exercise.id,
                                    onClick = { showSwap = false; if (d.neutral?.exercise?.id != ex.exercise.id) viewModel.swapToNeutral(ex.sessionExercise.id, d) },
                                    label = { Text(tr("Beliebige Maschine", "Any machine")) },
                                )
                                d.brands.forEach { (label, b) ->
                                    de.gymtracker.ui.common.FilterChip(
                                        selected = b.exercise.id == ex.exercise.id,
                                        onClick = { showSwap = false; if (b.exercise.id != ex.exercise.id) viewModel.swap(ex.sessionExercise.id, b.exercise.id) },
                                        label = { Text(label, maxLines = 2) },
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            Text(tr("Andere Übung", "Other exercise"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        if (options.loaded && options.others.isEmpty()) {
                            Text(stringResource(Res.string.workout_swap_none), style = MaterialTheme.typography.bodyMedium)
                        }
                        options.others.forEach { o ->
                            Column {
                                TextButton(
                                    onClick = { showSwap = false; viewModel.swapToNeutral(ex.sessionExercise.id, o) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    val altMotion = remember(o) { de.gymtracker.data.machines.MachineVariants.shown(catalog, o).let { catalog.motionFor(it.exercise, it.primary) } }
                                    Box(
                                        Modifier.padding(end = 10.dp).size(48.dp).clip(nestedShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) { de.gymtracker.ui.common.ExerciseDemo(altMotion, Modifier.fillMaxSize(), animate = false) }
                                    Column(Modifier.weight(1f)) {
                                        Text(o.title)
                                        Text(
                                            o.preview.exercise.equipment.label + if (o.brands.isNotEmpty()) tr(" · beliebiges Gerät", " · any machine") else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (o.brands.isNotEmpty()) {
                                    androidx.compose.foundation.layout.FlowRow(
                                        Modifier.padding(start = 70.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        o.brands.forEach { (label, b) ->
                                            de.gymtracker.ui.common.AssistChip(
                                                onClick = { showSwap = false; viewModel.swap(ex.sessionExercise.id, b.exercise.id) },
                                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSwap = false; onPickFromLibrary() }) { Text(stringResource(Res.string.workout_swap_library)) }
                },
                dismissButton = { TextButton(onClick = { showSwap = false }) { Text(stringResource(Res.string.cancel)) } },
            )
        }
        if (showPlates) {
            PlateCalculatorDialog(
                equipment = ex.exercise.equipment,
                initialKg = sets.lastOrNull { it.weightKg > 0 }?.weightKg ?: 0.0,
                onDismiss = { showPlates = false },
            )
        }
        // Notiz und Folgendes in einer Spalte: Der Abstand gehört zur Notiz und klappt mit ihr auf und zu.
        Column {
        Reveal(showNotes) {
            var notes by remember(ex.sessionExercise.id) { mutableStateOf(ex.sessionExercise.notes) }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; viewModel.updateExerciseNotes(ex.sessionExercise, it) },
                label = { Text(stringResource(Res.string.exercise_notes)) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
        }
        if (ex.exercise.isCardio) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var logCardio by remember(ex.sessionExercise.id) { mutableStateOf(false) }
            cardio.forEach { log -> key(log.id) { CardioCard(log, onDelete = { viewModel.deleteCardio(log) }) } }
            Button(onClick = { logCardio = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (cardio.isEmpty()) tr("Eintragen", "Log") else tr("Weitere Einheit eintragen", "Log another"))
            }
            if (logCardio) CardioDialog(
                onDismiss = { logCardio = false },
                onSave = { viewModel.addCardio(it); logCardio = false },
                exercise = ex.exercise,
                targetMinutes = cardioTarget,
            )
        }
        }
        // Abgehakte Sätze gibt es bei Cardio nie, die Tabelle entfällt.
        if (ex.exercise.isCardio) return@Column
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            de.gymtracker.ui.common.Nested(22.dp, 8.dp) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetHeader()
                    var workingIndex = 0
                    val activeId = sets.firstOrNull { !it.isCompleted }?.id
                    sets.forEach { set ->
                        val label = when (set.setType) {
                            SetType.WARMUP -> "W"
                            SetType.DROP -> "D"
                            SetType.WORKING -> (++workingIndex).toString()
                        }
                        val auto = if (set.setType == SetType.WORKING) previous.filter { it.setType == SetType.WORKING }.getOrNull(workingIndex - 1) else null
                        key(set.id, revision) { SetRow(set, label, set.id == activeId, auto, records[set.id].orEmpty(), viewModel, focusTarget, onRepsDone) }
                    }
                    TextButton(onClick = { viewModel.addSet(ex.sessionExercise.id) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, null)
                        Text(stringResource(Res.string.workout_add_set), modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}

/** Welches Feld als Nächstes den Fokus bekommen soll (Gewicht oder Wiederholungen eines Satzes). */
private data class SetFocusTarget(val setId: Long, val reps: Boolean)

private val SET_WIDTH = 40.dp
private val RIR_WIDTH = 48.dp
private val CHECK_WIDTH = 48.dp

/** Mit RIR-Spalte ist die Tabelle enger, "Zuletzt" lässt dann auch die Einheit weg. */
@Composable
private fun autoWidth() = if (LocalShowRir.current) 72.dp else 88.dp

@Composable
private fun SetHeader() {
    val unit = LocalWeightUnit.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        // Mittig über dem 40 dp breiten Nummernfeld, nicht über der ganzen Spalte.
        Box(Modifier.width(SET_WIDTH)) { Text(stringResource(Res.string.set_col_set), style = style, color = color, modifier = Modifier.width(40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        Text(stringResource(Res.string.set_col_auto), style = style, color = color, modifier = Modifier.width(autoWidth()), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(unit.symbol, style = style, color = color, modifier = Modifier.weight(1.2f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(stringResource(Res.string.set_col_reps), style = style, color = color, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (LocalShowRir.current) {
            Row(Modifier.width(RIR_WIDTH), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.set_col_rir), style = style, color = color)
                de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.RIR, compact = true)
            }
        }
        Box(Modifier.width(CHECK_WIDTH))
    }
}

/** Dunkle, abgerundete Eingabezelle der Satztabelle. */
@Composable
private fun SetCell(
    value: String,
    onValueChange: (String) -> Unit,
    keyboard: KeyboardType,
    description: String,
    modifier: Modifier,
    placeholder: String? = null,
    focusRequester: FocusRequester? = null,
    onNext: () -> Unit = {},
) {
    de.gymtracker.ui.common.SelectAllOnFocus(value, onValueChange) { text, onText, focus -> BasicTextField(
        value = text,
        onValueChange = onText,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (focusRequester != null) ImeAction.Next else ImeAction.Default),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        textStyle = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        ),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        modifier = (if (focusRequester != null) modifier.focusRequester(focusRequester) else modifier).then(focus).semantics { contentDescription = description },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(nestedShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                // Leeres Feld: Wert vom letzten Mal grau als Hinweis (wird nicht gespeichert).
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                    )
                }
                inner()
            }
        },
    ) }
}

@Composable
private fun SetRow(
    set: LoggedSetEntity,
    label: String,
    active: Boolean,
    auto: SetHistoryRow?,
    records: Set<de.gymtracker.core.stats.RecordType>,
    vm: WorkoutViewModel,
    focusTarget: MutableState<SetFocusTarget?>,
    onRepsDone: (Long) -> Unit,
) {
    // Eingaben leben lokal, damit Tippen nicht durch Datenbank-Updates gestört wird.
    val unit = LocalWeightUnit.current
    var weight by remember(set.id, unit) { mutableStateOf(if (set.weightKg == 0.0) "" else unit.display(set.weightKg)) }
    var reps by remember(set.id) { mutableStateOf(if (set.reps == 0) "" else set.reps.toString()) }
    var partial by remember(set.id) { mutableStateOf(if (set.partialReps == 0) "" else set.partialReps.toString()) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var menu by remember { mutableStateOf(false) }
    var rirMenu by remember { mutableStateOf(false) }
    val weightFocus = remember { FocusRequester() }
    val repsFocus = remember { FocusRequester() }
    val target = focusTarget.value
    LaunchedEffect(target) {
        if (target != null && target.setId == set.id) {
            // Erst nach dem nächsten Frame, damit das Feld sicher im Layout hängt.
            androidx.compose.runtime.withFrameNanos { }
            runCatching { (if (target.reps) repsFocus else weightFocus).requestFocus() }
            if (focusTarget.value == target) focusTarget.value = null
        }
    }

    fun current() = set.copy(
        weightKg = unit.parse(weight) ?: 0.0,
        reps = NumberInput.parseReps(reps) ?: 0,
        partialReps = NumberInput.parseReps(partial) ?: 0,
        rir = rir,
    )

    val canComplete = (NumberInput.parseReps(reps) ?: 0) > 0

    val doneGreen = MaterialTheme.appColors.green
    // Abgeschlossene Sätze bekommen eine sanft eingeblendete Markierung, der Haken federt kurz nach.
    val doneTint by androidx.compose.animation.animateColorAsState(
        if (set.isCompleted) doneGreen.copy(alpha = 0.13f) else Color.Transparent,
        animationSpec = de.gymtracker.ui.common.StickMotion.ease(140),
        label = "set-done",
    )
    val checkScale = remember { androidx.compose.animation.core.Animatable(1f) }
    var wasCompleted by remember(set.id) { mutableStateOf(set.isCompleted) }
    LaunchedEffect(set.isCompleted) {
        if (set.isCompleted && !wasCompleted && !de.gymtracker.ui.common.StickMotion.reduced) {
            checkScale.snapTo(0.82f)
            checkScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 1100f))
        }
        wasCompleted = set.isCompleted
    }

    Column {
        Row(
            Modifier.fillMaxWidth().background(doneTint, nestedShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.width(SET_WIDTH)) {
                val typeColor = WorkoutMarks.setTypeColor(set.setType)
                Surface(
                    onClick = { menu = true },
                    shape = nestedShape(12.dp),
                    color = typeColor?.copy(alpha = 0.18f) ?: if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = typeColor?.let { androidx.compose.foundation.BorderStroke(1.5.dp, it) },
                    modifier = Modifier.size(40.dp).semantics { contentDescription = tr("Satz $label, Satztyp und weitere Aktionen", "Set $label, set type and more actions") },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall,
                            color = typeColor ?: if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (typeColor != null) androidx.compose.ui.text.font.FontWeight.Bold else null,
                        )
                    }
                }
                if (records.isNotEmpty() && set.isCompleted) {
                    RecordBadge(
                        records,
                        onClick = { vm.showRecordInfo(records) },
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SetType.entries.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(stringResource(setTypeLabel(t))) },
                            onClick = { vm.updateSet(current().copy(setType = t)); menu = false },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(if (set.repType == RepType.PARTIAL) Res.string.set_partial_off else Res.string.set_partial_on))
                        },
                        onClick = {
                            val toPartial = set.repType != RepType.PARTIAL
                            if (!toPartial) partial = ""
                            vm.updateSet(current().copy(repType = if (toPartial) RepType.PARTIAL else RepType.FULL, partialReps = if (toPartial) current().partialReps else 0))
                            menu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.set_add_drop)) },
                        onClick = { vm.addDropSet(current()); menu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.set_delete)) },
                        onClick = { vm.deleteSet(set); menu = false },
                    )
                }
            }
            // Auto: Leistung beim letzten Mal; Tippen übernimmt Gewicht und Wiederholungen.
            Box(
                Modifier
                    .width(autoWidth())
                    .heightIn(min = 48.dp)
                    .clip(nestedShape(12.dp))
                    .clickable(enabled = auto != null, onClickLabel = tr("Werte vom letzten Mal übernehmen", "Use values from last time")) {
                        if (auto != null) {
                            weight = unit.display(auto.weightKg)
                            reps = auto.reps.toString()
                            vm.updateSet(current())
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (auto == null) "–" else if (LocalShowRir.current) "${unit.display(auto.weightKg)}×${auto.reps}" else "${unit.display(auto.weightKg)} ${unit.symbol} × ${auto.reps}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    // Kleiner Hinweis, dass ein Tipp beide Werte übernimmt; nur solange der Satz offen ist und abweicht.
                    val differs = auto != null && (unit.parse(weight) != unit.parse(unit.display(auto.weightKg)) || NumberInput.parseReps(reps) != auto.reps)
                    if (!set.isCompleted && differs) {
                        Text(
                            stringResource(Res.string.workout_take_last),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }
            }
            SetCell(
                value = weight,
                onValueChange = { weight = it; vm.updateSet(current()) },
                keyboard = KeyboardType.Decimal,
                description = tr("Gewicht in ${unit.symbol}, Satz $label", "Weight in ${unit.symbol}, set $label"),
                modifier = Modifier.weight(1.2f),
                placeholder = auto?.let { unit.display(it.weightKg) },
                focusRequester = weightFocus,
                onNext = { repsFocus.requestFocus() },
            )
            SetCell(
                value = reps,
                onValueChange = { reps = it.filter(Char::isDigit); vm.updateSet(current()) },
                keyboard = KeyboardType.Number,
                description = tr("Wiederholungen, Satz $label", "Reps, set $label"),
                modifier = Modifier.weight(1f),
                placeholder = auto?.reps?.toString(),
                focusRequester = repsFocus,
                onNext = {
                    // Bestätigen der Wiederholungen hakt den Satz ab (Pause wie beim Haken); leere Sätze bleiben offen, fertige bleiben fertig.
                    if (canComplete && !set.isCompleted) vm.setCompleted(current(), true)
                    onRepsDone(set.id)
                },
            )
            if (LocalShowRir.current) Box(Modifier.width(RIR_WIDTH), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClickLabel = tr("RIR wählen", "Choose RIR")) { rirMenu = true }
                        .semantics {
                            contentDescription = tr("Wiederholungen in Reserve, Satz $label: ", "Reps in reserve, set $label: ") + (rir?.let { Rir.of(it).label } ?: tr("nicht gesetzt", "not set"))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(28.dp).background(rirColor(rir), CircleShape), contentAlignment = Alignment.Center) {
                        Text(rir?.let { Rir.of(it).label } ?: "", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                DropdownMenu(expanded = rirMenu, onDismissRequest = { rirMenu = false }) {
                    DropdownMenuItem(text = { Text("–") }, onClick = { rir = null; vm.updateSet(current()); rirMenu = false })
                    (Rir.MIN..Rir.MAX).forEach { v ->
                        DropdownMenuItem(
                            text = { Text(Rir.of(v).label) },
                            leadingIcon = { Box(Modifier.size(12.dp).background(rirColor(v), CircleShape)) },
                            onClick = { rir = v; vm.updateSet(current()); rirMenu = false },
                        )
                    }
                }
            }
            Checkbox(
                checked = set.isCompleted,
                enabled = canComplete || set.isCompleted,
                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = doneGreen, checkmarkColor = Color(0xFF00210F)),
                onCheckedChange = { vm.setCompleted(current(), it) },
                modifier = Modifier.width(CHECK_WIDTH)
                    .graphicsLayer { scaleX = checkScale.value; scaleY = checkScale.value }
                    .semantics { contentDescription = tr("Satz $label abgeschlossen", "Set $label completed") },
            )
        }
        if (set.repType == RepType.PARTIAL) {
            OutlinedTextField(
                value = partial,
                onValueChange = { partial = it.filter(Char::isDigit); vm.updateSet(current()) },
                label = { Text(stringResource(Res.string.set_partial_reps)) },
                modifier = Modifier.padding(start = 42.dp, top = 4.dp).width(160.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
    }
}

/** Kleines Pokal-Symbol am Satz, wenn er einen persönlichen Rekord aufgestellt hat. */
@Composable
private fun RecordBadge(records: Set<de.gymtracker.core.stats.RecordType>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val text = tr("Neuer Rekord: ", "New record: ") + records.sortedBy { it.ordinal }.joinToString(", ") { de.gymtracker.ui.progress.recordLabel(it) }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.appColors.rirYellow,
        modifier = modifier.size(20.dp).semantics { contentDescription = text },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.EmojiEvents, null, tint = Color.Black, modifier = Modifier.size(14.dp))
        }
    }
}

fun setTypeLabel(t: SetType): org.jetbrains.compose.resources.StringResource = when (t) {
    SetType.WORKING -> Res.string.set_type_working
    SetType.WARMUP -> Res.string.set_type_warmup
    SetType.DROP -> Res.string.set_type_drop
}


/** Erklärung zum Kurzbefehl für den Systemtimer (iPhone, Web-App). */
fun systemTimerHelpText() = tr(
    "Bei gesperrtem iPhone kann Stickpump nicht klingeln. Der Timer des Systems kann es. Dafür brauchst du einmal einen Kurzbefehl namens „${SYSTEM_TIMER_SHORTCUT}“ in der Kurzbefehle-App: Aktion „Timer starten“, Dauer aus „Kurzbefehleingabe“, Einheit Sekunden. Beim Start öffnet sich kurz die Kurzbefehle-App. Fehlt der Kurzbefehl, passiert nichts.",
    "Stickpump cannot ring while the iPhone is locked, but the system timer can. You need a shortcut named “${SYSTEM_TIMER_SHORTCUT}” in the Shortcuts app once: action “Start Timer”, duration from “Shortcut Input”, unit seconds. The Shortcuts app opens briefly when it starts. If the shortcut is missing, nothing happens.",
)
