package de.gymtracker.ui.calendar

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.R
import de.gymtracker.core.calendar.MonthGrid
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.time.GermanDate
import de.gymtracker.core.time.today
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.training.HistoryItem
import de.gymtracker.ui.training.duration
import de.gymtracker.ui.training.formatTime
import java.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.number

private val GERMAN = Locale.GERMAN

@Composable
fun CalendarScreen(
    onOpenSession: (Long) -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val month by viewModel.month.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val trained by viewModel.trainedDays.collectAsState()
    val count by viewModel.monthTrainingCount.collectAsState()
    val items by viewModel.selectedItems.collectAsState()
    val grid = MonthGrid.of(month)
    val today = today()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::previousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_prev_month))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${GermanDate.monthName(month.month.number)} ${month.year}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        stringResource(R.string.calendar_month_count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = viewModel::nextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next_month))
                }
            }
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
                    Text(stringResource(R.string.calendar_today))
                }
            }
        }
        selected?.let { day ->
            item {
                Text(day.format(GermanDate.weekdayLong), style = MaterialTheme.typography.titleMedium)
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.calendar_no_training),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(items, key = { it.session.id }) { h ->
Box(Modifier.animateItem()) { SessionCard(h, onClick = { onOpenSession(h.session.id) }) }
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
    val description = date.format(GermanDate.dayMonthLong) +
        if (trained) ", Training" else ""
    Box(modifier.padding(2.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    when {
                        trained && inMonth -> scheme.primary
                        isSelected -> scheme.surfaceContainerHighest
                        else -> androidx.compose.ui.graphics.Color.Transparent
                    },
                )
                .then(
                    if (isSelected || isToday) Modifier.border(2.dp, if (isSelected) scheme.secondary else scheme.outline, CircleShape)
                    else Modifier,
                )
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    trained && inMonth -> scheme.onPrimary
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
        Text(h.session.name.ifBlank { stringResource(R.string.calendar_unnamed) }, style = MaterialTheme.typography.titleMedium)
        Text(
            listOf(
                h.session.startedAt.formatTime(),
                "$minutes min",
                stringResource(R.string.calendar_sets, h.workingSets),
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
