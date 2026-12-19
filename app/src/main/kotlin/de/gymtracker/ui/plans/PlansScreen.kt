package de.gymtracker.ui.plans

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.db.entity.ProgramEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansScreen(
    onOpen: (Long) -> Unit,
    onGenerate: () -> Unit,
    viewModel: PlansViewModel = hiltViewModel(),
) {
    val programs by viewModel.programs.collectAsState()
    val archived by viewModel.showArchived.collectAsState()
    val message by viewModel.message.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ProgramEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(uri)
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
                androidx.compose.material3.Button(onClick = onGenerate, modifier = Modifier.fillMaxWidth()) { Text("Plan generieren") }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !archived, onClick = { viewModel.showArchived.value = false }, label = { Text("Aktuell") })
                    FilterChip(selected = archived, onClick = { viewModel.showArchived.value = true }, label = { Text("Archiv") })
                    Box(Modifier.weight(1f))
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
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
                ProgramCard(
                    program = p,
                    onOpen = { onOpen(p.id) },
                    onActivate = { viewModel.activate(p.id) },
                    onDuplicate = { viewModel.duplicate(p) },
                    onArchive = { viewModel.setArchived(p.id, !p.isArchived) },
                    onExport = {
                        viewModel.pendingExportId = p.id
                        exportLauncher.launch(p.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifBlank { "Plan" } + ".json")
                    },
                    onDelete = { confirmDelete = p },
                )
            }
        }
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
                    DropdownMenuItem(text = { Text("Exportieren") }, onClick = { menu = false; onExport() })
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
                        FilterChip(selected = goal == it, onClick = { goal = it }, label = { Text(it.label()) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, goal) }, enabled = name.isNotBlank()) { Text("Anlegen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
