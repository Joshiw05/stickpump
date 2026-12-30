package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.TrashEntity
import de.gymtracker.data.db.entity.TrashKind
import de.gymtracker.data.repo.TRASH_KEEP
import de.gymtracker.data.repo.purgeTrash
import de.gymtracker.data.repo.restoreFromTrash
import de.gymtracker.ui.common.AppCard
import kotlin.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

class TrashViewModel(private val db: GymDatabase) : ViewModel() {
    val entries = db.trashDao().observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { db.purgeTrash() }
    }

    fun restore(id: Long) = viewModelScope.launch { db.restoreFromTrash(id) }
    fun delete(id: Long) = viewModelScope.launch { db.trashDao().delete(id) }
}

@Composable
fun TrashScreen(onBack: () -> Unit, viewModel: TrashViewModel = appViewModel()) {
    val entries by viewModel.entries.collectAsState()
    SettingsPage(tr("Papierkorb", "Trash"), onBack) {
        Text(
            tr("Gelöschte Pläne und Trainings bleiben ${TRASH_KEEP.inWholeDays} Tage hier.", "Deleted plans and workouts stay here for ${TRASH_KEEP.inWholeDays} days."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (entries.isEmpty()) Text(tr("Der Papierkorb ist leer.", "The trash is empty."))
        entries.forEach { e -> TrashRow(e, onRestore = { viewModel.restore(e.id) }, onDelete = { viewModel.delete(e.id) }) }
    }
}

@Composable
private fun TrashRow(e: TrashEntity, onRestore: () -> Unit, onDelete: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(e.title.ifBlank { tr("Training", "Workout") }, style = MaterialTheme.typography.titleMedium)
        val day = Instant.fromEpochMilliseconds(e.deletedAtMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date.format(LocalizedDate.full)
        val kind = when (e.kind) {
            TrashKind.PROGRAM -> tr("Plan", "Plan")
            TrashKind.SESSION -> tr("Training", "Workout")
        }
        Text(tr("$kind · gelöscht am $day", "$kind · deleted on $day"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row {
            TextButton(onClick = onRestore) { Text(tr("Wiederherstellen", "Restore")) }
            TextButton(onClick = onDelete) { Text(tr("Endgültig löschen", "Delete permanently"), color = MaterialTheme.colorScheme.error) }
        }
    }
}
