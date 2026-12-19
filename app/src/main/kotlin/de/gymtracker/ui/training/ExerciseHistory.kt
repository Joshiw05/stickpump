package de.gymtracker.ui.training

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
import de.gymtracker.data.repo.ExerciseDay
import de.gymtracker.ui.common.LocalWeightUnit
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_FORMAT = DateTimeFormatter.ofPattern("EE, d. MMM yyyy", Locale.GERMAN)

/** Verlauf der letzten Trainingstage einer Übung: Datum, alle Arbeitssätze, schwerster Satz. */
@Composable
fun ExerciseHistoryList(days: List<ExerciseDay>, modifier: Modifier = Modifier) {
    val unit = LocalWeightUnit.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (days.isEmpty()) {
            Text(
                "Noch kein abgeschlossenes Training mit dieser Übung.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        days.forEachIndexed { i, d ->
            if (i > 0) HorizontalDivider()
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    Text(
                        d.startedAt.atZone(ZoneId.systemDefault()).format(DAY_FORMAT),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    d.topSet?.let {
                        Text(
                            "Top: ${unit.format(it.weightKg)} ${unit.symbol} × ${it.reps}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    d.sets.joinToString("  ·  ") { "${unit.format(it.weightKg)} × ${it.reps}" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
