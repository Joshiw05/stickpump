package de.gymtracker.ui.plans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.program.SetScheme
import de.gymtracker.data.db.entity.PlannedExerciseWithSets
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramDayWithExercises

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgramBuilderScreen(
    pickedExerciseId: Long?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onBack: () -> Unit,
    viewModel: ProgramBuilderViewModel = hiltViewModel(),
) {
    val full by viewModel.program.collectAsState()
    val selected by viewModel.selectedWeek.collectAsState()
    var editHeader by remember { mutableStateOf(false) }
    var weekMenu by remember { mutableStateOf(false) }
    var editScheme by remember { mutableStateOf<PlannedExerciseWithSets?>(null) }
    var renameDay by remember { mutableStateOf<ProgramDayEntity?>(null) }
    var deleteDay by remember { mutableStateOf<ProgramDayEntity?>(null) }
    var deleteWeek by remember { mutableStateOf(false) }

    LaunchedEffect(pickedExerciseId) {
        if (pickedExerciseId != null) {
            viewModel.addPicked(pickedExerciseId)
            onPickedConsumed()
        }
    }

    val program = full
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(program?.program?.name ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = { IconButton(onClick = { editHeader = true }) { Icon(Icons.Filled.Edit, contentDescription = "Plan bearbeiten") } },
            )
        },
    ) { padding ->
        if (program == null) return@Scaffold
        val weeks = program.weeks.sortedBy { it.week.weekIndex }
        val weekIdx = selected.coerceIn(0, weeks.lastIndex)
        val week = weeks[weekIdx]
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    program.program.goal.label() + if (program.focus.isNotEmpty()) " · Fokus: " + program.focus.joinToString { it.muscle.name.lowercase().replace('_', ' ') } else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (program.program.notes.isNotBlank()) {
                item {
                    var open by remember { mutableStateOf(false) }
                    Card(Modifier.fillMaxWidth().clickable { open = !open }) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (program.program.source == de.gymtracker.core.model.ProgramSource.GENERATED) "Warum dieser Plan" else "Notizen",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                program.program.notes,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = if (open) Int.MAX_VALUE else 3,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(weeks.size) { i ->
                            FilterChip(
                                selected = i == weekIdx,
                                onClick = { viewModel.selectedWeek.value = i },
                                label = { Text("W${i + 1}" + if (weeks[i].week.isDeload) " (Deload)" else "") },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { weekMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Wochenmenü") }
                        DropdownMenu(expanded = weekMenu, onDismissRequest = { weekMenu = false }) {
                            DropdownMenuItem(text = { Text("Woche kopieren und anhängen") }, onClick = { weekMenu = false; viewModel.addWeek(true) })
                            DropdownMenuItem(text = { Text("Leere Woche anhängen") }, onClick = { weekMenu = false; viewModel.addWeek(false) })
                            DropdownMenuItem(
                                text = { Text(if (week.week.isDeload) "Deload-Markierung entfernen" else "Als Deload-Woche markieren") },
                                onClick = { weekMenu = false; viewModel.toggleDeload() },
                            )
                            if (weeks.size > 1) {
                                DropdownMenuItem(text = { Text("Diese Woche löschen") }, onClick = { weekMenu = false; deleteWeek = true })
                            }
                        }
                    }
                }
            }
            val days = week.days.sortedBy { it.day.dayIndex }
            items(days, key = { it.day.id }) { day ->
                DayCard(
                    day = day,
                    onRename = { renameDay = day.day },
                    onDelete = { deleteDay = day.day },
                    onAddExercise = { viewModel.prepareAddExercise(day.day.id); onAddExercise() },
                    onEdit = { editScheme = it },
                    onMove = { id, d -> viewModel.moveExercise(day.day.id, id, d) },
                    onRemove = { viewModel.deleteExercise(day.day.id, it) },
                )
            }
            item { OutlinedButton(onClick = viewModel::addDay, modifier = Modifier.fillMaxWidth()) { Text("Trainingstag hinzufügen") } }
        }

        if (editHeader) {
            HeaderDialog(
                name = program.program.name,
                goal = program.program.goal,
                notes = program.program.notes,
                onDismiss = { editHeader = false },
                onSave = { n, g, notes -> editHeader = false; viewModel.rename(n, g, notes) },
            )
        }
    }

    editScheme?.let { pe ->
        SchemeDialog(
            pe = pe,
            onDismiss = { editScheme = null },
            onSave = { scheme, superset, notes ->
                viewModel.updateScheme(pe.plannedExercise.id, scheme, superset, notes)
                editScheme = null
            },
        )
    }
    renameDay?.let { d ->
        var name by remember(d.id) { mutableStateOf(d.name) }
        AlertDialog(
            onDismissRequest = { renameDay = null },
            title = { Text("Tag umbenennen") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { viewModel.renameDay(d, name); renameDay = null }, enabled = name.isNotBlank()) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { renameDay = null }) { Text("Abbrechen") } },
        )
    }
    deleteDay?.let { d ->
        AlertDialog(
            onDismissRequest = { deleteDay = null },
            title = { Text("Tag löschen?") },
            text = { Text("\"${d.name}\" mit allen geplanten Übungen wird aus dieser Woche entfernt.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteDay(d); deleteDay = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { deleteDay = null }) { Text("Abbrechen") } },
        )
    }
    if (deleteWeek) {
        AlertDialog(
            onDismissRequest = { deleteWeek = false },
            title = { Text("Woche löschen?") },
            text = { Text("Die Woche und alle ihre Tage werden entfernt.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteWeek(); deleteWeek = false }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { deleteWeek = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun DayCard(
    day: ProgramDayWithExercises,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onAddExercise: () -> Unit,
    onEdit: (PlannedExerciseWithSets) -> Unit,
    onMove: (Long, Int) -> Unit,
    onRemove: (Long) -> Unit,
) {
    val exercises = day.exercises.sortedBy { it.plannedExercise.position }
    val motions: de.gymtracker.ui.training.MotionLookupViewModel = hiltViewModel()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(day.day.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, contentDescription = "Tag umbenennen") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Tag löschen") }
            }
            if (exercises.isEmpty()) {
                Text("Noch keine Übungen.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            exercises.forEachIndexed { i, pe ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Strichfigur der Übung (Startpose, nicht animiert), wie in der Übungsliste.
                    val motion = androidx.compose.runtime.remember(pe.exercise) { motions.catalog.motionFor(pe.exercise) }
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .padding(end = 10.dp)
                            .size(52.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onEdit(pe) },
                    ) {
                        de.gymtracker.ui.common.ExerciseDemo(motion, Modifier.fillMaxSize(), contentDescription = null, animate = false)
                    }
                    Column(Modifier.weight(1f).clickable { onEdit(pe) }) {
                        Text(pe.exercise.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            schemeSummary(pe),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onMove(pe.plannedExercise.id, -1) }, enabled = i > 0) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Nach oben") }
                    IconButton(onClick = { onMove(pe.plannedExercise.id, 1) }, enabled = i < exercises.lastIndex) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Nach unten") }
                    IconButton(onClick = { onRemove(pe.plannedExercise.id) }) { Icon(Icons.Filled.Delete, contentDescription = "Übung entfernen") }
                }
            }
            Button(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) { Text("Übung hinzufügen") }
        }
    }
}

internal fun schemeSummary(pe: PlannedExerciseWithSets): String {
    val working = pe.sets.sortedBy { it.position }
    val first = working.firstOrNull() ?: return "keine Sätze"
    val reps = if (first.repsMin == first.repsMax) "${first.repsMin}" else "${first.repsMin}–${first.repsMax}"
    val rir = first.targetRir?.let { " · RIR $it" } ?: ""
    val ss = pe.plannedExercise.supersetGroup?.let { " · SS $it" } ?: ""
    return "${working.size}×$reps$rir · ${pe.plannedExercise.restSeconds} s · ${pe.plannedExercise.progressionRule.label()}$ss"
}

@Composable
private fun HeaderDialog(name: String, goal: ProgramGoal, notes: String, onDismiss: () -> Unit, onSave: (String, ProgramGoal, String) -> Unit) {
    var n by remember { mutableStateOf(name) }
    var g by remember { mutableStateOf(goal) }
    var no by remember { mutableStateOf(notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plan bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(n, { n = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramGoal.entries.forEach { FilterChip(selected = g == it, onClick = { g = it }, label = { Text(it.label()) }) }
                }
                OutlinedTextField(no, { no = it }, label = { Text("Notizen") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n, g, no) }, enabled = n.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchemeDialog(
    pe: PlannedExerciseWithSets,
    onDismiss: () -> Unit,
    onSave: (SetScheme, Int?, String) -> Unit,
) {
    val sets = pe.sets.sortedBy { it.position }
    val first = sets.firstOrNull()
    var setCount by remember { mutableStateOf((sets.size.takeIf { it > 0 } ?: 3).toString()) }
    var repsMin by remember { mutableStateOf((first?.repsMin ?: 8).toString()) }
    var repsMax by remember { mutableStateOf((first?.repsMax ?: 12).toString()) }
    var rir by remember { mutableStateOf(first?.targetRir?.toString() ?: "") }
    var rest by remember { mutableStateOf(pe.plannedExercise.restSeconds.toString()) }
    var rule by remember { mutableStateOf(pe.plannedExercise.progressionRule) }
    var superset by remember { mutableStateOf(pe.plannedExercise.supersetGroup?.toString() ?: "") }
    var notes by remember { mutableStateOf(pe.plannedExercise.notes) }

    fun build(): SetScheme? = runCatching {
        SetScheme(
            sets = setCount.toInt(),
            repsMin = repsMin.toInt(),
            repsMax = repsMax.toInt(),
            targetRir = rir.takeIf { it.isNotBlank() }?.toInt(),
            restSeconds = rest.toInt(),
            progression = rule,
        )
    }.getOrNull()

    val scheme = build()
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pe.exercise.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(setCount, { setCount = it.filter(Char::isDigit) }, label = { Text("Sätze") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(rir, { rir = it.filter(Char::isDigit).take(1) }, label = { Text("RIR (0–6)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(repsMin, { repsMin = it.filter(Char::isDigit) }, label = { Text("Wdh. von") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(repsMax, { repsMax = it.filter(Char::isDigit) }, label = { Text("bis") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(rest, { rest = it.filter(Char::isDigit) }, label = { Text("Pause (s)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(superset, { superset = it.filter(Char::isDigit).take(2) }, label = { Text("Superset-Nr.") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Text("Progression", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressionRule.entries.forEach { FilterChip(selected = rule == it, onClick = { rule = it }, label = { Text(it.label()) }) }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth())
                if (scheme == null) Text("Bitte gültige Werte eingeben (Wdh. von ≤ bis, RIR 0–6).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { scheme?.let { onSave(it, superset.toIntOrNull(), notes) } }, enabled = scheme != null) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
