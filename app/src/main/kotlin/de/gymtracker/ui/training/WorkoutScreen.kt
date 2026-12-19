package de.gymtracker.ui.training

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import de.gymtracker.ui.common.LocalWeightUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.CardDefaults
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.data.db.entity.CardioLogEntity
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.R
import androidx.compose.foundation.clickable
import de.gymtracker.core.progression.ProgressionAction
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.core.model.RepType
import de.gymtracker.core.model.Rir
import de.gymtracker.core.model.SetType
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.db.entity.SetHistoryRow
import java.time.Duration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    pickedExerciseId: Long?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onClose: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val full by viewModel.session.collectAsState()
    val now by viewModel.nowMs.collectAsState()
    val rest by viewModel.restTimer.collectAsState()
    val restDefault by viewModel.restSeconds.collectAsState()
    val previous by viewModel.previous.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val message by viewModel.message.collectAsState()
    val supersetHint by viewModel.supersetHint.collectAsState()
    val revisions by viewModel.revisions.collectAsState()
    var showFinish by remember { mutableStateOf(false) }
    var showCardio by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    // Ab Android 13 braucht die Benachrichtigung der Pause eine Erlaubnis; einmal beim Start des Trainings fragen.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // Bildschirm anlassen, solange trainiert wird.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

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
        if (session != null) seenSession = true else if (seenSession) onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val elapsed = session?.let { Duration.between(it.startedAt, java.time.Instant.ofEpochMilli(now)).seconds } ?: 0
                    Text(TimeFormat.duration(elapsed))
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    Box {
                        IconButton(onClick = { topMenu = true }) { Icon(Icons.Filled.MoreVert, "Weitere Aktionen zum Training") }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_warmups_all)) },
                                onClick = { viewModel.addWarmupsForAll(); topMenu = false },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_add_cardio)) },
                                onClick = { showCardio = true; topMenu = false },
                            )
                        }
                    }
                    Button(onClick = { showFinish = true }, modifier = Modifier.padding(end = 8.dp)) {
                        Text(stringResource(R.string.workout_finish))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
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
                RestBar(
                    timer = rest,
                    nowMs = now,
                    defaultSeconds = restDefault,
                    onDefault = viewModel::setDefaultRest,
                    onAdjust = viewModel::adjustRest,
                    onSkip = viewModel::stopRest,
                    onStart = { viewModel.startRest(restDefault) },
                )
            }
        },
    ) { padding ->
        val exercises = full?.exercises.orEmpty().sortedBy { it.sessionExercise.position }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(exercises, key = { it.sessionExercise.id }) { ex ->
                ExerciseCard(
                    ex = ex,
                    previous = previous[ex.exercise.id].orEmpty(),
                    suggestion = suggestions[ex.sessionExercise.id],
                    revision = revisions[ex.sessionExercise.id] ?: 0,
                    supersetLetter = ex.sessionExercise.supersetGroup?.let { 'A' + ((it - 1).coerceAtLeast(0) % 26) },
                    onPickFromLibrary = {
                        viewModel.prepareSwapFromLibrary(ex.sessionExercise.id)
                        onAddExercise()
                    },
                    viewModel = viewModel,
                )
            }
            items(full?.cardio.orEmpty().sortedBy { it.performedAt }, key = { "cardio-${it.id}" }) { log ->
                CardioCard(log, onDelete = { viewModel.deleteCardio(log) })
            }
            item {
                OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, null)
                    Text(stringResource(R.string.workout_add_exercise), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    if (showCardio) {
        CardioDialog(
            onDismiss = { showCardio = false },
            onSave = { activity, seconds, meters ->
                viewModel.addCardio(activity, seconds, meters)
                showCardio = false
            },
        )
    }

    if (showFinish) {
        AlertDialog(
            onDismissRequest = { showFinish = false },
            title = { Text(stringResource(R.string.workout_finish_title)) },
            text = { Text(stringResource(R.string.workout_finish_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showFinish = false
                    viewModel.finish { onClose() }
                }) { Text(stringResource(R.string.workout_finish)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showFinish = false
                        viewModel.discard { onClose() }
                    }) { Text(stringResource(R.string.workout_discard)) }
                    TextButton(onClick = { showFinish = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
}

@Composable
private fun RestBar(
    timer: de.gymtracker.core.workout.RestTimerState?,
    nowMs: Long,
    defaultSeconds: Int,
    onDefault: (Int) -> Unit,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    onStart: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (timer != null) {
                val finished = timer.isFinished(nowMs)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (finished) stringResource(R.string.rest_over) else TimeFormat.duration(timer.remainingSeconds(nowMs).toLong()),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.width(96.dp),
                    )
                    OutlinedButton(onClick = { onAdjust(-15) }) { Text("-15") }
                    OutlinedButton(onClick = { onAdjust(15) }) { Text("+15") }
                    Box(Modifier.weight(1f))
                    TextButton(onClick = onSkip) { Text(stringResource(R.string.rest_skip)) }
                }
                LinearProgressIndicator(progress = { timer.progress(nowMs) }, modifier = Modifier.fillMaxWidth())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.rest_label), style = MaterialTheme.typography.labelLarge)
                    RestDefaults.PRESETS.forEach { s ->
                        FilterChip(selected = s == defaultSeconds, onClick = { onDefault(s) }, label = { Text(TimeFormat.duration(s.toLong())) })
                    }
                    Box(Modifier.weight(1f))
                    TextButton(onClick = onStart) { Text(stringResource(R.string.rest_start)) }
                }
            }
        }
    }
}

@Composable
private fun SuggestionLine(s: Suggestion, onApply: () -> Unit) {
    val unit = LocalWeightUnit.current
    var expanded by remember { mutableStateOf(false) }
    val reps = s.reps.distinct().let { if (it.size == 1) "${s.sets}×${it.single()}" else s.reps.joinToString("/") }
    val weight = if (s.weightKg > 0) unit.format(s.weightKg) + " ${unit.symbol} × " else ""
    val color = when (s.action) {
        ProgressionAction.INCREASE_WEIGHT, ProgressionAction.INCREASE_REPS -> MaterialTheme.colorScheme.primary
        ProgressionAction.DECREASE_WEIGHT, ProgressionAction.DELOAD -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.clickable(onClickLabel = "Begründung ein- oder ausblenden") { expanded = !expanded }) {
        Text(
            "Smart Progression: ${actionLabel(s.action)} · $weight$reps" + (s.targetRir?.let { " @ RIR $it" } ?: "") + if (expanded) "" else " ⓘ",
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
        if (expanded) Text(s.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextButton(onClick = onApply, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
        Text(stringResource(R.string.workout_apply_suggestion), style = MaterialTheme.typography.labelMedium)
    }
}

fun actionLabel(a: ProgressionAction) = when (a) {
    ProgressionAction.START -> "Startgewicht wählen"
    ProgressionAction.INCREASE_WEIGHT -> "Gewicht erhöhen"
    ProgressionAction.INCREASE_REPS -> "Wdh. steigern"
    ProgressionAction.HOLD -> "Halten"
    ProgressionAction.DECREASE_WEIGHT -> "Gewicht reduzieren"
    ProgressionAction.DELOAD -> "Deload"
    ProgressionAction.REPEAT -> "Wiederholen"
}

private val plateEquipment = setOf(
    de.gymtracker.core.model.Equipment.BARBELL,
    de.gymtracker.core.model.Equipment.EZ_BAR,
    de.gymtracker.core.model.Equipment.SMITH_MACHINE,
)

@Composable
private fun ExerciseCard(
    ex: SessionExerciseWithSets,
    previous: List<SetHistoryRow>,
    suggestion: Suggestion?,
    revision: Int,
    supersetLetter: Char?,
    onPickFromLibrary: () -> Unit,
    viewModel: WorkoutViewModel,
) {
    var menu by remember { mutableStateOf(false) }
    var showSwap by remember { mutableStateOf(false) }
    var showPlates by remember { mutableStateOf(false) }
    var showNotes by remember(ex.sessionExercise.id) { mutableStateOf(ex.sessionExercise.notes.isNotEmpty()) }
    val sets = ex.sets.sortedBy { it.position }
    val unit = LocalWeightUnit.current
    Card(
        Modifier.fillMaxWidth(),
        colors = if (supersetLetter != null) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (supersetLetter != null) {
                        Text(
                            stringResource(R.string.workout_superset_label, supersetLetter.toString()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(
                        ex.exercise.name + (ex.sessionExercise.replacedExerciseId?.let { " ⇄" } ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (previous.isNotEmpty()) {
                        Text(
                            stringResource(R.string.workout_last_time) + " " + previous.take(5).joinToString(" · ") {
                                "${unit.format(it.weightKg)}×${it.reps}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (suggestion != null) SuggestionLine(suggestion, onApply = { viewModel.applySuggestion(ex.sessionExercise.id) })
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Aktionen für ${ex.exercise.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.exercise_notes)) },
                            onClick = { showNotes = !showNotes; menu = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_add_warmups)) },
                            onClick = { viewModel.addWarmups(ex.sessionExercise.id); menu = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_swap_exercise)) },
                            onClick = { viewModel.loadAlternatives(ex.sessionExercise.id); showSwap = true; menu = false },
                        )
                        if (ex.sessionExercise.supersetGroup == null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_superset_link)) },
                                onClick = { viewModel.linkSuperset(ex.sessionExercise.id); menu = false },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workout_superset_unlink)) },
                                onClick = { viewModel.unlinkSuperset(ex.sessionExercise.id); menu = false },
                            )
                        }
                        if (ex.exercise.equipment in plateEquipment) {
                            DropdownMenuItem(
                                text = { Text("Scheibenrechner") },
                                onClick = { showPlates = true; menu = false },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.workout_remove_exercise)) },
                            onClick = { viewModel.deleteExercise(ex.sessionExercise); menu = false },
                        )
                    }
                }
            }
            if (showSwap) {
                val alternatives by viewModel.alternatives.collectAsState()
                AlertDialog(
                    onDismissRequest = { showSwap = false },
                    title = { Text(stringResource(R.string.workout_swap_title, ex.exercise.name)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (alternatives.isEmpty()) {
                                Text(stringResource(R.string.workout_swap_none), style = MaterialTheme.typography.bodyMedium)
                            }
                            alternatives.forEach { alt ->
                                TextButton(
                                    onClick = { viewModel.swap(ex.sessionExercise.id, alt.id); showSwap = false },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(alt.name)
                                        Text(alt.equipment.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSwap = false; onPickFromLibrary() }) { Text(stringResource(R.string.workout_swap_library)) }
                    },
                    dismissButton = { TextButton(onClick = { showSwap = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            if (showPlates) {
                PlateCalculatorDialog(
                    equipment = ex.exercise.equipment,
                    initialKg = sets.lastOrNull { it.weightKg > 0 }?.weightKg ?: 0.0,
                    onDismiss = { showPlates = false },
                )
            }
            if (showNotes) {
                var notes by remember(ex.sessionExercise.id) { mutableStateOf(ex.sessionExercise.notes) }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; viewModel.updateExerciseNotes(ex.sessionExercise, it) },
                    label = { Text(stringResource(R.string.exercise_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SetHeader()
            var workingIndex = 0
            sets.forEach { set ->
                val label = when (set.setType) {
                    SetType.WARMUP -> "W"
                    SetType.DROP -> "D"
                    SetType.WORKING -> (++workingIndex).toString()
                }
                key(set.id, revision) { SetRow(set, label, viewModel) }
            }
            TextButton(onClick = { viewModel.addSet(ex.sessionExercise.id) }) {
                Icon(Icons.Filled.Add, null)
                Text(stringResource(R.string.workout_add_set), modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun SetHeader() {
    val unit = LocalWeightUnit.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.labelSmall
        Text(stringResource(R.string.set_col_set), style = style, modifier = Modifier.width(36.dp))
        Text(unit.symbol, style = style, modifier = Modifier.weight(1.2f))
        Text(stringResource(R.string.set_col_reps), style = style, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.set_col_rir), style = style, modifier = Modifier.width(56.dp))
        Box(Modifier.width(48.dp))
    }
}

@Composable
private fun SetRow(set: LoggedSetEntity, label: String, vm: WorkoutViewModel) {
    // Eingaben leben lokal, damit Tippen nicht durch Datenbank-Updates gestört wird.
    val unit = LocalWeightUnit.current
    var weight by remember(set.id, unit) { mutableStateOf(if (set.weightKg == 0.0) "" else unit.format(set.weightKg)) }
    var reps by remember(set.id) { mutableStateOf(if (set.reps == 0) "" else set.reps.toString()) }
    var partial by remember(set.id) { mutableStateOf(if (set.partialReps == 0) "" else set.partialReps.toString()) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var menu by remember { mutableStateOf(false) }
    var rirMenu by remember { mutableStateOf(false) }

    fun current() = set.copy(
        weightKg = unit.parse(weight) ?: 0.0,
        reps = NumberInput.parseReps(reps) ?: 0,
        partialReps = NumberInput.parseReps(partial) ?: 0,
        rir = rir,
    )

    val canComplete = (NumberInput.parseReps(reps) ?: 0) > 0

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(36.dp)) {
                TextButton(
                    onClick = { menu = true },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.semantics { contentDescription = "Satz $label, Satztyp und weitere Aktionen" },
                ) {
                    Text(label, color = when (set.setType) {
                        SetType.WORKING -> MaterialTheme.colorScheme.onSurface
                        SetType.WARMUP -> MaterialTheme.colorScheme.tertiary
                        SetType.DROP -> MaterialTheme.colorScheme.error
                    })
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
                            Text(stringResource(if (set.repType == RepType.PARTIAL) R.string.set_partial_off else R.string.set_partial_on))
                        },
                        onClick = {
                            val toPartial = set.repType != RepType.PARTIAL
                            if (!toPartial) partial = ""
                            vm.updateSet(current().copy(repType = if (toPartial) RepType.PARTIAL else RepType.FULL, partialReps = if (toPartial) current().partialReps else 0))
                            menu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.set_add_drop)) },
                        onClick = { vm.addDropSet(current()); menu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.set_delete)) },
                        onClick = { vm.deleteSet(set); menu = false },
                    )
                }
            }
            OutlinedTextField(
                value = weight,
                onValueChange = { weight = it; vm.updateSet(current()) },
                modifier = Modifier.weight(1.2f).semantics { contentDescription = "Gewicht in ${unit.symbol}, Satz $label" },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = reps,
                onValueChange = { reps = it.filter(Char::isDigit); vm.updateSet(current()) },
                modifier = Modifier.weight(1f).semantics { contentDescription = "Wiederholungen, Satz $label" },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Box(Modifier.width(56.dp)) {
                OutlinedButton(
                    onClick = { rirMenu = true },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "Wiederholungen in Reserve, Satz $label: " + (rir?.let { Rir.of(it).label } ?: "nicht gesetzt")
                    },
                ) {
                    Text(rir?.let { Rir.of(it).label } ?: "–")
                }
                DropdownMenu(expanded = rirMenu, onDismissRequest = { rirMenu = false }) {
                    DropdownMenuItem(text = { Text("–") }, onClick = { rir = null; vm.updateSet(current()); rirMenu = false })
                    (Rir.MIN..Rir.MAX).forEach { v ->
                        DropdownMenuItem(
                            text = { Text(Rir.of(v).label) },
                            onClick = { rir = v; vm.updateSet(current()); rirMenu = false },
                        )
                    }
                }
            }
            Checkbox(
                checked = set.isCompleted,
                enabled = canComplete,
                onCheckedChange = { vm.setCompleted(current(), it) },
                modifier = Modifier.width(48.dp).semantics { contentDescription = "Satz $label abgeschlossen" },
            )
        }
        if (set.repType == RepType.PARTIAL) {
            OutlinedTextField(
                value = partial,
                onValueChange = { partial = it.filter(Char::isDigit); vm.updateSet(current()) },
                label = { Text(stringResource(R.string.set_partial_reps)) },
                modifier = Modifier.padding(start = 42.dp, top = 4.dp).width(160.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
    }
}

fun setTypeLabel(t: SetType): Int = when (t) {
    SetType.WORKING -> R.string.set_type_working
    SetType.WARMUP -> R.string.set_type_warmup
    SetType.DROP -> R.string.set_type_drop
}


@Composable
private fun CardioCard(log: CardioLogEntity, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DirectionsRun, null, modifier = Modifier.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(log.activity, style = MaterialTheme.typography.titleMedium)
                Text(
                    CardioMath.summary(log.activity, log.durationSeconds, log.distanceMeters),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(R.string.set_delete)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardioDialog(onDismiss: () -> Unit, onSave: (String, Int, Double?) -> Unit) {
    var activity by remember { mutableStateOf(CardioMath.ACTIVITIES.first()) }
    var minutes by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    val seconds = CardioMath.parsePositive(minutes)?.let { (it * 60).toInt() }
    val distanceText = km.trim()
    val meters = CardioMath.parsePositive(distanceText)?.let { it * 1000 }
    val distanceInvalid = distanceText.isNotEmpty() && meters == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_add_cardio)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardioMath.ACTIVITIES.forEach { a ->
                        FilterChip(selected = a == activity, onClick = { activity = a }, label = { Text(a) })
                    }
                }
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it },
                    label = { Text(stringResource(R.string.cardio_minutes)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = km,
                    onValueChange = { km = it },
                    label = { Text(stringResource(R.string.cardio_km)) },
                    isError = distanceInvalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = seconds != null && seconds > 0 && !distanceInvalid, onClick = { onSave(activity, seconds!!, meters) }) {
                Text(stringResource(R.string.edit_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
