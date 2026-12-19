package de.gymtracker.ui.exercises

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.Card
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gymtracker.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: ExerciseDetailViewModel = hiltViewModel(),
) {
    val data by viewModel.exercise.collectAsState()
    val gym by viewModel.gym.collectAsState()
    var stackDialog by remember { mutableStateOf<de.gymtracker.data.db.entity.MachineStackEntity?>(null) }
    val context = LocalContext.current

    // Nach dem Bearbeiten neu laden.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.reload() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(data?.exercise?.name.orEmpty(), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    data?.let { d ->
                        IconButton(onClick = { onEdit(d.exercise.id) }) {
                            Icon(Icons.Filled.Edit, stringResource(R.string.exercise_edit))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val d = data ?: return@Scaffold
        val ex = d.exercise
        val machine = viewModel.catalog.index.forExternalId(ex.externalId)
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val motion = remember(ex, d.primary) { viewModel.catalog.motionFor(ex, d.primary) }
            run {
                de.gymtracker.ui.common.ExerciseDemo(
                    motion = motion,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)),
                    contentDescription = "Bewegungsablauf: ${ex.name}",
                )
                Text(
                    if (machine != null) {
                        "Eigene 2D-Animation des Bewegungsablaufs (vereinfachte Darstellung, nicht das Original-Gerät von ${machine.brand}). Orange: arbeitende Körperpartie."
                    } else {
                        "Eigene 2D-Animation des Bewegungsablaufs (vereinfachte Darstellung). Orange: arbeitende Körperpartie."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (machine != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SuggestionChip(onClick = {}, label = { Text(machine.brand) })
                    SuggestionChip(onClick = {}, label = { Text(machine.line) })
                    SuggestionChip(onClick = {}, label = { Text(machine.type.label) })
                    machine.model?.let { SuggestionChip(onClick = {}, label = { Text("Modell $it") }) }
                }
            }
            if (ex.nameEn.isNotBlank() && ex.nameEn != ex.name) {
                Text("Englisch: ${ex.nameEn}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(onClick = {}, label = { Text(ex.equipment.label) })
                if (ex.isCustom) SuggestionChip(onClick = {}, label = { Text(stringResource(R.string.exercise_custom_badge)) })
            }
            val history by viewModel.history.collectAsState()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verlauf · letzte Trainingstage", style = MaterialTheme.typography.titleSmall)
                    de.gymtracker.ui.training.ExerciseHistoryList(history)
                }
            }
            val g = gym
            if (g != null && ex.equipment in stackEquipment) {
                val stack = g.stacks.firstOrNull { it.exerciseId == ex.id }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Gewichtsstapel · ${g.profile.name}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            stack?.let { de.gymtracker.ui.settings.stackSummary(it, de.gymtracker.ui.common.LocalWeightUnit.current) } ?: "Noch nicht festgelegt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = {
                            stackDialog = stack ?: de.gymtracker.data.db.entity.MachineStackEntity(
                                gymProfileId = g.profile.id, exerciseId = ex.id, name = ex.name, minKg = 0.0, maxKg = 0.0, stepKg = 0.0,
                            )
                        }) { Text(if (stack == null) "Stapel festlegen" else "Stapel bearbeiten") }
                    }
                }
            }
            if (d.primary.isNotEmpty()) {
                Text(stringResource(R.string.exercise_primary), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.primary.forEach { AssistChip(onClick = {}, label = { Text(it.label) }) }
                }
            }
            if (d.secondary.isNotEmpty()) {
                Text(stringResource(R.string.exercise_secondary), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.secondary.forEach { SuggestionChip(onClick = {}, label = { Text(it.label) }) }
                }
            }
            ex.videoUri?.let { uri ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.exercise_video_open)) }
            }
            if (ex.instructions.isNotBlank()) {
                Text(stringResource(R.string.exercise_instructions), style = MaterialTheme.typography.titleSmall)
                Text(ex.instructions, style = MaterialTheme.typography.bodyMedium)
            }
            if (ex.notes.isNotBlank()) {
                Text(stringResource(R.string.exercise_notes), style = MaterialTheme.typography.titleSmall)
                Text(ex.notes, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { viewModel.setArchived(!ex.isArchived) }) {
                Text(stringResource(if (ex.isArchived) R.string.exercise_unarchive else R.string.exercise_archive))
            }
        }
    }
    stackDialog?.let { template ->
        de.gymtracker.ui.gym.StackDialog(
            template = template,
            onDismiss = { stackDialog = null },
            onSave = { viewModel.saveStack(it); stackDialog = null },
            onDelete = if (template.id != 0L) ({ viewModel.deleteStack(template); stackDialog = null }) else null,
        )
    }
}

private val stackEquipment = setOf(
    de.gymtracker.core.model.Equipment.MACHINE,
    de.gymtracker.core.model.Equipment.CABLE,
)
