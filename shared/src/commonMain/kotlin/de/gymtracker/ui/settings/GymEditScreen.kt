package de.gymtracker.ui.settings

import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.core.model.WeightUnit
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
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
    onMachines: (Long) -> Unit,
    viewModel: GymEditViewModel = appViewModel(),
) {
    val data by viewModel.profile.collectAsState()
    val sections by viewModel.machines.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var editStack by remember { mutableStateOf<MachineStackEntity?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.aboveDock()) },
        topBar = {
            TopAppBar(
                title = { Text(data?.profile?.name.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        val g = data ?: return@Scaffold
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).aboveDock().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GymForm(
                profile = g.profile,
                machines = { MachinesCard(g.profile, sections) { onMachines(g.profile.id) } },
                onSave = { viewModel.save(it); scope.launch { snackbar.showSnackbar(tr("Gespeichert", "Saved")) } },
            )
            StacksSection(g, onEdit = { editStack = it })
            if (!g.profile.isDefault) {
                OutlinedButton(onClick = viewModel::setDefault, modifier = Modifier.fillMaxWidth()) { Text(tr("Als Standard-Gym setzen", "Set as default gym")) }
            }
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Gym löschen", "Delete gym")) }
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
            title = { Text(tr("Gym löschen?", "Delete gym?")) },
            text = { Text(tr("Profil und seine Gewichtsstapel werden gelöscht. Bereits absolvierte Trainings bleiben erhalten.", "The profile and its weight stacks are deleted. Workouts already completed are kept.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete { ok ->
                        if (ok) onBack() else scope.launch { snackbar.showSnackbar(tr("Das letzte Gym kann nicht gelöscht werden", "The last gym cannot be deleted")) }
                    }
                }) { Text(tr("Löschen", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GymForm(profile: GymProfileEntity, machines: @Composable () -> Unit, onSave: (GymProfileEntity) -> Unit) {
    val unit = LocalWeightUnit.current
    // Gesichert, weil man für die Geräte auf eine eigene Seite wechselt.
    var name by rememberSaveable(profile.id, unit) { mutableStateOf(profile.name) }
    var equipment by rememberSaveable(
        profile.id, unit,
        stateSaver = listSaver({ s -> s.map { it.name } }, { names -> Equipment.entries.filter { it.name in names }.toSet() }),
    ) { mutableStateOf(profile.equipment) }
    var bar by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.barWeightKg)) }
    var ez by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.ezBarWeightKg)) }
    var plates by rememberSaveable(profile.id, unit) { mutableStateOf(formatNumberList(profile.platesKg, unit)) }
    var dbMin by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.dumbbellMinKg)) }
    var dbMax by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.dumbbellMaxKg)) }
    var dbStep by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.dumbbellStepKg)) }
    var cable by rememberSaveable(profile.id, unit) { mutableStateOf(unit.display(profile.cableStepKg)) }

    val barV = unit.parse(bar)
    val ezV = unit.parse(ez)
    val platesV = parseNumberList(plates, unit)
    val dbMinV = unit.parse(dbMin)
    val dbMaxV = unit.parse(dbMax)
    val dbStepV = unit.parse(dbStep)
    val cableV = unit.parse(cable)
    val valid = name.isNotBlank() && barV != null && barV > 0 && ezV != null && ezV > 0 && platesV != null && platesV.isNotEmpty() &&
        dbMinV != null && dbMaxV != null && dbStepV != null && dbStepV > 0 && dbMaxV >= dbMinV && cableV != null && cableV > 0
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(tr("Name", "Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(tr("Verfügbares Equipment", "Available equipment"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Equipment.entries.forEach { e ->
                        de.gymtracker.ui.common.StickFilterChip(
                            selected = e in equipment,
                            onClick = { equipment = if (e in equipment) equipment - e else equipment + e },
                            label = { Text(e.label) },
                        )
                    }
                }
            }
        }
        machines()
        AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Langhantel", "Barbell"), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(bar, { bar = it }, label = { Text(tr("Stange (${unit.symbol})", "Bar (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                    OutlinedTextField(ez, { ez = it }, label = { Text(tr("SZ-Stange (${unit.symbol})", "EZ bar (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    plates, { plates = it },
                    label = { Text(tr("Scheiben pro Seite (${unit.symbol})", "Plates per side (${unit.symbol})")) },
                    supportingText = { Text(tr("Mit Leerzeichen trennen, Komma als Dezimalzeichen", "Separate with spaces, point as decimal separator")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Kurzhanteln", "Dumbbells"), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dbMin, { dbMin = it }, label = { Text(tr("Min (${unit.symbol})", "Min (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                    OutlinedTextField(dbMax, { dbMax = it }, label = { Text(tr("Max (${unit.symbol})", "Max (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                    OutlinedTextField(dbStep, { dbStep = it }, label = { Text(tr("Schritt (${unit.symbol})", "Step (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                }
            }
        }
        AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Kabelzug", "Cable machine"), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(cable, { cable = it }, label = { Text(tr("Schritt (${unit.symbol})", "Step (${unit.symbol})")) }, singleLine = true, keyboardOptions = dec, modifier = Modifier.fillMaxWidth())
            }
        }
        if (!valid) Text(tr("Bitte Eingaben prüfen (alle Werte > 0, Max ≥ Min).", "Please check your input (all values > 0, max ≥ min)."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
        ) { Text(tr("Speichern", "Save")) }
    }
}

@Composable
private fun MachinesCard(profile: GymProfileEntity, sections: List<MachineSection>, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Geräte", "Machines"), style = MaterialTheme.typography.titleSmall)
                val all = sections.flatMap { it.machines }
                val chosen = profile.machines?.toSet()
                Text(
                    if (chosen == null) tr("Alle vorhanden", "All available")
                    else all.count { it.isIn(chosen) }.let { tr("$it von ${all.size} vorhanden", "$it of ${all.size} available") },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun StacksSection(g: GymProfileWithStacks, onEdit: (MachineStackEntity) -> Unit) {
    val unit = LocalWeightUnit.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Gewichtsstapel", "Weight stacks"), style = MaterialTheme.typography.titleSmall)
        if (g.stacks.isEmpty()) {
            Text(
                tr("Noch keine. Lege einen Stapel in der Detailansicht einer Maschinen- oder Kabel-Übung an.", "None yet. Create a stack in the detail view of a machine or cable exercise."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        g.stacks.sortedBy { it.name.lowercase() }.forEach { s ->
            Card(Modifier.fillMaxWidth().clickable { onEdit(s) }) {
                de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stackSummary(s, unit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

fun stackSummary(s: MachineStackEntity, unit: WeightUnit = WeightUnit.KG): String {
    val base = tr("${unit.display(s.minKg)}–${unit.display(s.maxKg)} ${unit.symbol}, Schritt ${unit.display(s.stepKg)}", "${unit.display(s.minKg)}–${unit.display(s.maxKg)} ${unit.symbol}, step ${unit.display(s.stepKg)}")
    return if (s.addOnWeightsKg.isEmpty()) base else tr("$base, Zusatz ${formatNumberList(s.addOnWeightsKg, unit)}", "$base, add-on ${formatNumberList(s.addOnWeightsKg, unit)}")
}
