package de.gymtracker.ui.plans

import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberOpenFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import de.gymtracker.ui.common.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) { Icon(Icons.Filled.Add, contentDescription = "Neuer Plan") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(onClick = onGenerate, modifier = Modifier.weight(1f)) { Text("Plan generieren") }
                    OutlinedButton(onClick = { showTemplates = true }, modifier = Modifier.weight(1f)) { Text("Vorlage wählen") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.gymtracker.ui.common.StickFilterChip(selected = !archived, onClick = { viewModel.showArchived.value = false }, label = { Text("Aktuell") })
                    de.gymtracker.ui.common.StickFilterChip(selected = archived, onClick = { viewModel.showArchived.value = true }, label = { Text("Archiv") })
                    Box(Modifier.weight(1f))
                    OutlinedButton(onClick = { openFile() }) {
                        Text("Importieren")
                    }
                }
            }
            if (programs.isEmpty()) {
                item {
                    Text(
                        if (archived) "Keine archivierten Pläne." else "Noch kein Plan. Lege mit + einen an oder importiere eine Datei.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(programs, key = { it.id }) { p ->
Box(Modifier.animateItem()) {
                ProgramCard(
                    program = p,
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
        }
    }

    incoming?.let { file ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImport,
            title = { Text("Plan importieren?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium)
                    Text(PlanFiles.summary(file), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Übungen, die es hier nicht gibt, werden als eigene Übungen angelegt. Der Plan wird als neuer, inaktiver Plan gespeichert.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = viewModel::confirmImport) { Text("Importieren") } },
            dismissButton = { TextButton(onClick = viewModel::dismissImport) { Text("Abbrechen") } },
        )
    }

    if (showTemplates) {
        TemplatePickerDialog(
            onDismiss = { showTemplates = false },
            onPick = { template, deload ->
                showTemplates = false
                viewModel.createFromTemplate(template, deload, onOpen)
            },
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
            title = { Text("Plan löschen?") },
            text = { Text("\"${p.name}\" wird endgültig gelöscht. Bereits absolvierte Trainings bleiben erhalten.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(p.id); confirmDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun ProgramCard(
    program: ProgramEntity,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = if (program.isActive) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(program.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    program.goal.label() + " · " + program.source.label(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (program.isActive) AssistChip(onClick = {}, label = { Text("Aktiv") })
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Mehr") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!program.isArchived && !program.isActive) {
                        DropdownMenuItem(text = { Text("Als aktiven Plan setzen") }, onClick = { menu = false; onActivate() })
                    }
                    DropdownMenuItem(text = { Text("Duplizieren") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Teilen …") }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text("Speichern unter …") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(
                        text = { Text(if (program.isArchived) "Wiederherstellen" else "Archivieren") },
                        onClick = { menu = false; onArchive() },
                    )
                    DropdownMenuItem(text = { Text("Löschen") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun CreateProgramDialog(onDismiss: () -> Unit, onCreate: (String, ProgramGoal) -> Unit) {
    var name by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf(ProgramGoal.HYPERTROPHY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuer Plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Ziel", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramGoal.entries.forEach {
                        de.gymtracker.ui.common.StickFilterChip(selected = goal == it, onClick = { goal = it }, label = { Text(it.label()) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, goal) }, enabled = name.isNotBlank()) { Text("Anlegen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
/** Auswahl einer Programmvorlage: Liste mit Kurzbeschreibung und Level, danach optional Deload-Woche. */
@Composable
private fun TemplatePickerDialog(onDismiss: () -> Unit, onPick: (ProgramTemplate, Boolean) -> Unit) {
    var selected by remember { mutableStateOf<ProgramTemplate?>(null) }
    var deload by remember { mutableStateOf(false) }
    val current = selected
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(current?.name ?: "Vorlage wählen") },
        text = {
            if (current == null) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProgramTemplates.ALL, key = { it.id }) { t ->
                        Card(onClick = { selected = t; deload = false }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(t.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${t.level.label} · ${t.goal.label} · ${t.weeks.size} ${if (t.weeks.size == 1) "Woche" else "Wochen"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (t.level == TemplateLevel.BEGINNER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                )
                                Text(t.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.description, style = MaterialTheme.typography.bodyMedium)
                    current.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    if (current.goal == ProgramGoal.STRENGTH) {
                        de.gymtracker.ui.common.LabelWithInfo(
                            "Trainingsmaximum",
                            de.gymtracker.core.glossary.GlossaryTerm.TRAINING_MAX,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (current.optionalDeload != null) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(checked = deload, onCheckedChange = { deload = it })
                            Text("Deload-Woche anhängen (optional)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.DELOAD)
                        }
                    }
                    Text(
                        "Übungen, die in deiner Datenbank fehlen, werden ausgelassen. Pausen folgen deiner Einstellung, alles lässt sich danach im Plan ändern.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (current != null) TextButton(onClick = { onPick(current, deload) }) { Text("Plan anlegen") }
        },
        dismissButton = {
            if (current != null) TextButton(onClick = { selected = null }) { Text("Zurück") }
            else TextButton(onClick = onDismiss) { Text("Abbrechen") }
        },
    )
}
