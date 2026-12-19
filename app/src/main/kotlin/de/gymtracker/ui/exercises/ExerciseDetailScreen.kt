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
import de.gymtracker.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: ExerciseDetailViewModel = hiltViewModel(),
) {
    val data by viewModel.exercise.collectAsState()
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
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ex.imagePaths.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ex.imagePaths) { path ->
                        de.gymtracker.ui.common.ExerciseImage(
                            path,
                            Modifier.width(280.dp).aspectRatio(850f / 567f).clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(onClick = {}, label = { Text(ex.equipment.label) })
                if (ex.isCustom) SuggestionChip(onClick = {}, label = { Text(stringResource(R.string.exercise_custom_badge)) })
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
}
