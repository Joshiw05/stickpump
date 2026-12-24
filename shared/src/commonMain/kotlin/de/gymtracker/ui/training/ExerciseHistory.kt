package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.repo.ExerciseDay
import de.gymtracker.ui.common.LocalWeightUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/** Verlauf der letzten Trainingstage einer Übung: Datum, alle Arbeitssätze, schwerster Satz. */
@Composable
fun ExerciseHistoryList(days: List<ExerciseDay>, modifier: Modifier = Modifier) {
    val unit = LocalWeightUnit.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (days.isEmpty()) {
            Text(
                tr("Noch kein abgeschlossenes Training mit dieser Übung.", "No completed workout with this exercise yet."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        days.forEachIndexed { i, d ->
            if (i > 0) HorizontalDivider()
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    Text(
                        d.startedAt.toLocalDateTime(TimeZone.currentSystemDefault()).date.format(LocalizedDate.weekdayShortYear),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    d.topSet?.let {
                        Text(
                            tr("Top: ${unit.display(it.weightKg)} ${unit.symbol} × ${it.reps}", "Top: ${unit.display(it.weightKg)} ${unit.symbol} × ${it.reps}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    d.sets.joinToString("  ·  ") { "${unit.display(it.weightKg)} × ${it.reps}" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
