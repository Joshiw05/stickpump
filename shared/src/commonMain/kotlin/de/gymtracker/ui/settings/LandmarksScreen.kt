package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.core.workout.NumberInput

/** Eigene Volumen-Richtwerte je Muskel (Sätze pro Woche). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandmarksScreen(onBack: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    var editing by remember { mutableStateOf<Muscle?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Volumen-Richtwerte", "Volume guidelines")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
                actions = {
                    TextButton(onClick = { confirmReset = true }, enabled = settings.landmarkOverrides.isNotEmpty()) { Text(tr("Zurücksetzen", "Reset")) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = dockPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                AppCard(Modifier.fillMaxWidth()) { Text(
                    tr("Gewichtete Sätze pro Muskel und Woche. MV: Erhaltung, MEV: Minimum für Wachstum, MAV: oberes Ende des produktiven Bereichs, ", "Weighted sets per muscle per week. MV: maintenance, MEV: minimum for growth, MAV: upper end of the productive range, ") +
                        tr("MRV: darüber kaum noch Zusatznutzen. Die Standardwerte stammen aus Studien und gelten für alle Muskeln gleich; individuell sind sie sehr verschieden.", "MRV: hardly any extra benefit beyond this. The defaults come from studies and are the same for every muscle; they vary a lot between people."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ) }
            }
            items(Muscle.entries, key = { it.name }) { m ->
                val lm = settings.landmarks(m)
                val custom = m in settings.landmarkOverrides
                AppCard(Modifier.fillMaxWidth(), onClick = { editing = m }) {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "MV ${fmt(lm.mv)} · MEV ${fmt(lm.mev)} · MAV ${fmt(lm.mav)} · MRV ${fmt(lm.mrv)}" + if (custom) tr(" · angepasst", " · customized") else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }

    editing?.let { m ->
        LandmarkDialog(m, settings.landmarks(m), viewModel, onDismiss = { editing = null })
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(tr("Alle Richtwerte zurücksetzen?", "Reset all guidelines?")) },
            text = { Text(tr("Alle angepassten Werte werden durch die Standardwerte ersetzt.", "All customized values are replaced by the defaults.")) },
            confirmButton = { TextButton(onClick = { viewModel.resetAllLandmarks(); confirmReset = false }) { Text(tr("Zurücksetzen", "Reset")) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

private fun fmt(v: Double) = NumberInput.formatWeight(v).localDecimal()

@Composable
private fun LandmarkDialog(muscle: Muscle, current: VolumeLandmarks, vm: SettingsViewModel, onDismiss: () -> Unit) {
    var mv by remember(muscle) { mutableStateOf(fmt(current.mv)) }
    var mev by remember(muscle) { mutableStateOf(fmt(current.mev)) }
    var mav by remember(muscle) { mutableStateOf(fmt(current.mav)) }
    var mrv by remember(muscle) { mutableStateOf(fmt(current.mrv)) }
    var error by remember(muscle) { mutableStateOf<String?>(null) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(muscle.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(mv, { mv = it; error = null }, label = { Text("MV") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(mev, { mev = it; error = null }, label = { Text("MEV") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(mav, { mav = it; error = null }, label = { Text("MAV") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(mrv, { mrv = it; error = null }, label = { Text("MRV") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { vm.resetLandmarks(muscle); onDismiss() }) { Text(tr("Standardwerte", "Defaults")) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val err = vm.setLandmarks(
                    muscle,
                    NumberInput.parseWeight(mv), NumberInput.parseWeight(mev), NumberInput.parseWeight(mav), NumberInput.parseWeight(mrv),
                )
                if (err == null) onDismiss() else error = err
            }) { Text(stringResource(Res.string.edit_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
