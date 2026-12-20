package de.gymtracker.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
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

/** Zuwachs gegenüber dem Vorwert als kurzer Text, z. B. "+2,5 kg" oder "+1 Wdh.". */
internal fun recordGainText(r: PersonalRecord, unit: WeightUnit): String = when (r.type) {
    RecordType.REPS_AT_WEIGHT -> "+${(r.value - r.previous).toInt()} Wdh."
    else -> "+" + unit.format(r.value - r.previous) + " " + unit.symbol
}

/** Wert eines Rekords ohne Vorwert, z. B. "97,5 kg" oder "9 Wdh. mit 75 kg". */
internal fun recordShortValue(r: PersonalRecord, unit: WeightUnit): String {
    fun kg(v: Double) = unit.format(v) + " " + unit.symbol
    return when (r.type) {
        RecordType.REPS_AT_WEIGHT -> "${r.value.toInt()} Wdh. mit " + if (r.weightKg > 0) kg(r.weightKg) else "Körpergewicht"
        else -> kg(r.value)
    }
}

/**
 * Rekorde im Layout der übrigen Tabs: Filter als Auswahl-Chip mit Menü, nach Tag gegliedert,
 * je Übung und Tag eine Karte mit allen Rekordarten statt einer Karte pro Rekord.
 */
@Composable
internal fun RecordsTab(vm: ProgressViewModel) {
    val unit = LocalWeightUnit.current
    val colors = MaterialTheme.appColors
    val all by vm.records.collectAsState()
    var filter by remember { mutableStateOf<RecordType?>(null) }
    var menu by remember { mutableStateOf(false) }
    if (all.isEmpty()) {
        Text(
            "Noch keine Rekorde. Ein Rekord entsteht, sobald ein Arbeitssatz einen früheren Bestwert derselben Übung übertrifft " +
                "(Aufwärm- und Drop-Sätze zählen nicht).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            de.gymtracker.ui.exercises.CategoryChip(
                filter?.let { recordLabel(it) } ?: "Alle Rekorde", active = filter != null, color = colors.rirYellow, onClick = { menu = true },
            )
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Alle Rekorde") }, onClick = { filter = null; menu = false })
                RecordType.entries.forEach { t ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(recordLabel(t)) }, onClick = { filter = t; menu = false })
                }
            }
        }
        Text(
            "${all.size} Rekorde",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.E1RM)
    }
    val shown = all.filter { filter == null || it.record.type == filter }.take(MAX_ENTRIES)
    if (shown.isEmpty()) {
        Text("Keine Rekorde dieser Art.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // Neueste zuerst; je Tag eine Überschrift, je Übung an diesem Tag eine Karte.
    shown.groupBy { it.record.time.formatDate() }.forEach { (day, entries) ->
        Text(day, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.groupBy { it.exerciseName }.forEach { (name, recs) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = colors.rirYellow, modifier = Modifier.size(28.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.EmojiEvents, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            val best = recs.maxByOrNull { it.record.weightKg }!!.record
                            Text(
                                unit.format(best.weightKg) + " " + unit.symbol + " × " + best.reps,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    recs.sortedBy { it.record.type.ordinal }.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(start = 38.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(recordLabel(e.record.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(recordShortValue(e.record, unit), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "  " + recordGainText(e.record, unit),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.green,
                            )
                        }
                    }
                }
            }
        }
    }
}
