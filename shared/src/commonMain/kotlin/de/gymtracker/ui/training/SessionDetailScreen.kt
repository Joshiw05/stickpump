package de.gymtracker.ui.training

import de.gymtracker.ui.common.nestedShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.ui.common.AppCard
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import de.gymtracker.ui.common.dockPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.RepType
import de.gymtracker.core.model.Rir
import de.gymtracker.core.model.SetType
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.training.formatDate

/** Schreibgeschützte Ansicht einer abgeschlossenen Session. Bearbeiten folgt in Phase 9. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: SessionDetailViewModel = appViewModel(),
) {
    val full by viewModel.session.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val vitals by viewModel.vitals.collectAsState()
    val unit = LocalWeightUnit.current
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val s = full?.session
                    Text(s?.name?.ifBlank { null } ?: s?.startedAt?.formatDate().orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) }
                },
                actions = {
                    TextButton(onClick = { full?.session?.id?.let(onEdit) }) { Text(stringResource(Res.string.session_edit)) }
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(Res.string.session_delete)) }
                },
            )
        },
    ) { padding ->
        val f = full ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val minutes = f.session.duration()?.inWholeMinutes ?: 0
                val date = f.session.startedAt.toLocalDateTime(TimeZone.currentSystemDefault()).date
                de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(
                            "${WeekdaySchedule.shortLabel(date.dayOfWeek)}, ${f.session.startedAt.formatDate()} · " +
                                stringResource(Res.string.session_summary, minutes, unit.formatTonnage(f.tonnageKg())),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            vitals?.let { v -> item(key = "vitals") { VitalsCard(v) } }
            items(f.cardio.sortedBy { it.performedAt }, key = { "cardio-${it.id}" }) { log ->
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(log.label(), style = MaterialTheme.typography.titleMedium)
                            Text(log.summary())
                            if (log.notes.isNotBlank()) Text(log.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            items(f.exercises.sortedBy { it.sessionExercise.position }, key = { it.sessionExercise.id }) { ex ->
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                      androidx.compose.foundation.layout.Row(Modifier.padding(12.dp)) {
                        // Strichfigur der Übung (Startpose), wie in Plan und Übungsliste.
                        val motion = remember(ex.exercise, ex.primary) { viewModel.catalog.motionFor(ex.exercise, ex.primary) }
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .padding(end = 12.dp)
                                .size(64.dp)
                                .clip(nestedShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) { de.gymtracker.ui.common.ExerciseDemo(motion, Modifier.fillMaxSize(), animate = false) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                ex.exercise.name + (ex.sessionExercise.replacedExerciseId?.let { " ⇄" } ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            var n = 0
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ex.sets.sortedBy { it.position }.forEach { s ->
                                    val label = when (s.setType) {
                                        SetType.WARMUP -> "W"
                                        SetType.DROP -> "D"
                                        SetType.WORKING -> (++n).toString()
                                    }
                                    val partial = if (s.repType == RepType.PARTIAL && s.partialReps > 0) " +${s.partialReps}T" else ""
                                    val rir = s.rir?.takeIf { appSettings.showRir }?.let { " · RIR ${Rir.of(it).label}" }.orEmpty()
                                    Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant, nestedShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                        Text("$label ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
                                        Text("${unit.display(s.weightKg)} ${unit.symbol} × ${s.reps}$partial$rir", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alignByBaseline())
                                    }
                                }
                            }
                            if (ex.sessionExercise.notes.isNotBlank()) {
                                Text(ex.sessionExercise.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                      }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.session_delete_title)) },
            text = { Text(stringResource(Res.string.session_delete_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete(onBack) }) { Text(stringResource(Res.string.session_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}
