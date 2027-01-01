package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.trCount
import de.gymtracker.core.i18n.tr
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
import androidx.compose.material3.HorizontalDivider
import de.gymtracker.ui.common.AppCard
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
    RecordType.E1RM -> tr("Geschätztes 1RM", "Estimated 1RM")
    RecordType.WEIGHT -> tr("Schwerstes Gewicht", "Heaviest weight")
    RecordType.REPS_AT_WEIGHT -> tr("Meiste Wdh. mit Gewicht", "Most reps with weight")
    RecordType.SET_VOLUME -> tr("Satzvolumen", "Set volume")
}

/** Höchstens so viele Einträge, damit die Liste im Scroll-Container leicht bleibt. */
private const val MAX_ENTRIES = 150

/** Zuwachs gegenüber dem Vorwert als kurzer Text, z. B. "+2,5 kg" oder "+1 Wdh.". */
internal fun recordGainText(r: PersonalRecord, unit: WeightUnit): String = when (r.type) {
    RecordType.REPS_AT_WEIGHT -> tr("+${(r.value - r.previous).toInt()} Wdh.", "+${(r.value - r.previous).toInt()} reps")
    else -> "+" + unit.display(r.value - r.previous) + " " + unit.symbol
}

/** Wert eines Rekords ohne Vorwert, z. B. "97,5 kg" oder "9 Wdh. mit 75 kg". */
internal fun recordShortValue(r: PersonalRecord, unit: WeightUnit): String {
    fun kg(v: Double) = unit.display(v) + " " + unit.symbol
    return when (r.type) {
        RecordType.REPS_AT_WEIGHT -> tr("${r.value.toInt()} Wdh. mit ", "${r.value.toInt()} reps with ") + if (r.weightKg > 0) kg(r.weightKg) else tr("Körpergewicht", "Body weight")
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
            tr("Noch keine Rekorde. Ein Rekord entsteht, sobald ein Arbeitssatz einen früheren Bestwert derselben Übung übertrifft ", "No records yet. A record is set as soon as a working set beats an earlier best of the same exercise ") +
                tr("(Aufwärm- und Drop-Sätze zählen nicht).", "(warm-up and drop sets do not count)."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            de.gymtracker.ui.exercises.CategoryChip(
                filter?.let { recordLabel(it) } ?: tr("Alle Rekorde", "All records"), active = filter != null, color = colors.rirYellow, onClick = { menu = true },
            )
            de.gymtracker.ui.common.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text(tr("Alle Rekorde", "All records")) }, onClick = { filter = null; menu = false })
                RecordType.entries.forEach { t ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(recordLabel(t)) }, onClick = { filter = t; menu = false })
                }
            }
        }
        Text(
            trCount(all.size, "Rekord", "Rekorde", "record", "records"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        de.gymtracker.ui.common.InfoButton(de.gymtracker.core.glossary.GlossaryTerm.E1RM)
    }
    val shown = all.filter { filter == null || it.record.type == filter }.take(MAX_ENTRIES)
    if (shown.isEmpty()) {
        Text(tr("Keine Rekorde dieser Art.", "No records of this kind."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // Neueste zuerst; je Tag eine Überschrift, je Übung an diesem Tag eine Karte.
    shown.groupBy { it.record.time.formatDate() }.forEach { (day, entries) ->
        Text(day, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                entries.groupBy { it.exerciseName }.entries.forEachIndexed { i, (name, recs) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    val best = recs.maxByOrNull { it.record.weightKg }!!.record
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = colors.rirYellow, modifier = Modifier.size(28.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.EmojiEvents, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            Text(
                                unit.display(best.weightKg) + " " + unit.symbol + " × " + best.reps,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    recs.sortedBy { it.record.type.ordinal }.forEach { e ->
                        val r = e.record
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(recordLabel(r.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            // Das Gewicht steht schon oben, außer der Wdh.-Rekord gehört zu einem anderen.
                            Text(
                                if (r.type == RecordType.REPS_AT_WEIGHT && r.weightKg == best.weightKg) tr("${r.value.toInt()} Wdh.", "${r.value.toInt()} reps") else recordShortValue(r, unit),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text("  " + recordGainText(r, unit), style = MaterialTheme.typography.labelSmall, color = colors.green)
                        }
                    }
                }
            }
        }
    }
}
