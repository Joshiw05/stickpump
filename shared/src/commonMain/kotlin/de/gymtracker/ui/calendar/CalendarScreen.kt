package de.gymtracker.ui.calendar

import de.gymtracker.ui.common.moveItem
import de.gymtracker.core.i18n.workingSetsText
import de.gymtracker.core.i18n.workoutsText
import de.gymtracker.ui.common.nestedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.calendar.MonthGrid
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.today
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.training.HistoryItem
import de.gymtracker.ui.training.duration
import de.gymtracker.ui.training.formatTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.number


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    onBack: () -> Unit,
    onOpenSession: (Long) -> Unit,
    viewModel: CalendarViewModel = appViewModel(),
) {
    val month by viewModel.month.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val trained by viewModel.trainedDays.collectAsState()
    val count by viewModel.monthTrainingCount.collectAsState()
    val items by viewModel.selectedItems.collectAsState()
    val grid = MonthGrid.of(month)
    val today = today()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Trainingskalender", "Training calendar")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = dockPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AppCard { Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::previousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(Res.string.calendar_prev_month))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${LocalizedDate.monthName(month.month.number)} ${month.year}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        workoutsText(count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = viewModel::nextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(Res.string.calendar_next_month))
                }
            } }
        }
        item {
            AppCard {
                Row(Modifier.fillMaxWidth()) {
                    for (d in DayOfWeek.entries) {
                        Text(
                            WeekdaySchedule.shortLabel(d),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                for (week in grid.weeks) {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        for (cell in week) {
                            DayCell(
                                date = cell.date,
                                inMonth = cell.inMonth,
                                trained = cell.date in trained,
                                isToday = cell.date == today,
                                isSelected = cell.date == selected,
                                onClick = { viewModel.select(cell.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                TextButton(onClick = viewModel::today, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.calendar_today))
                }
            }
        }
        selected?.let { day ->
            item {
                if (items.isEmpty()) {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(day.format(LocalizedDate.weekdayLong), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(Res.string.calendar_no_training), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text(day.format(LocalizedDate.weekdayLong), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (items.isNotEmpty()) {
                items(items, key = { it.session.id }) { h ->
Box(moveItem()) { SessionCard(h, onClick = { onOpenSession(h.session.id) }) }
}
            }
        }
    }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    trained: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = nestedShape(12.dp)
    val coral = MaterialTheme.appColors.coral
    val description = date.format(LocalizedDate.dayMonthLong) +
        if (trained) tr(", Training", ", workout") else ""
    Box(modifier.padding(2.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    when {
                        trained && inMonth -> coral
                        isSelected -> scheme.surfaceContainerHighest
                        else -> androidx.compose.ui.graphics.Color.Transparent
                    },
                )
                .then(
                    if (isSelected || isToday) Modifier.border(2.dp, if (isSelected) scheme.onSurface else scheme.outline, shape)
                    else Modifier,
                )
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    trained && inMonth -> androidx.compose.ui.graphics.Color(0xFF1A1A1A)
                    inMonth -> scheme.onSurface
                    else -> scheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
            )
        }
    }
}

@Composable
private fun SessionCard(h: HistoryItem, onClick: () -> Unit) {
    val unit = LocalWeightUnit.current
    val minutes = h.session.duration()?.inWholeMinutes ?: 0
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Text(h.session.name.ifBlank { stringResource(Res.string.calendar_unnamed) }, style = MaterialTheme.typography.titleMedium)
        Text(
            listOf(
                h.session.startedAt.formatTime(),
                "$minutes min",
                workingSetsText(h.workingSets),
                unit.formatTonnage(h.tonnageKg),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        h.cardio.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
