package de.gymtracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import de.gymtracker.core.catalog.ExerciseSearch
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.IconButton
import de.gymtracker.ui.common.TextButton
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.appViewModel

/** Welche Geräte stehen im Gym? Jeder Haken gilt sofort. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymMachinesScreen(onBack: () -> Unit, viewModel: GymEditViewModel = appViewModel()) {
    val data by viewModel.profile.collectAsState()
    val sections by viewModel.machines.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    val words = ExerciseSearch.words(query)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Geräte", "Machines")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        val chosen = data?.let { it.profile.machines?.toSet() ?: sections.flatMap { s -> s.ids }.toSet() } ?: return@Scaffold
        LazyColumn(Modifier.padding(padding).aboveDock().padding(horizontal = 16.dp)) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Nicht gewählte Geräte sind im Übungsbrowser, im Plangenerator und beim Übungstausch ausgeblendet, solange dieses Gym ausgewählt ist. Deine Pläne und dein Verlauf bleiben unverändert.",
                            "Machines you don't select are hidden in the exercise browser, the plan generator and exercise swaps while this gym is selected. Your plans and history stay unchanged.",
                        ),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(query, { query = it }, placeholder = { Text(tr("Gerät suchen", "Search machines")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row {
                        TextButton(onClick = { viewModel.setMachines(sections.flatMap { it.ids }.toSet(), true) }) { Text(tr("Alle auswählen", "Select all")) }
                        TextButton(onClick = { viewModel.setMachines(sections.flatMap { it.ids }.toSet(), false) }) { Text(tr("Keine auswählen", "Select none")) }
                    }
                }
            }
            sections.forEach { s ->
                val shown = if (words.isEmpty()) s.machines else s.machines.filter { ExerciseSearch.matches(words, ExerciseSearch.haystack(listOf(it.name, s.title))) }
                if (shown.isEmpty()) return@forEach
                val expanded = words.isNotEmpty() || open == s.title
                item(key = "section-${s.title}") {
                    val count = s.machines.count { it.isIn(chosen) }
                    Row(Modifier.fillMaxWidth().clickable { open = if (open == s.title) "" else s.title }, verticalAlignment = Alignment.CenterVertically) {
                        TriStateCheckbox(
                            state = when (count) { 0 -> ToggleableState.Off; s.machines.size -> ToggleableState.On; else -> ToggleableState.Indeterminate },
                            onClick = { viewModel.setMachines(s.ids, count < s.machines.size) },
                            modifier = Modifier.semantics { contentDescription = tr("Alle von ${s.title}", "All of ${s.title}") },
                        )
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(s.title, style = MaterialTheme.typography.titleSmall)
                            Text(tr("$count von ${s.machines.size}", "$count of ${s.machines.size}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
                if (expanded) items(shown, key = { "${s.title}|${it.name}" }) { m ->
                    val on = m.isIn(chosen)
                    Row(
                        Modifier.fillMaxWidth().toggleable(value = on, role = Role.Checkbox, onValueChange = { viewModel.setMachines(m.ids, it) }).padding(start = 28.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                        Text(m.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
