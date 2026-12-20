package de.gymtracker.ui.plans

import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.ui.common.InfoButton
import de.gymtracker.ui.common.LabelWithInfo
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    var weekdayDayNames by remember { mutableStateOf(emptyList<String>()) }
    var weekdayFor by remember { mutableStateOf<Pair<Int, Int>?>(null) } // Position, Anzahl Tage
    val weekdayOverrides by viewModel.weekdayOverrides.collectAsState()
    var deleteDay by remember { mutableStateOf<ProgramDayEntity?>(null) }
    var deleteWeek by remember { mutableStateOf(false) }
    var bulkEdit by remember { mutableStateOf(false) }
    val display: PlanDisplayViewModel = hiltViewModel()
    val settings by display.settings.collectAsState()
    // Eingeklappte Tage (überlebt den Weg zur Übungsauswahl und zurück).
    var collapsed by rememberSaveable(stateSaver = CollapsedSaver) { mutableStateOf(emptySet<Long>()) }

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
                actions = {
                    IconButton(onClick = { bulkEdit = true }) { Icon(Icons.Filled.Tune, contentDescription = "Werte für alle Übungen") }
                    IconButton(onClick = { editHeader = true }) { Icon(Icons.Filled.Edit, contentDescription = "Plan bearbeiten") }
                },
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                            de.gymtracker.ui.common.StickFilterChip(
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
            // Jede Übung ist ein eigenes Lazy-Item (statt alle Übungen eines Tages in einer Karte),
            // damit beim Scrollen nur sichtbare Zeilen komponiert und gezeichnet werden.
            val weekdays = de.gymtracker.core.program.WeekdaySchedule.assignNamed(days.map { it.day.name }, weekdayOverrides)
            days.forEachIndexed { pos, day ->
                val dayId = day.day.id
                val exercises = day.exercises.sortedBy { it.plannedExercise.position }
                val open = dayId !in collapsed
                item(key = "day-$dayId", contentType = "day") {
                    DayHeader(
                        day = day,
                        open = open,
                        onToggle = { collapsed = if (open) collapsed + dayId else collapsed - dayId },
                        onRename = { renameDay = day.day },
                        onDelete = { deleteDay = day.day },
                        weekday = de.gymtracker.core.program.WeekdaySchedule.longLabel(weekdays[pos]),
                        onWeekday = { weekdayDayNames = days.map { it.day.name }; weekdayFor = pos to days.size },
                    )
                }
                if (open) {
                    items(exercises, key = { it.plannedExercise.id }, contentType = { "exercise" }) { pe ->
Box(Modifier.animateItem()) {
                        val i = exercises.indexOf(pe)
                        PlannedExerciseRow(
                            pe = pe,
                            display = display,
                            showRir = settings.showRir,
                            showRest = settings.showRestTimes,
                            canMoveUp = i > 0,
                            canMoveDown = i < exercises.lastIndex,
                            onEdit = { editScheme = pe },
                            onMove = { d -> viewModel.moveExercise(dayId, pe.plannedExercise.id, d) },
                            onRemove = { viewModel.deleteExercise(dayId, pe.plannedExercise.id) },
                        )
                    }
}
                    item(key = "add-$dayId", contentType = "add") {
                        TextButton(
                            onClick = { viewModel.prepareAddExercise(dayId); onAddExercise() },
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Übung hinzufügen", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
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

    if (bulkEdit) {
        BulkSchemeDialog(
            onDismiss = { bulkEdit = false },
            onSave = { scheme, onlyWeek -> viewModel.applySchemeToAll(scheme, onlyWeek); bulkEdit = false },
        )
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
    weekdayFor?.let { (pos, count) ->
        val current = de.gymtracker.core.program.WeekdaySchedule.assignNamed(List(count) { i -> weekdayDayNames.getOrElse(i) { "" } }, weekdayOverrides)[pos]
        AlertDialog(
            onDismissRequest = { weekdayFor = null },
            title = { Text("Wochentag festlegen") },
            text = {
                Column {
                    java.time.DayOfWeek.entries.forEach { d ->
                        TextButton(
                            onClick = { viewModel.setWeekday(pos, d); weekdayFor = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(de.gymtracker.core.program.WeekdaySchedule.longLabel(d) + if (d == current) " ✓" else "") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.setWeekday(pos, null); weekdayFor = null }) { Text("Standard") } },
            dismissButton = { TextButton(onClick = { weekdayFor = null }) { Text("Abbrechen") } },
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

private val CollapsedSaver = androidx.compose.runtime.saveable.Saver<Set<Long>, LongArray>(
    save = { it.toLongArray() },
    restore = { it.toSet() },
)

/** Liefert Gerätekatalog (Strichfiguren) und Anzeige-Einstellungen für den Plan-Editor. */
@dagger.hilt.android.lifecycle.HiltViewModel
class PlanDisplayViewModel @javax.inject.Inject constructor(
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    store: de.gymtracker.data.settings.SettingsStore,
) : androidx.lifecycle.ViewModel() {
    val settings = store.settings
    private val motions = HashMap<Long, de.gymtracker.core.machines.MotionSpec>()
    fun motionFor(e: de.gymtracker.data.db.entity.ExerciseEntity) = motions.getOrPut(e.id) { catalog.motionFor(e) }
}

@Composable
private fun DayHeader(
    day: ProgramDayWithExercises,
    open: Boolean,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    weekday: String,
    onWeekday: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val count = day.exercises.size
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Row(
            Modifier.clickable(onClick = onToggle).padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(de.gymtracker.core.program.WeekdaySchedule.cleanName(day.day.name), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$weekday · " + if (count == 1) "1 Übung" else "$count Übungen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (open) "Einklappen" else "Ausklappen",
            )
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Tagesmenü") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Wochentag festlegen") }, onClick = { menu = false; onWeekday() })
                    DropdownMenuItem(text = { Text("Tag löschen") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun PlannedExerciseRow(
    pe: PlannedExerciseWithSets,
    display: PlanDisplayViewModel,
    showRir: Boolean,
    showRest: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val group = pe.plannedExercise.supersetGroup
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit)
            .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Supersatz-Markierung wie im Workout: farbiger Balken links.
        Box(
            Modifier
                .size(width = 4.dp, height = 40.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                .background(group?.let { de.gymtracker.ui.training.WorkoutMarks.supersetColor(it) } ?: androidx.compose.ui.graphics.Color.Transparent),
        )
        val motion = remember(pe.exercise.id) { display.motionFor(pe.exercise) }
        Box(
            Modifier
                .padding(start = 6.dp, end = 12.dp)
                .size(44.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
        ) {
            de.gymtracker.ui.common.ExerciseDemo(motion, Modifier.fillMaxSize(), contentDescription = null, animate = false)
        }
        Column(Modifier.weight(1f)) {
            Text(
                pe.exercise.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                compactSummary(pe, showRir, showRest),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Übungsmenü") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Sätze bearbeiten") },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = { menu = false; onEdit() },
                )
                DropdownMenuItem(
                    text = { Text("Nach oben") },
                    leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                    enabled = canMoveUp,
                    onClick = { menu = false; onMove(-1) },
                )
                DropdownMenuItem(
                    text = { Text("Nach unten") },
                    leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                    enabled = canMoveDown,
                    onClick = { menu = false; onMove(1) },
                )
                DropdownMenuItem(
                    text = { Text("Entfernen") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
}

/** Kurze Zeile für den Plan-Editor: "2×8 · SS A", RIR und Pause nur, wenn in den Einstellungen aktiviert. */
internal fun compactSummary(pe: PlannedExerciseWithSets, showRir: Boolean, showRest: Boolean): String {
    val working = pe.sets.sortedBy { it.position }
    val first = working.firstOrNull() ?: return "keine Sätze"
    val reps = if (first.repsMin == first.repsMax) "${first.repsMin}" else "${first.repsMin}–${first.repsMax}"
    val parts = mutableListOf("${working.size}×$reps")
    if (showRir) first.targetRir?.let { parts += "RIR $it" }
    if (showRest) parts += "${pe.plannedExercise.restSeconds} s Pause"
    pe.plannedExercise.supersetGroup?.let { parts += "Supersatz ${de.gymtracker.ui.training.WorkoutMarks.supersetLetter(it)}" }
    return parts.joinToString(" · ")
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
                    ProgramGoal.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = g == it, onClick = { g = it }, label = { Text(it.label()) }) }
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
                    OutlinedTextField(rir, { rir = it.filter(Char::isDigit).take(1) }, label = { Text("RIR (0–6)") }, trailingIcon = { InfoButton(GlossaryTerm.RIR) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(repsMin, { repsMin = it.filter(Char::isDigit) }, label = { Text("Wdh. von") }, trailingIcon = { InfoButton(GlossaryTerm.REP_RANGE) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(repsMax, { repsMax = it.filter(Char::isDigit) }, label = { Text("bis") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(rest, { rest = it.filter(Char::isDigit) }, label = { Text("Pause (s)") }, trailingIcon = { InfoButton(GlossaryTerm.REST) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(superset, { superset = it.filter(Char::isDigit).take(2) }, label = { Text("Supersatz-Nr.") }, trailingIcon = { InfoButton(GlossaryTerm.SUPERSET) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                LabelWithInfo("Progression", rule.glossary(), MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressionRule.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = rule == it, onClick = { rule = it }, label = { Text(it.label()) }) }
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

/** Setzt Sätze, Wiederholungen, RIR, Pause und Progression für alle Übungen auf einmal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkSchemeDialog(onDismiss: () -> Unit, onSave: (SetScheme, Boolean) -> Unit) {
    val d = de.gymtracker.core.program.PlanDefaults.MANUAL
    var setCount by remember { mutableStateOf(d.sets.toString()) }
    var repsMin by remember { mutableStateOf(d.repsMin.toString()) }
    var repsMax by remember { mutableStateOf(d.repsMax.toString()) }
    var rir by remember { mutableStateOf(d.targetRir?.toString() ?: "") }
    var rest by remember { mutableStateOf(d.restSeconds.toString()) }
    var rule by remember { mutableStateOf(d.progression) }
    var onlyWeek by remember { mutableStateOf(false) }
    val scheme = runCatching {
        SetScheme(setCount.toInt(), repsMin.toInt(), repsMax.toInt(), rir.takeIf { it.isNotBlank() }?.toInt(), rest.toInt(), rule)
    }.getOrNull()
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Werte für alle Übungen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Überschreibt Sätze, Wiederholungen, RIR, Pause und Progression. Supersätze und Notizen bleiben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.gymtracker.ui.common.StickFilterChip(selected = !onlyWeek, onClick = { onlyWeek = false }, label = { Text("Ganzer Plan") })
                    de.gymtracker.ui.common.StickFilterChip(selected = onlyWeek, onClick = { onlyWeek = true }, label = { Text("Nur diese Woche") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(setCount, { setCount = it.filter(Char::isDigit) }, label = { Text("Sätze") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(rir, { rir = it.filter(Char::isDigit).take(1) }, label = { Text("RIR (0–6)") }, trailingIcon = { InfoButton(GlossaryTerm.RIR) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(repsMin, { repsMin = it.filter(Char::isDigit) }, label = { Text("Wdh. von") }, trailingIcon = { InfoButton(GlossaryTerm.REP_RANGE) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(repsMax, { repsMax = it.filter(Char::isDigit) }, label = { Text("bis") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(rest, { rest = it.filter(Char::isDigit) }, label = { Text("Pause (s)") }, trailingIcon = { InfoButton(GlossaryTerm.REST) }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
                LabelWithInfo("Progression", rule.glossary(), MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressionRule.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = rule == it, onClick = { rule = it }, label = { Text(it.label()) }) }
                }
                if (scheme == null) Text("Bitte gültige Werte eingeben (Wdh. von ≤ bis, RIR 0–6).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { scheme?.let { onSave(it, onlyWeek) } }, enabled = scheme != null) { Text("Auf alle anwenden") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
