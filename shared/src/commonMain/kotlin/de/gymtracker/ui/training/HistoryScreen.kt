package de.gymtracker.ui.training

import de.gymtracker.ui.common.zoomContainer
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.stats.DashboardStats
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.training.formatDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Kompakte Verlaufs-Kachel fürs Dashboard: Anzahl und letztes Training, Tippen öffnet die Verlaufsseite. */
@Composable
fun HistoryTile(history: List<HistoryItem>, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().zoomContainer(ZOOM_HISTORY).clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val last = history.firstOrNull()
                if (last == null) {
                    Text(stringResource(Res.string.training_history_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(
                        if (history.size >= 100) tr("100+ Trainings", "100+ workouts") else if (history.size == 1) tr("1 Training", "1 workout") else tr("${history.size} Trainings", "${history.size} workouts"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        tr("Zuletzt: ${last.session.name.ifBlank { tr("Training", "Workout") }} · ${last.session.startedAt.formatDate()}", "Last: ${last.session.name.ifBlank { "Workout" }} · ${last.session.startedAt.formatDate()}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Verlauf öffnen", "Open history"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Alle Trainings, gegliedert nach Kalenderwoche und Jahr (neueste zuerst). */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, onOpenSession: (Long) -> Unit, viewModel: TrainingViewModel = appViewModel()) {
    val all by viewModel.allHistory.collectAsState()
    val unit = LocalWeightUnit.current
    val zone = remember { TimeZone.currentSystemDefault() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.training_history)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        val list = all
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> Text(
                stringResource(Res.string.training_history_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            else -> {
                val weeks = remember(list) { DashboardStats.byCalendarWeek(list) { it.session.startedAt.toLocalDateTime(zone).date } }
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding),
                    contentPadding = dockPadding(top = 0.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    weeks.forEach { (week, items) ->
                        stickyHeader(key = "kw-${week.year}-${week.week}") {
                            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                                    Text(week.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Text(
                                        tr("${items.size} ${if (items.size == 1) tr("Training", "Workout") else "Trainings"} · ${items.sumOf { it.workingSets }} Sätze", "${items.size} ${if (items.size == 1) "workout" else "workouts"} · ${items.sumOf { it.workingSets }} sets"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        items(items, key = { it.session.id }) { h -> HistoryCard(h, unit, onClick = { onOpenSession(h.session.id) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(h: HistoryItem, unit: de.gymtracker.core.model.WeightUnit, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(h.session.name.ifBlank { h.session.startedAt.formatDate() }, style = MaterialTheme.typography.titleMedium)
            val minutes = h.session.duration()?.inWholeMinutes ?: 0
            Text(
                stringResource(
                    Res.string.training_history_line,
                    h.session.startedAt.formatDate(),
                    minutes,
                    h.exerciseCount,
                    h.workingSets,
                    unit.formatTonnage(h.tonnageKg),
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
