package de.gymtracker.ui.plans

import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.selection.toggleable
import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.AppCard
import androidx.compose.animation.animateContentSize
import de.gymtracker.ui.common.StickMotion
import de.gymtracker.ui.training.isCardio
import de.gymtracker.core.program.dropIndex
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import de.gymtracker.ui.common.dockPadding
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.roundToInt
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.Card
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.program.SetScheme
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.data.db.entity.PlannedExerciseWithSets
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramDayWithExercises
import de.gymtracker.ui.common.InfoButton
import de.gymtracker.ui.common.LabelWithInfo
import kotlinx.datetime.DayOfWeek

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgramBuilderScreen(
    pickedExerciseId: Long?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onBack: () -> Unit,
    viewModel: ProgramBuilderViewModel = appViewModel(),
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
    val display: PlanDisplayViewModel = appViewModel()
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
                title = { Text(program?.program?.name ?: "", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
                actions = {
                    IconButton(onClick = { bulkEdit = true }) { Icon(Icons.Filled.Tune, contentDescription = tr("Werte für alle Übungen", "Values for all exercises")) }
                    IconButton(onClick = { editHeader = true }) { Icon(Icons.Filled.Edit, contentDescription = tr("Plan bearbeiten", "Edit plan")) }
                },
            )
        },
    ) { padding ->
        if (program == null) return@Scaffold
        val weeks = program.weeks.sortedBy { it.week.weekIndex }
        val weekIdx = selected.coerceIn(0, weeks.lastIndex)
        val week = weeks[weekIdx]
        var drag by remember { mutableStateOf<Drag?>(null) }
        val heights = remember { mutableMapOf<Long, Int>() }
        val listState = rememberLazyListState()
        val dayIds = week.days.sortedBy { it.day.dayIndex }.map { it.day.id }
        val latestDayIds by rememberUpdatedState(dayIds)
        var dayDrag by remember { mutableStateOf<Drag?>(null) }
        // Beim Ziehen klappen alle Tage zu und die Liste rückt zusammen; der gezogene Tag bleibt trotzdem unter dem Finger.
        var dayTop by remember { mutableFloatStateOf(0f) }
        fun dayOffset(id: Long): Float? = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "day-$id" }?.offset?.toFloat()
        val draggedDay = dayDrag?.takeIf { it.order == dayIds }?.id
        val dayLift by remember { derivedStateOf { dayDrag?.let { d -> dayOffset(d.id)?.let { dayTop - it } } ?: 0f } }
        LaunchedEffect(dayIds) { dayDrag = null }
        val placement = if (drag == null && dayDrag == null) StickMotion.ease<androidx.compose.ui.unit.IntOffset>(StickMotion.REVEAL_IN_MS) else null
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
        ) {
            item {
                var open by remember { mutableStateOf(false) }
                val notes = program.program.notes
                val title = if (program.program.source == de.gymtracker.core.model.ProgramSource.GENERATED) tr("Warum dieser Plan", "Why this plan") else tr("Notizen", "Notes")
                val facts = program.program.goal.label() + if (program.focus.isNotEmpty()) tr(" · Fokus: ", " · Focus: ") + program.focus.joinToString { it.muscle.label } else ""
                AppCard(Modifier.fillMaxWidth().padding(bottom = 6.dp), onClick = { open = !open }.takeIf { notes.isNotBlank() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (notes.isNotBlank()) Text(title, style = MaterialTheme.typography.titleSmall)
                            Text(facts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (notes.isNotBlank()) RevealArrow(open, null)
                    }
                    Reveal(open) { Text(notes, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(weeks.size) { i ->
                            de.gymtracker.ui.common.StickFilterChip(
                                selected = i == weekIdx,
                                onClick = { viewModel.selectedWeek.value = i },
                                label = { Text("W${i + 1}" + if (weeks[i].week.isDeload) tr(" (Deload)", " (deload)") else "") },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { weekMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Wochenmenü", "Week menu")) }
                        DropdownMenu(expanded = weekMenu, onDismissRequest = { weekMenu = false }) {
                            DropdownMenuItem(text = { Text(tr("Woche kopieren und anhängen", "Copy week and append")) }, onClick = { weekMenu = false; viewModel.addWeek(true) })
                            DropdownMenuItem(text = { Text(tr("Leere Woche anhängen", "Append empty week")) }, onClick = { weekMenu = false; viewModel.addWeek(false) })
                            DropdownMenuItem(
                                text = { Text(if (week.week.isDeload) tr("Deload-Markierung entfernen", "Remove deload mark") else tr("Als Deload-Woche markieren", "Mark as deload week")) },
                                onClick = { weekMenu = false; viewModel.toggleDeload() },
                            )
                            if (weeks.size > 1) {
                                DropdownMenuItem(text = { Text(tr("Diese Woche löschen", "Delete this week")) }, onClick = { weekMenu = false; deleteWeek = true })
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
                val open = dayId !in collapsed && draggedDay == null
                item(key = "day-$dayId", contentType = "day") {
                    val dragged = draggedDay == dayId
                    val shift = dragShift(dayIds, heights, dayId, draggedDay, dayLift)
                    // Verschwindet der gezogene Tag aus der Liste, endet der Zug ohne onDragEnd.
                    DisposableEffect(dayId) { onDispose { if (dayDrag?.id == dayId) dayDrag = null } }
                    // Rückt beim Auf- und Zuklappen des Tages darüber mit, statt zu springen.
                    DayHeader(
                        modifier = Modifier.animateItem(placementSpec = placement)
                            .zIndex(if (dragged) 1f else 0f)
                            .onSizeChanged { heights[dayId] = it.height }
                            .graphicsLayer { translationY = if (dragged) dayLift else shift },
                        dragged = dragged,
                        dragHandle = Modifier.pointerInput(dayId) {
                            detectDragGestures(
                                onDragStart = { dayOffset(dayId)?.let { dayTop = it; dayDrag = Drag(dayId, latestDayIds, 0f) } },
                                onDrag = { change, amount -> change.consume(); dayTop += amount.y },
                                onDragEnd = {
                                    val order = latestDayIds
                                    val h = order.map { heights[it] ?: 1 }
                                    val start = order.indexOf(dayId)
                                    val end = dropIndex(h, start, dayLift)
                                    val from = dayOffset(dayId)
                                    if (dayDrag == null || end == start || from == null) {
                                        dayDrag = null
                                    } else {
                                        dayTop = from + if (end > start) h.subList(start + 1, end + 1).sum() else -h.subList(end, start).sum()
                                        viewModel.moveDay(dayId, end - start)
                                    }
                                },
                                onDragCancel = { dayDrag = null },
                            )
                        },
                        canMoveUp = pos > 0,
                        canMoveDown = pos < days.lastIndex,
                        onMove = { viewModel.moveDay(dayId, it) },
                        day = day,
                        open = open,
                        onToggle = { collapsed = if (open) collapsed + dayId else collapsed - dayId },
                        onRename = { renameDay = day.day },
                        onDuplicate = { viewModel.duplicateDay(day) },
                        onDelete = { deleteDay = day.day },
                        weekday = de.gymtracker.core.program.WeekdaySchedule.label(weekdays[pos]),
                        onWeekday = { weekdayDayNames = days.map { it.day.name }; weekdayFor = pos to days.size },
                    )
                }
                if (open) {
                    items(exercises, key = { it.plannedExercise.id }, contentType = { "exercise" }) { pe ->
                        val id = pe.plannedExercise.id
                        val ids by rememberUpdatedState(exercises.map { it.plannedExercise.id })
                        // Nach dem Speichern passt die Reihenfolge nicht mehr zum Zug, dann gelten die Versätze nicht weiter.
                        val active = drag?.takeIf { it.order == ids }
                        val dragged = active?.id == id
                        val shift = dragShift(ids, heights, id, active?.id, active?.lift ?: 0f)
                        Box(
                            Modifier.animateItem(placementSpec = placement)
                                .zIndex(if (dragged) 1f else 0f)
                                .onSizeChanged { heights[id] = it.height }
                                .graphicsLayer { translationY = if (active == null) 0f else if (dragged) active.lift else shift }
                                .background(
                                    if (dragged) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    androidx.compose.foundation.shape.RoundedCornerShape(if (dragged) 12.dp else 0.dp),
                                )
                        ) {
                        val i = exercises.indexOf(pe)
                        PlannedExerciseRow(
                            // Am Griff ziehen; die Menüeinträge "Nach oben/unten" bleiben für die Bedienung ohne Ziehen.
                            dragHandle = Modifier.pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = { drag = Drag(id, ids, 0f) },
                                    onDrag = { change, amount -> change.consume(); drag = drag?.let { it.copy(lift = it.lift + amount.y) } },
                                    onDragEnd = {
                                        val d = drag ?: return@detectDragGestures
                                        val h = ids.map { heights[it] ?: 1 }
                                        val start = ids.indexOf(id)
                                        val end = dropIndex(h, start, d.lift)
                                        if (end == start) {
                                            drag = null
                                        } else {
                                            // Bis die neue Reihenfolge da ist, liegt die Zeile schon auf ihrem Platz.
                                            val passed = if (end > start) h.subList(start + 1, end + 1).sum() else -h.subList(end, start).sum()
                                            drag = d.copy(lift = passed.toFloat())
                                            viewModel.moveExercise(dayId, id, end - start)
                                        }
                                    },
                                    onDragCancel = { drag = null },
                                )
                            },
                            pe = pe,
                            display = display,
                            showRir = settings.showRir,
                            showRest = settings.showRestTimes,
                            canMoveUp = i > 0,
                            canMoveDown = i < exercises.lastIndex,
                            onEdit = { editScheme = pe },
                            onMove = { d -> drag = null; viewModel.moveExercise(dayId, id, d) },
                            onRemove = { viewModel.deleteExercise(dayId, pe.plannedExercise.id) },
                        )
                    }
                    }
                    item(key = "add-$dayId", contentType = "add") {
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(onClick = { viewModel.prepareAddExercise(dayId); onAddExercise() }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(tr("Übung hinzufügen", "Add exercise"), modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
            item { OutlinedButton(onClick = viewModel::addDay, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(tr("Trainingstag hinzufügen", "Add training day")) } }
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
        if (pe.exercise.isCardio) CardioTargetDialog(
            pe = pe,
            onDismiss = { editScheme = null },
            onSave = { minutes, notes ->
                viewModel.updateCardio(pe.plannedExercise.id, minutes, notes)
                editScheme = null
            },
        ) else SchemeDialog(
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
        var chosen by remember(pos) { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { weekdayFor = null },
            title = { Text(tr("Wochentage festlegen", "Set weekdays")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DayOfWeek.entries.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = d in chosen, role = Role.Checkbox, onValueChange = { chosen = if (it) chosen + d else chosen - d }).padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = d in chosen, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                            Text(WeekdaySchedule.longLabel(d))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.setWeekdays(pos, chosen); weekdayFor = null }, enabled = chosen.isNotEmpty()) { Text(tr("Übernehmen", "Apply")) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.setWeekdays(pos, emptySet()); weekdayFor = null }) { Text(tr("Standard", "Default")) }
                    TextButton(onClick = { weekdayFor = null }) { Text(tr("Abbrechen", "Cancel")) }
                }
            },
        )
    }
    renameDay?.let { d ->
        var name by remember(d.id) { mutableStateOf(d.name) }
        AlertDialog(
            onDismissRequest = { renameDay = null },
            title = { Text(tr("Tag umbenennen", "Rename day")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { viewModel.renameDay(d, name); renameDay = null }, enabled = name.isNotBlank()) { Text(tr("Speichern", "Save")) } },
            dismissButton = { TextButton(onClick = { renameDay = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
    deleteDay?.let { d ->
        AlertDialog(
            onDismissRequest = { deleteDay = null },
            title = { Text(tr("Tag löschen?", "Delete day?")) },
            text = { Text(tr("\"${d.name}\" mit allen geplanten Übungen wird aus dieser Woche entfernt.", "\"${d.name}\" with all planned exercises is removed from this week.")) },
            confirmButton = { TextButton(onClick = { viewModel.deleteDay(d); deleteDay = null }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { deleteDay = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
    if (deleteWeek) {
        AlertDialog(
            onDismissRequest = { deleteWeek = false },
            title = { Text(tr("Woche löschen?", "Delete week?")) },
            text = { Text(tr("Die Woche und alle ihre Tage werden entfernt.", "The week and all its days are removed.")) },
            confirmButton = { TextButton(onClick = { viewModel.deleteWeek(); deleteWeek = false }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { deleteWeek = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

private val CollapsedSaver = androidx.compose.runtime.saveable.Saver<Set<Long>, LongArray>(
    save = { it.toLongArray() },
    restore = { it.toSet() },
)

/** Liefert Gerätekatalog (Strichfiguren) und Anzeige-Einstellungen für den Plan-Editor. */
class PlanDisplayViewModel(
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    store: de.gymtracker.data.settings.SettingsStore,
) : androidx.lifecycle.ViewModel() {
    val settings = store.settings
    private val motions = HashMap<Pair<Long, List<de.gymtracker.core.model.Muscle>>, de.gymtracker.core.machines.MotionSpec>()
    fun motionFor(e: de.gymtracker.data.db.entity.ExerciseEntity, primary: List<de.gymtracker.core.model.Muscle>) = motions.getOrPut(e.id to primary) { catalog.motionFor(e, primary) }
}

@Composable
private fun DayHeader(
    day: ProgramDayWithExercises,
    open: Boolean,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    weekday: String,
    onWeekday: () -> Unit,
    dragHandle: Modifier,
    dragged: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val count = day.exercises.size
    androidx.compose.material3.Surface(
        color = if (dragged) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = if (open) 0.dp else 22.dp, bottomEnd = if (open) 0.dp else 22.dp),
        modifier = modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Row(
            Modifier.clickable(onClick = onToggle).padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(de.gymtracker.core.program.WeekdaySchedule.cleanName(day.day.name), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$weekday · " + if (count == 1) tr("1 Übung", "1 exercise") else tr("$count Übungen", "$count exercises"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            de.gymtracker.ui.common.RevealArrow(
                open,
                contentDescription = if (open) tr("Einklappen", "Collapse") else tr("Ausklappen", "Expand"),
            )
            if (canMoveUp || canMoveDown) DragGrip(dragHandle)
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Tagesmenü", "Day menu")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Umbenennen", "Rename")) }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text(tr("Wochentage festlegen", "Set weekdays")) }, onClick = { menu = false; onWeekday() })
                    if (canMoveUp) DropdownMenuItem(text = { Text(tr("Nach oben", "Move up")) }, onClick = { menu = false; onMove(-1) })
                    if (canMoveDown) DropdownMenuItem(text = { Text(tr("Nach unten", "Move down")) }, onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text(tr("Duplizieren", "Duplicate")) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(tr("Tag löschen", "Delete day")) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

private data class Drag(val id: Long, val order: List<Long>, val lift: Float)

@Composable
private fun DragGrip(modifier: Modifier) {
    Box(modifier.size(width = 32.dp, height = 48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.DragHandle, contentDescription = tr("Zum Verschieben ziehen", "Drag to move"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** Versatz der Zeile [id], solange [dragged] gezogen wird: Überholte Nachbarn machen Platz. */
@Composable
private fun dragShift(ids: List<Long>, heights: Map<Long, Int>, id: Long, dragged: Long?, lift: Float): Float {
    val target = if (dragged == null || dragged == id) 0f else {
        val from = ids.indexOf(dragged)
        val to = dropIndex(ids.map { heights[it] ?: 1 }, from, lift)
        val room = (heights[dragged] ?: 0).toFloat()
        when (ids.indexOf(id)) {
            in (from + 1)..to -> -room
            in to..<from -> room
            else -> 0f
        }
    }
    // Ohne laufenden Zug sofort 0, sonst sprängen die Zeilen nach dem Speichern.
    val shift by animateFloatAsState(target, if (dragged != null) spring() else snap())
    return if (dragged == null) 0f else shift
}

@Composable
private fun PlannedExerciseRow(
    dragHandle: Modifier,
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
    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(de.gymtracker.ui.common.nestedShape(12.dp))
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
            val motion = remember(pe.exercise.id, pe.primary) { display.motionFor(pe.exercise, pe.primary) }
            Box(
                Modifier
                    .padding(start = 6.dp, end = 12.dp)
                    .size(44.dp)
                    .clip(de.gymtracker.ui.common.nestedShape(10.dp)),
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
            DragGrip(dragHandle)
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Übungsmenü", "Exercise menu")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (pe.exercise.isCardio) tr("Dauer bearbeiten", "Edit duration") else tr("Sätze bearbeiten", "Edit sets")) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Nach oben", "Move up")) },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                        enabled = canMoveUp,
                        onClick = { menu = false; onMove(-1) },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Nach unten", "Move down")) },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                        enabled = canMoveDown,
                        onClick = { menu = false; onMove(1) },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Entfernen", "Remove")) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = { menu = false; onRemove() },
                    )
                }
            }
        }
    }
}

/** Kurze Zeile für den Plan-Editor: "2×8 · SS A", RIR und Pause nur, wenn in den Einstellungen aktiviert. */
internal fun compactSummary(pe: PlannedExerciseWithSets, showRir: Boolean, showRest: Boolean): String {
    pe.plannedExercise.cardioMinutes?.let { return "$it min" }
    val working = pe.sets.sortedBy { it.position }
    val first = working.firstOrNull() ?: return tr("keine Sätze", "no sets")
    val reps = if (first.repsMin == first.repsMax) "${first.repsMin}" else "${first.repsMin}–${first.repsMax}"
    val parts = mutableListOf("${working.size}×$reps")
    if (showRir) first.targetRir?.let { parts += "RIR $it" }
    if (showRest) parts += tr("${pe.plannedExercise.restSeconds} s Pause", "${pe.plannedExercise.restSeconds} s rest")
    pe.plannedExercise.supersetGroup?.let { parts += tr("Supersatz ${de.gymtracker.ui.training.WorkoutMarks.supersetLetter(it)}", "Superset ${de.gymtracker.ui.training.WorkoutMarks.supersetLetter(it)}") }
    return parts.joinToString(" · ")
}

@Composable
private fun HeaderDialog(name: String, goal: ProgramGoal, notes: String, onDismiss: () -> Unit, onSave: (String, ProgramGoal, String) -> Unit) {
    var n by remember { mutableStateOf(name) }
    var g by remember { mutableStateOf(goal) }
    var no by remember { mutableStateOf(notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Plan bearbeiten", "Edit plan")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(n, { n = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramGoal.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = g == it, onClick = { g = it }, label = { Text(it.label()) }) }
                }
                OutlinedTextField(no, { no = it }, label = { Text(tr("Notizen", "Notes")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n, g, no) }, enabled = n.isNotBlank()) { Text(tr("Speichern", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

/** Zieldauer und Notiz einer Cardioübung im Plan. */
@Composable
private fun CardioTargetDialog(pe: PlannedExerciseWithSets, onDismiss: () -> Unit, onSave: (Int, String) -> Unit) {
    val range = de.gymtracker.core.program.PlanDefaults.CARDIO_MINUTES
    var text by remember { mutableStateOf((pe.plannedExercise.cardioMinutes ?: de.gymtracker.core.program.PlanDefaults.CARDIO_DEFAULT_MINUTES).toString()) }
    var notes by remember { mutableStateOf(pe.plannedExercise.notes) }
    val minutes = text.toIntOrNull()?.takeIf { it in range }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pe.exercise.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text, { text = it.filter(Char::isDigit) },
                    label = { Text(tr("Dauer (Minuten)", "Duration (minutes)")) }, isError = minutes == null, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(notes, { notes = it }, label = { Text(tr("Notiz", "Note")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { minutes?.let { onSave(it, notes) } }, enabled = minutes != null) { Text(tr("Speichern", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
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
                    OutlinedTextField(setCount, { setCount = it.filter(Char::isDigit) }, label = { Text(tr("Sätze", "Sets")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(rir, { rir = it.filter(Char::isDigit).take(1) }, label = { Text(tr("RIR (0–6)", "RIR (0–6)")) }, trailingIcon = { InfoButton(GlossaryTerm.RIR) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(repsMin, { repsMin = it.filter(Char::isDigit) }, label = { Text(tr("Wdh. von", "Reps from")) }, trailingIcon = { InfoButton(GlossaryTerm.REP_RANGE) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(repsMax, { repsMax = it.filter(Char::isDigit) }, label = { Text(tr("bis", "to")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(rest, { rest = it.filter(Char::isDigit) }, label = { Text(tr("Pause (s)", "Rest (s)")) }, trailingIcon = { InfoButton(GlossaryTerm.REST) }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(superset, { superset = it.filter(Char::isDigit).take(2) }, label = { Text(tr("Supersatz-Nr.", "Superset no.")) }, trailingIcon = { InfoButton(GlossaryTerm.SUPERSET) }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
                LabelWithInfo(tr("Progression", "Progression"), rule.glossary(), MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressionRule.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = rule == it, onClick = { rule = it }, label = { Text(it.label()) }) }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text(tr("Notiz", "Note")) }, modifier = Modifier.fillMaxWidth())
                if (scheme == null) Text(tr("Bitte gültige Werte eingeben (Wdh. von ≤ bis, RIR 0–6).", "Please enter valid values (reps from ≤ to, RIR 0–6)."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { scheme?.let { onSave(it, superset.toIntOrNull(), notes) } }, enabled = scheme != null) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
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
        title = { Text(tr("Werte für alle Übungen", "Values for all exercises")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    tr("Überschreibt Sätze, Wiederholungen, RIR, Pause und Progression. Supersätze und Notizen bleiben.", "Overwrites sets, reps, RIR, rest and progression. Supersets and notes are kept."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.gymtracker.ui.common.StickFilterChip(selected = !onlyWeek, onClick = { onlyWeek = false }, label = { Text(tr("Ganzer Plan", "Whole plan")) })
                    de.gymtracker.ui.common.StickFilterChip(selected = onlyWeek, onClick = { onlyWeek = true }, label = { Text(tr("Nur diese Woche", "This week only")) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(setCount, { setCount = it.filter(Char::isDigit) }, label = { Text(tr("Sätze", "Sets")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(rir, { rir = it.filter(Char::isDigit).take(1) }, label = { Text(tr("RIR (0–6)", "RIR (0–6)")) }, trailingIcon = { InfoButton(GlossaryTerm.RIR) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(repsMin, { repsMin = it.filter(Char::isDigit) }, label = { Text(tr("Wdh. von", "Reps from")) }, trailingIcon = { InfoButton(GlossaryTerm.REP_RANGE) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(repsMax, { repsMax = it.filter(Char::isDigit) }, label = { Text(tr("bis", "to")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(rest, { rest = it.filter(Char::isDigit) }, label = { Text(tr("Pause (s)", "Rest (s)")) }, trailingIcon = { InfoButton(GlossaryTerm.REST) }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
                LabelWithInfo(tr("Progression", "Progression"), rule.glossary(), MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressionRule.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = rule == it, onClick = { rule = it }, label = { Text(it.label()) }) }
                }
                if (scheme == null) Text(tr("Bitte gültige Werte eingeben (Wdh. von ≤ bis, RIR 0–6).", "Please enter valid values (reps from ≤ to, RIR 0–6)."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { scheme?.let { onSave(it, onlyWeek) } }, enabled = scheme != null) { Text(tr("Auf alle anwenden", "Apply to all")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}
