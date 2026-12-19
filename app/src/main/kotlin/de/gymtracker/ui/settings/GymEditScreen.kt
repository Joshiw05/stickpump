package de.gymtracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.ui.gym.StackDialog
import de.gymtracker.ui.gym.formatNumberList
import de.gymtracker.ui.gym.parseNumberList
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymEditScreen(
    onBack: () -> Unit,
    viewModel: GymEditViewModel = hiltViewModel(),
) {
    val data by viewModel.profile.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var editStack by remember { mutableStateOf<MachineStackEntity?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(data?.profile?.name.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { padding ->
        val g = data ?: return@Scaffold
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GymForm(
                profile = g.profile,
                onSave = { viewModel.save(it); scope.launch { snackbar.showSnackbar("Gespeichert") } },
            )
            StacksSection(g, onEdit = { editStack = it })
            if (!g.profile.isDefault) {
                OutlinedButton(onClick = viewModel::setDefault, modifier = Modifier.fillMaxWidth()) { Text("Als Standard-Gym setzen") }
            }
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Gym löschen") }
        }
    }

    editStack?.let { s ->
        StackDialog(
            template = s,
            onDismiss = { editStack = null },
            onSave = { viewModel.saveStack(it); editStack = null },
            onDelete = { viewModel.deleteStack(s); editStack = null },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Gym löschen?") },
            text = { Text("Profil und seine Gewichtsstapel werden gelöscht. Bereits absolvierte Trainings bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete { ok ->
                        if (ok) onBack() else scope.launch { snackbar.showSnackbar("Das letzte Gym kann nicht gelöscht werden") }
                    }
                }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GymForm(profile: GymProfileEntity, onSave: (GymProfileEntity) -> Unit) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var equipment by remember(profile.id) { mutableStateOf(profile.equipment) }
    var bar by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.barWeightKg)) }
    var ez by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.ezBarWeightKg)) }
    var plates by remember(profile.id) { mutableStateOf(formatNumberList(profile.platesKg)) }
    var dbMin by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.dumbbellMinKg)) }
    var dbMax by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.dumbbellMaxKg)) }
    var dbStep by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.dumbbellStepKg)) }
    var cable by remember(profile.id) { mutableStateOf(NumberInput.formatWeight(profile.cableStepKg)) }

    val barV = NumberInput.parseWeight(bar)
    val ezV = NumberInput.parseWeight(ez)
    val platesV = parseNumberList(plates)
    val dbMinV = NumberInput.parseWeight(dbMin)
    val dbMaxV = NumberInput.parseWeight(dbMax)
    val dbStepV = NumberInput.parseWeight(dbStep)
    val cableV = NumberInput.parseWeight(cable)
    val valid = name.isNotBlank() && barV != null && barV > 0 && ezV != null && ezV > 0 && platesV != null && platesV.isNotEmpty() &&
        dbMinV != null && dbMaxV != null && dbStepV != null && dbStepV > 0 && dbMaxV >= dbMinV && cableV != null && cableV > 0
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Verfügbares Equipment", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Equipment.entries.forEach { e ->
                FilterChip(
                    selected = e in equipment,
                    onClick = { equipment = if (e in equipment) equipment - e else equipment + e },
                    label = { Text(e.label) },
                )
            }
        }
        Text("Langhantel", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(bar, { bar = it }, label = { Text("Stange (kg)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
            OutlinedTextField(ez, { ez = it }, label = { Text("SZ-Stange (kg)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
            plates, { plates = it },
            label = { Text("Scheiben pro Seite (kg)") },
            supportingText = { Text("Mit Leerzeichen trennen, Komma als Dezimalzeichen") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text("Kurzhanteln", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(dbMin, { dbMin = it }, label = { Text("Min") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
            OutlinedTextField(dbMax, { dbMax = it }, label = { Text("Max") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
            OutlinedTextField(dbStep, { dbStep = it }, label = { Text("Schritt") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
        }
        Text("Kabelzug", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(cable, { cable = it }, label = { Text("Schritt (kg)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.fillMaxWidth())
        if (!valid) Text("Bitte Eingaben prüfen (alle Werte > 0, Max ≥ Min).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Button(
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                onSave(
                    profile.copy(
                        name = name.trim(),
                        equipment = equipment,
                        barWeightKg = barV!!,
                        ezBarWeightKg = ezV!!,
                        platesKg = platesV!!.distinct().sortedDescending(),
                        dumbbellMinKg = dbMinV!!,
                        dumbbellMaxKg = dbMaxV!!,
                        dumbbellStepKg = dbStepV!!,
                        cableStepKg = cableV!!,
                    ),
                )
            },
        ) { Text("Speichern") }
    }
}

@Composable
private fun StacksSection(g: GymProfileWithStacks, onEdit: (MachineStackEntity) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Gewichtsstapel", style = MaterialTheme.typography.titleSmall)
        if (g.stacks.isEmpty()) {
            Text(
                "Noch keine. Lege einen Stapel in der Detailansicht einer Maschinen- oder Kabel-Übung an.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        g.stacks.sortedBy { it.name.lowercase() }.forEach { s ->
            Card(Modifier.fillMaxWidth().clickable { onEdit(s) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(s.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stackSummary(s),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

fun stackSummary(s: MachineStackEntity): String {
    val base = "${NumberInput.formatWeight(s.minKg)}–${NumberInput.formatWeight(s.maxKg)} kg, Schritt ${NumberInput.formatWeight(s.stepKg)}"
    return if (s.addOnWeightsKg.isEmpty()) base else "$base, Zusatz ${formatNumberList(s.addOnWeightsKg)}"
}
