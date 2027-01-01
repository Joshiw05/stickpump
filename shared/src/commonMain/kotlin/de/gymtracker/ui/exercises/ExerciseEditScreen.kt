package de.gymtracker.ui.exercises

import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.rememberPickVideo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.Button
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: ExerciseEditViewModel = appViewModel(),
) {
    val form by viewModel.form.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val pickVideo = rememberPickVideo { uri -> viewModel.update { it.copy(videoUri = uri) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (form.id == 0L) Res.string.edit_title_new else Res.string.edit_title_edit))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) }
                },
                actions = {
                    TextButton(enabled = form.isValid && loaded, onClick = { viewModel.save(onSaved) }) {
                        Text(stringResource(Res.string.edit_save))
                    }
                },
            )
        },
    ) { padding ->
        if (!loaded) return@Scaffold
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).aboveDock().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = form.name,
                onValueChange = { v -> viewModel.update { it.copy(name = v) } },
                label = { Text(stringResource(Res.string.edit_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            EquipmentPicker(form.equipment) { e -> viewModel.update { it.copy(equipment = e) } }

            if (!form.isCardio) {
                Text(stringResource(Res.string.edit_primary_muscles), style = MaterialTheme.typography.titleSmall)
                MuscleChips(form.primary, viewModel::togglePrimary)
                Text(stringResource(Res.string.edit_secondary_muscles), style = MaterialTheme.typography.titleSmall)
                MuscleChips(form.secondary, viewModel::toggleSecondary)
            }

            OutlinedTextField(
                value = form.videoUri,
                onValueChange = { v -> viewModel.update { it.copy(videoUri = v) } },
                label = { Text(stringResource(Res.string.edit_video)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = pickVideo) {
                    Text(stringResource(Res.string.edit_video_pick))
                }
                if (form.videoUri.isNotEmpty()) {
                    TextButton(onClick = { viewModel.update { it.copy(videoUri = "") } }) {
                        Text(stringResource(Res.string.edit_video_clear))
                    }
                }
            }
            OutlinedTextField(
                value = form.instructions,
                onValueChange = { v -> viewModel.update { it.copy(instructions = v) } },
                label = { Text(stringResource(Res.string.edit_instructions)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = { v -> viewModel.update { it.copy(notes = v) } },
                label = { Text(stringResource(Res.string.edit_notes)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.save(onSaved) },
                enabled = form.isValid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(Res.string.edit_save)) }
        }
    }
}

@Composable
private fun EquipmentPicker(selected: Equipment, onSelect: (Equipment) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.edit_equipment) + ": " + selected.label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Equipment.entries.filter { it != Equipment.BENCH }.forEach { e ->
                DropdownMenuItem(text = { Text(e.label) }, onClick = { onSelect(e); open = false })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleChips(selected: Set<Muscle>, onToggle: (Muscle) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Muscle.entries.forEach { m ->
            de.gymtracker.ui.common.StickFilterChip(selected = m in selected, onClick = { onToggle(m) }, label = { Text(m.label) })
        }
    }
}
