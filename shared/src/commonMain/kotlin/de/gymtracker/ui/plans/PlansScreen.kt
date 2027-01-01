package de.gymtracker.ui.plans

import de.gymtracker.ui.common.moveItem
import androidx.compose.foundation.layout.offset
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DayOfWeek
import de.gymtracker.core.time.today
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.AppCard
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.Alignment
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberOpenFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import de.gymtracker.ui.common.FloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.program.ProgramTemplate
import de.gymtracker.core.program.ProgramTemplates
import de.gymtracker.core.program.TemplateLevel
import de.gymtracker.data.db.entity.ProgramEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansScreen(
    onOpen: (Long) -> Unit,
    onGenerate: () -> Unit,
    viewModel: PlansViewModel = appViewModel(),
) {
    val programs by viewModel.programs.collectAsState()
    val archived by viewModel.showArchived.collectAsState()
    val message by viewModel.message.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ProgramEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val incoming by viewModel.incoming.collectAsState()
    val shareFile = de.gymtracker.ui.common.rememberShareFile()
    val saveFile = rememberSaveFile("application/octet-stream", viewModel::export)
    val openFile = rememberOpenFile(listOf("application/json", "text/plain", "application/octet-stream"), viewModel::import)

    // Von außen geöffnete Plandatei (Öffnen mit Stickpump): Vorschau zeigen.
    val external by de.gymtracker.AppState.incomingPlan.collectAsState()
    LaunchedEffect(external) {
        external?.let {
            de.gymtracker.AppState.incomingPlan.value = null
            viewModel.import(it)
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.message.value = null
        }
    }

    if (showTemplates) {
        TemplatePage(
            onBack = { showTemplates = false },
            onPick = { template, deload ->
                showTemplates = false
                viewModel.createFromTemplate(template, deload, onOpen)
            },
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.aboveDock()) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(tr("Pläne", "Plans"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() }) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlanAction(Icons.Filled.AutoAwesome, tr("Generieren", "Generate"), onGenerate, Modifier.weight(1f))
                    PlanAction(Icons.Filled.ViewList, tr("Vorlage", "Template"), { showTemplates = true }, Modifier.weight(1f))
                    PlanAction(Icons.Filled.FileDownload, tr("Importieren", "Import"), { openFile() }, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.gymtracker.ui.common.StickFilterChip(selected = !archived, onClick = { viewModel.showArchived.value = false }, label = { Text(tr("Aktuell", "Current")) })
                    de.gymtracker.ui.common.StickFilterChip(selected = archived, onClick = { viewModel.showArchived.value = true }, label = { Text(tr("Archiv", "Archive")) })
                }
            }
            if (programs.isEmpty()) {
                item {
                    Text(
                        if (archived) tr("Keine archivierten Pläne.", "No archived plans.") else tr("Noch kein Plan. Generiere einen, wähle eine Vorlage oder lege unten einen eigenen an.", "No plan yet. Generate one, choose a template or create your own below."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(programs, key = { it.id }) { p ->
                val days by produceState(emptySet<DayOfWeek>(), p) { value = viewModel.trainingDays(p.id) }
                Box(moveItem()) {
                    ProgramCard(
                        program = p,
                        days = days,
                        onOpen = { onOpen(p.id) },
                        onActivate = { viewModel.activate(p.id) },
                        onDuplicate = { viewModel.duplicate(p) },
                        onArchive = { viewModel.setArchived(p.id, !p.isArchived) },
                        onShare = { viewModel.share(p.id, shareFile) },
                        onExport = {
                            viewModel.pendingExportId = p.id
                            saveFile(PlanFiles.fileName(p.name))
                        },
                        onDelete = { confirmDelete = p },
                    )
                }
            }
            item {
                AppCard(Modifier.fillMaxWidth(), onClick = { showCreate = true }) {
                    Text(tr("+ Eigenen Plan anlegen", "+ Create your own plan"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }

    incoming?.let { file ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImport,
            title = { Text(tr("Plan importieren?", "Import plan?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium)
                    Text(PlanFiles.summary(file), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("Übungen, die es hier nicht gibt, werden als eigene Übungen angelegt. Der Plan wird als neuer, inaktiver Plan gespeichert.", "Exercises that do not exist here are created as custom exercises. The plan is saved as a new, inactive plan."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = viewModel::confirmImport) { Text(tr("Importieren", "Import")) } },
            dismissButton = { TextButton(onClick = viewModel::dismissImport) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }

    if (showCreate) {
        CreateProgramDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, goal ->
                showCreate = false
                viewModel.create(name, goal, onOpen)
            },
        )
    }
    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(tr("Plan löschen?", "Delete plan?")) },
            text = { Text(tr("\"${p.name}\" kommt für 7 Tage in den Papierkorb. Bereits absolvierte Trainings bleiben erhalten.", "\"${p.name}\" goes to the trash for 7 days. Workouts already completed are kept.")) },
            confirmButton = { TextButton(onClick = { viewModel.delete(p.id); confirmDelete = null }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

@Composable
private fun ProgramCard(
    program: ProgramEntity,
    days: Set<DayOfWeek>,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val today = today(TimeZone.currentSystemDefault()).dayOfWeek
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(program.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(
                        days.size.takeIf { it > 0 }?.let { tr("$it× pro Woche", "$it× per week") },
                        program.goal.label(),
                        program.source.label(),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (program.isActive) Badge(tr("Aktiv", "Active"))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Mehr", "More")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!program.isArchived && !program.isActive) {
                        DropdownMenuItem(text = { Text(tr("Als aktiven Plan setzen", "Set as active plan")) }, onClick = { menu = false; onActivate() })
                    }
                    DropdownMenuItem(text = { Text(tr("Duplizieren", "Duplicate")) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(tr("Teilen …", "Share …")) }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text(tr("Speichern unter …", "Save as …")) }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(
                        text = { Text(if (program.isArchived) tr("Wiederherstellen", "Restore") else tr("Archivieren", "Archive")) },
                        onClick = { menu = false; onArchive() },
                    )
                    DropdownMenuItem(text = { Text(tr("Löschen", "Delete")) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            DayOfWeek.entries.forEach { d ->
                val planned = d in days
                val color = when {
                    planned && d == today -> MaterialTheme.appColors.coral
                    planned -> MaterialTheme.colorScheme.surfaceVariant
                    else -> Color.Transparent
                }
                Surface(color = color, shape = MaterialTheme.shapes.small) {
                    Text(
                        WeekdaySchedule.shortLabel(d), style = MaterialTheme.typography.labelMedium,
                        color = if (planned && d == today) Color.Black else if (planned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    AppCard(modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun CreateProgramDialog(onDismiss: () -> Unit, onCreate: (String, ProgramGoal) -> Unit) {
    var name by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf(ProgramGoal.HYPERTROPHY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Neuer Plan", "New plan")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(tr("Ziel", "Goal"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramGoal.entries.forEach {
                        de.gymtracker.ui.common.StickFilterChip(selected = goal == it, onClick = { goal = it }, label = { Text(it.label()) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, goal) }, enabled = name.isNotBlank()) { Text(tr("Anlegen", "Create")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

/** Vorlagen als eigene Seite, nach Level und Trainingstagen sortiert; Antippen klappt eine Vorlage auf. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TemplatePage(onBack: () -> Unit, onPick: (ProgramTemplate, Boolean) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var deload by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = dockPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) }
                Text(tr("Vorlagen", "Templates"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            }
        }
        ProgramTemplates.SORTED.groupBy { it.level }.forEach { (level, templates) ->
            item { Text(level.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }) }
            items(templates, key = { it.id }) { t ->
                val expanded = open == t.id
                AppCard(Modifier.fillMaxWidth(), onClick = { open = if (expanded) null else t.id; deload = false }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                tr("${t.goal.label()} · ${t.weeks.size} ${if (t.weeks.size == 1) "Woche" else "Wochen"}", "${t.goal.label()} · ${t.weeks.size} ${if (t.weeks.size == 1) "week" else "weeks"}"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Badge("${t.daysPerWeek}×")
                    }
                    Reveal(expanded) {
                        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(t.description, style = MaterialTheme.typography.bodyMedium)
                            t.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            if (t.goal == ProgramGoal.STRENGTH) {
                                de.gymtracker.ui.common.LabelWithInfo(tr("Trainingsmaximum", "Training max"), de.gymtracker.core.glossary.GlossaryTerm.TRAINING_MAX, style = MaterialTheme.typography.labelLarge)
                            }
                            if (t.optionalDeload != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    androidx.compose.material3.Checkbox(checked = deload, onCheckedChange = { deload = it })
                                    Text(tr("Deload-Woche anhängen (optional)", "Append deload week (optional)"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.DELOAD)
                                }
                            }
                            Text(
                                tr("Übungen, die in deiner Datenbank fehlen, werden ausgelassen. Pausen folgen deiner Einstellung, alles lässt sich danach im Plan ändern.", "Exercises missing from your database are left out. Rests follow your setting, everything can be changed in the plan afterwards."),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            de.gymtracker.ui.common.Button(onClick = { onPick(t, deload) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Diese Vorlage wählen", "Use this template")) }
                        }
                    }
                }
            }
        }
    }
}
