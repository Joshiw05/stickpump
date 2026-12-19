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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
                Button(onClick = { viewModel.start { onOpenWorkout() } }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.training_start))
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
                }
            }
        }
    }
}
