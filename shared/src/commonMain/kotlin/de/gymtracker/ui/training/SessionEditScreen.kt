@file:OptIn(ExperimentalComposeUiApi::class)

package de.gymtracker.ui.training

import de.gymtracker.ui.common.moveItem
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import de.gymtracker.ui.common.LocalWeightUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.saveable.rememberSaveable
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Card
import de.gymtracker.ui.common.UndoToast
import androidx.compose.runtime.produceState
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.Rir
import de.gymtracker.core.model.SetType
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.LoggedSetEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionEditScreen(
    pickedExerciseId: Long?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onTransfer: () -> Unit,
    onClose: (kept: Boolean) -> Unit,
    viewModel: SessionEditViewModel = appViewModel(),
) {
    val full by viewModel.session.collectAsState()
    val error by viewModel.error.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showCardio by remember { mutableStateOf(false) }
    // Welche Übung gerade über den Übungsbrowser neu gewählt wird; überlebt den Wechsel in den Browser.
    var transferFrom by rememberSaveable { mutableStateOf<Long?>(null) }
    var transferTarget by rememberSaveable { mutableStateOf<Long?>(null) }
    val lastTransfer by viewModel.lastTransfer.collectAsState()
    val deleted by viewModel.deleted.collectAsState()
    val undoLabel = stringResource(Res.string.session_transfer_undo)
    val movedText = stringResource(Res.string.session_transfer_done)

    LaunchedEffect(error) {
        error?.let { snackbar.showSnackbar(it); viewModel.consumeError() }
    }
    LaunchedEffect(pickedExerciseId) {
        if (pickedExerciseId != null) {
            if (transferFrom == null) viewModel.addExercise(pickedExerciseId) else transferTarget = pickedExerciseId
            onPickedConsumed()
        }
    }
    val leave = { viewModel.finish { kept -> onClose(kept) } }
    BackHandler(onBack = leave)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.aboveDock()) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.session_edit_title)) },
                navigationIcon = { IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
                actions = { TextButton(onClick = leave) { Text(stringResource(Res.string.session_edit_done)) } },
            )
        },
    ) { padding ->
        val f = full ?: return@Scaffold
        val start = f.session.startedAt
        val minutes = f.session.endedAt?.let { (it - start).inWholeMinutes.toInt() } ?: 60
        Box(Modifier.padding(padding)) {
        LazyColumn(
            Modifier,
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            var name by remember(f.session.id) { mutableStateOf(f.session.name) }
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it; viewModel.setName(it) },
                                label = { Text(stringResource(Res.string.session_name)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DateTimeFields(start.toLocal(), onChange = { viewModel.setTimes(it.toInstant(), minutes) })
                            var duration by remember(f.session.id, minutes) { mutableStateOf(minutes.toString()) }
                            OutlinedTextField(
                                value = duration,
                                onValueChange = { text ->
                                    duration = text.filter(Char::isDigit)
                                    duration.toIntOrNull()?.takeIf { it > 0 }?.let { viewModel.setTimes(start, it) }
                                },
                                label = { Text(stringResource(Res.string.session_duration_min)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(200.dp),
                            )
                            Text(
                                stringResource(Res.string.session_edit_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(f.exercises.sortedBy { it.sessionExercise.position }, key = { "ex-${it.sessionExercise.id}" }) { ex ->
Box(moveItem()) {
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ex.exercise.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(Res.string.more_options)) }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(Res.string.session_transfer_sets)) },
                                            onClick = { menu = false; transferFrom = ex.sessionExercise.id; onTransfer() },
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteExercise(ex.sessionExercise) }) {
                                    Icon(Icons.Filled.Delete, stringResource(Res.string.workout_remove_exercise))
                                }
                            }
                            var n = 0
                            ex.orderedSets().forEach { set ->
                                val label = when (set.setType) {
                                    SetType.WARMUP -> "W"
                                    SetType.DROP -> "D"
                                    SetType.WORKING -> (++n).toString()
                                }
                                key(set.id) { EditSetRow(set, label, onChange = viewModel::updateSet, onDelete = { viewModel.deleteSet(set) }) }
                            }
                            TextButton(onClick = { viewModel.addSet(ex.sessionExercise) }) {
                                Icon(Icons.Filled.Add, null)
                                Text(stringResource(Res.string.workout_add_set), modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
            }
}
            items(f.cardio.sortedBy { it.performedAt }, key = { "cardio-${it.id}" }) { log ->
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(log.label(), style = MaterialTheme.typography.titleMedium)
                                Text(log.summary())
                            }
                            IconButton(onClick = { viewModel.deleteCardio(log) }) { Icon(Icons.Filled.Delete, tr("Cardio löschen", "Delete cardio")) }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { transferFrom = null; onAddExercise() }) { Text(stringResource(Res.string.workout_add_exercise)) }
                    OutlinedButton(onClick = { showCardio = true }) { Text(stringResource(Res.string.workout_add_cardio)) }
                }
            }
            item {
                var notes by remember(f.session.id) { mutableStateOf(f.session.notes) }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; viewModel.setNotes(it) },
                    label = { Text(stringResource(Res.string.exercise_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (lastTransfer != null) {
            UndoToast(
                movedText, undoLabel,
                onUndo = { viewModel.undoTransfer() },
                onTimeout = { viewModel.lastTransfer.value = null },
                key = lastTransfer!!,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        deleted?.let {
            UndoToast(
                it.message, undoLabel,
                onUndo = viewModel::undoDelete,
                onTimeout = { viewModel.deleted.value = null },
                key = it,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        }
    }
    val tFrom = full?.exercises?.firstOrNull { it.sessionExercise.id == transferFrom }
    val tTarget = transferTarget
    if (tFrom != null && tTarget != null) {
        val targetName by produceState("", tTarget) { value = viewModel.exerciseName(tTarget) }
        val done = tFrom.sets.size
        AlertDialog(
            onDismissRequest = { transferFrom = null; transferTarget = null },
            title = { Text(stringResource(Res.string.session_transfer_title, targetName)) },
            text = { Text(if (done == 1) tr("1 Satz wird von „${tFrom.exercise.name}“ verschoben und steht dort nicht mehr. Hat die Zielübung schon Sätze, kommt er hinten dran.", "1 set is moved from “${tFrom.exercise.name}” and no longer appears there. If the target already has sets, it is added at the end.")
                else stringResource(Res.string.session_transfer_text, done, tFrom.exercise.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.transferSets(tFrom.sessionExercise, tTarget)
                    transferFrom = null; transferTarget = null
                }) { Text(stringResource(Res.string.session_transfer_confirm)) }
            },
            dismissButton = { TextButton(onClick = { transferFrom = null; transferTarget = null }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    if (showCardio) {
        CardioDialog(onDismiss = { showCardio = false }, onSave = { viewModel.addCardio(it); showCardio = false })
    }
    val cardioPick by viewModel.cardioPick.collectAsState()
    cardioPick?.let { ex ->
        CardioDialog(onDismiss = { viewModel.cardioPick.value = null }, onSave = { viewModel.addCardio(it); viewModel.cardioPick.value = null }, exercise = ex)
    }
}

@Composable
private fun EditSetRow(set: LoggedSetEntity, label: String, onChange: (LoggedSetEntity) -> Unit, onDelete: () -> Unit) {
    val unit = LocalWeightUnit.current
    var weight by remember(set.id, unit) { mutableStateOf(if (set.weightKg == 0.0) "" else unit.display(set.weightKg)) }
    var reps by remember(set.id) { mutableStateOf(if (set.reps == 0) "" else set.reps.toString()) }
    var rir by remember(set.id) { mutableStateOf(set.rir) }
    var typeMenu by remember { mutableStateOf(false) }
    var rirMenu by remember { mutableStateOf(false) }

    fun current() = set.copy(weightKg = unit.parse(weight) ?: 0.0, reps = NumberInput.parseReps(reps) ?: 0, rir = rir)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.width(36.dp)) {
            TextButton(onClick = { typeMenu = true }, contentPadding = PaddingValues(0.dp)) {
                Text(label, color = if (set.isCompleted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            }
            DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                SetType.entries.forEach { t ->
                    DropdownMenuItem(text = { Text(stringResource(setTypeLabel(t))) }, onClick = { onChange(current().copy(setType = t)); typeMenu = false })
                }
            }
        }
        de.gymtracker.ui.common.SelectAllOnFocus(weight, { weight = it; onChange(current()) }) { text, onText, focus ->
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                label = { Text(unit.symbol) },
                modifier = Modifier.weight(1.2f).then(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        de.gymtracker.ui.common.SelectAllOnFocus(reps, { reps = it.filter(Char::isDigit); onChange(current()) }) { text, onText, focus ->
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                label = { Text(tr("Wdh.", "Reps")) },
                modifier = Modifier.weight(1f).then(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Box(Modifier.width(56.dp)) {
            OutlinedButton(onClick = { rirMenu = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.fillMaxWidth()) {
                Text(rir?.let { Rir.of(it).label } ?: "–")
            }
            DropdownMenu(expanded = rirMenu, onDismissRequest = { rirMenu = false }) {
                DropdownMenuItem(text = { Text("–") }, onClick = { rir = null; onChange(current()); rirMenu = false })
                (Rir.MIN..Rir.MAX).forEach { v ->
                    DropdownMenuItem(text = { Text(Rir.of(v).label) }, onClick = { rir = v; onChange(current()); rirMenu = false })
                }
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.width(40.dp)) { Icon(Icons.Filled.Delete, stringResource(Res.string.set_delete)) }
    }
}
