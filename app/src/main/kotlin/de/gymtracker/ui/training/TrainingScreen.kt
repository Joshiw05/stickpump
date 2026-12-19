package de.gymtracker.ui.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.R
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat

@Composable
fun TrainingScreen(
    onOpenWorkout: () -> Unit,
    onOpenSession: (Long) -> Unit,
    viewModel: TrainingViewModel = hiltViewModel(),
) {
    val running by viewModel.running.collectAsState()
    val history by viewModel.history.collectAsState()
    val nextDay by viewModel.nextDay.collectAsState()
    var chooseDay by remember { mutableStateOf(false) }
    var chooseGym by remember { mutableStateOf(false) }
    val gyms by viewModel.gymList.collectAsState()
    val activeGym = gyms.firstOrNull { it.profile.isDefault }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val r = running
            if (r != null) {
                Card(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenWorkout),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.training_running), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.training_started_at, r.startedAt.formatTime()))
                        Button(onClick = onOpenWorkout, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.training_resume))
                        }
                    }
                }
            } else {
                val next = nextDay
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (next != null) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Nächstes Training", style = MaterialTheme.typography.labelLarge)
                                Text(next.dayName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "${next.program.name} · Woche ${next.weekNumber}/${next.totalWeeks} · ${next.exerciseCount} Übungen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { viewModel.startDay(next.dayId) { onOpenWorkout() } },
                                    enabled = next.exerciseCount > 0,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Training starten") }
                                if (next.weekDays.size > 1) {
                                    TextButton(onClick = { chooseDay = true }) { Text("Anderen Tag wählen") }
                                }
                            }
                        }
                    }
                    if (activeGym != null) {
                        TextButton(onClick = { if (gyms.size > 1) chooseGym = true }, enabled = gyms.size > 1) {
                            Text("Gym: ${activeGym.profile.name}" + if (gyms.size > 1) " (wechseln)" else "")
                        }
                    }
                    OutlinedButton(onClick = { viewModel.start { onOpenWorkout() } }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (next != null) "Freies Training" else stringResource(R.string.training_start))
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.training_history), style = MaterialTheme.typography.titleMedium)
        }
        if (history.isEmpty()) {
            item { Text(stringResource(R.string.training_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(history, key = { it.session.id }) { h ->
            Card(Modifier.fillMaxWidth().clickable { onOpenSession(h.session.id) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(h.session.name.ifBlank { h.session.startedAt.formatDate() }, style = MaterialTheme.typography.titleMedium)
                    val minutes = h.session.duration()?.toMinutes() ?: 0
                    Text(
                        stringResource(
                            R.string.training_history_line,
                            h.session.startedAt.formatDate(),
                            minutes,
                            h.exerciseCount,
                            h.workingSets,
                            NumberInput.formatWeight(h.tonnageKg / 1000.0),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    h.cardio.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (chooseGym) {
        AlertDialog(
            onDismissRequest = { chooseGym = false },
            title = { Text("Gym wählen") },
            text = {
                Column {
                    gyms.forEach { g ->
                        TextButton(onClick = { chooseGym = false; viewModel.selectGym(g.profile.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(g.profile.name + if (g.profile.isDefault) " ✓" else "")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseGym = false }) { Text("Abbrechen") } },
        )
    }
    val next = nextDay
    if (chooseDay && next != null) {
        AlertDialog(
            onDismissRequest = { chooseDay = false },
            title = { Text("Tag wählen") },
            text = {
                Column {
                    next.weekDays.forEach { (id, name) ->
                        TextButton(onClick = { chooseDay = false; viewModel.startDay(id) { onOpenWorkout() } }, modifier = Modifier.fillMaxWidth()) { Text(name) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseDay = false }) { Text("Abbrechen") } },
        )
    }
}
