package de.gymtracker.ui.exercises

import de.gymtracker.ui.common.aboveDock
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.rememberOpenLink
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
import de.gymtracker.ui.common.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import de.gymtracker.ui.common.SuggestionChip
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.Card
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gymtracker.shared.resources.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: ExerciseDetailViewModel = appViewModel(),
) {
    val data by viewModel.exercise.collectAsState()
    val gym by viewModel.gym.collectAsState()
    var stackDialog by remember { mutableStateOf<de.gymtracker.data.db.entity.MachineStackEntity?>(null) }
    val openLink = rememberOpenLink()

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
                title = {
                    // Zwei Zeilen für Namen wie "Brustpresse – Kabelzug · Einarmig"; die Zeilenhöhe passt in die Leiste.
                    Text(data?.exercise?.name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 24.sp)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) }
                },
                actions = {
                    data?.let { d ->
                        IconButton(onClick = { onEdit(d.exercise.id) }) {
                            Icon(Icons.Filled.Edit, stringResource(Res.string.exercise_edit))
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
            Modifier.padding(padding).verticalScroll(rememberScrollState()).aboveDock().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val motion = remember(ex, d.primary) { viewModel.catalog.motionFor(ex, d.primary) }
            run {
                de.gymtracker.ui.common.ExerciseDemo(
                    motion = motion,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)),
                    contentDescription = tr("Bewegungsablauf: ${ex.name}", "Movement: ${ex.name}"),
                )
                Text(
                    if (machine != null) {
                        tr("Eigene 2D-Animation des Bewegungsablaufs (vereinfachte Darstellung, nicht das Original-Gerät von ${machine.brand}). Orange: arbeitende Körperpartie.", "Own 2D animation of the movement (simplified, not the original ${machine.brand} machine). Orange: working body part.")
                    } else {
                        tr("Eigene 2D-Animation des Bewegungsablaufs (vereinfachte Darstellung). Orange: arbeitende Körperpartie.", "Own 2D animation of the movement (simplified). Orange: working body part.")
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
                    machine.model?.let { SuggestionChip(onClick = {}, label = { Text(tr("Modell $it", "Model $it")) }) }
                }
            }
            if (ex.nameEn.isNotBlank() && ex.nameEn != ex.name) {
                Text(tr("Englisch: ${ex.nameEn}", "English: ${ex.nameEn}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(onClick = {}, label = { Text(ex.equipment.label) })
                if (ex.isCustom) SuggestionChip(onClick = {}, label = { Text(stringResource(Res.string.exercise_custom_badge)) })
            }
            val history by viewModel.history.collectAsState()
            Card(Modifier.fillMaxWidth()) {
                de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("Verlauf · letzte Trainingstage", "History · latest training days"), style = MaterialTheme.typography.titleSmall)
                        de.gymtracker.ui.training.ExerciseHistoryList(history)
                    }
                }
            }
            val g = gym
            if (g != null && ex.equipment in stackEquipment) {
                val stack = g.stacks.firstOrNull { it.exerciseId == ex.id }
                Card(Modifier.fillMaxWidth()) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("Gewichtsstapel · ${g.profile.name}", "Weight stack · ${g.profile.name}"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stack?.let { de.gymtracker.ui.settings.stackSummary(it, de.gymtracker.ui.common.LocalWeightUnit.current) } ?: tr("Noch nicht festgelegt", "Not set yet"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = {
                                stackDialog = stack ?: de.gymtracker.data.db.entity.MachineStackEntity(
                                    gymProfileId = g.profile.id, exerciseId = ex.id, name = ex.name, minKg = 0.0, maxKg = 0.0, stepKg = 0.0,
                                )
                            }) { Text(if (stack == null) tr("Stapel festlegen", "Set stack") else tr("Stapel bearbeiten", "Edit stack")) }
                        }
                    }
                }
            }
            if (d.primary.isNotEmpty()) {
                Text(stringResource(Res.string.exercise_primary), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.primary.forEach { AssistChip(onClick = {}, label = { Text(it.label) }) }
                }
            }
            if (d.secondary.isNotEmpty()) {
                Text(stringResource(Res.string.exercise_secondary), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.secondary.forEach { SuggestionChip(onClick = {}, label = { Text(it.label) }) }
                }
            }
            ex.videoUri?.let { uri ->
                OutlinedButton(
                    onClick = { openLink(uri) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.exercise_video_open)) }
            }
            if (ex.instructions.isNotBlank()) {
                Text(stringResource(Res.string.exercise_instructions), style = MaterialTheme.typography.titleSmall)
                Text(ex.instructions, style = MaterialTheme.typography.bodyMedium)
            }
            if (ex.notes.isNotBlank()) {
                Text(stringResource(Res.string.exercise_notes), style = MaterialTheme.typography.titleSmall)
                Text(ex.notes, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { viewModel.setArchived(!ex.isArchived) }) {
                Text(stringResource(if (ex.isArchived) Res.string.exercise_unarchive else Res.string.exercise_archive))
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
