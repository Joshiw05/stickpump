package de.gymtracker.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.PersonalRecord
import de.gymtracker.core.stats.RecordType
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.training.formatDate

/** Kurzer deutscher Name einer Rekordart (Liste, Pokal-Symbol im Training). */
fun recordLabel(type: RecordType): String = when (type) {
    RecordType.E1RM -> "Geschätztes 1RM"
    RecordType.WEIGHT -> "Schwerstes Gewicht"
    RecordType.REPS_AT_WEIGHT -> "Meiste Wdh. mit Gewicht"
    RecordType.SET_VOLUME -> "Satzvolumen"
}

/** Neuer Wert und Vorwert eines Rekords als Text, z. B. "102,5 kg (vorher 100 kg)". */
internal fun recordValueText(r: PersonalRecord, unit: WeightUnit): String {
    fun kg(v: Double) = unit.format(v) + " " + unit.symbol
    return when (r.type) {
        RecordType.E1RM, RecordType.WEIGHT, RecordType.SET_VOLUME -> "${kg(r.value)} (vorher ${kg(r.previous)})"
        RecordType.REPS_AT_WEIGHT -> {
            val w = if (r.weightKg > 0) kg(r.weightKg) else "Körpergewicht"
            "${r.value.toInt()} Wdh. mit $w (vorher ${r.previous.toInt()})"
        }
    }
}

/** Höchstens so viele Einträge, damit die Liste im Scroll-Container leicht bleibt. */
private const val MAX_ENTRIES = 150

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordsTab(vm: ProgressViewModel) {
    val unit = LocalWeightUnit.current
    val all by vm.records.collectAsState()
    var filter by remember { mutableStateOf<RecordType?>(null) }
    if (all.isEmpty()) {
        Text(
            "Noch keine Rekorde. Ein Rekord entsteht, sobald ein Arbeitssatz einen früheren Bestwert derselben Übung übertrifft " +
                "(Aufwärm- und Drop-Sätze zählen nicht).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Alle") })
        RecordType.entries.forEach { t ->
            FilterChip(selected = filter == t, onClick = { filter = t }, label = { Text(recordLabel(t)) })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Neueste zuerst", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.E1RM)
    }
    val shown = all.filter { filter == null || it.record.type == filter }.take(MAX_ENTRIES)
    if (shown.isEmpty()) {
        Text("Keine Rekorde dieser Art.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    shown.forEach { e ->
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.appColors.rirYellow, modifier = Modifier.size(32.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.EmojiEvents, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(e.exerciseName, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(
                        recordLabel(e.record.type) + ": " + recordValueText(e.record, unit),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        e.record.time.formatDate() + " · " + unit.format(e.record.weightKg) + " " + unit.symbol + " × " + e.record.reps,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
