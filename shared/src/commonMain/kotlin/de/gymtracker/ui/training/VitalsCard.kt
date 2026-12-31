package de.gymtracker.ui.training

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlin.math.abs
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.ui.theme.appColors
import kotlin.math.roundToInt

/** Puls und Kalorien eines Trainings, aufgezeichnet von der Uhr. */
@Composable
fun VitalsCard(vitals: WorkoutVitals, modifier: Modifier = Modifier) {
    val average = vitals.averageBpm
    val max = vitals.maxBpm
    Card(modifier.fillMaxWidth()) {
        de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Puls und Kalorien", "Heart rate and calories"), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    average?.let { Value(it.toString(), tr("Ø Puls", "Avg heart rate")) }
                    max?.let { Value(it.toString(), tr("Höchster Puls", "Max heart rate")) }
                    vitals.kcal?.let { Value(it.roundToInt().toString(), tr("kcal mit Grundumsatz", "kcal incl. basal metabolism")) }
                }
                if (average != null && max != null) PulseLine(vitals, tr("Pulsverlauf, im Schnitt $average, höchstens $max Schläge pro Minute", "Heart rate over time, average $average, maximum $max beats per minute"))
            }
        }
    }
}

@Composable
private fun Value(value: String, label: String) = Column {
    Text(value, style = MaterialTheme.typography.titleLarge)
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Eigene Linie statt `LineChart`: Der zeichnet für jeden Wert einen Punkt, hier sind es Hunderte. Lücken bleiben Lücken. */
@Composable
private fun PulseLine(vitals: WorkoutVitals, description: String) {
    val color = MaterialTheme.appColors.coral
    val grid = MaterialTheme.colorScheme.outlineVariant
    val min = vitals.bpm.filter { it > 0 }.min()
    val max = vitals.bpm.max()
    val minutes = vitals.bpm.size * vitals.stepSeconds / 60
    val style = MaterialTheme.typography.labelSmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Antippen oder waagerecht ziehen wählt einen Messwert; senkrechtes Ziehen scrollt weiter die Seite.
    var picked by remember(vitals) { mutableStateOf<Int?>(null) }
    fun nearest(x: Float, width: Int): Int? {
        val at = (x / width.coerceAtLeast(1) * vitals.bpm.lastIndex).roundToInt()
        return vitals.bpm.indices.filter { vitals.bpm[it] > 0 }.minByOrNull { abs(it - at) }
    }
    picked?.let {
        val s = it * vitals.stepSeconds
        val time = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
        Text(tr("$time Min. · ${vitals.bpm[it]} Schläge/Min.", "$time min · ${vitals.bpm[it]} bpm"), style = MaterialTheme.typography.titleSmall)
    }
    Row {
        Column(Modifier.height(96.dp).padding(end = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(max.toString(), style = style, color = muted)
            Text(min.toString(), style = style, color = muted)
        }
        Canvas(
            Modifier.weight(1f).height(96.dp).semantics { contentDescription = description }
                .pointerInput(vitals) { detectTapGestures { picked = nearest(it.x, size.width) } }
                .pointerInput(vitals) { detectHorizontalDragGestures { change, _ -> picked = nearest(change.position.x, size.width) } },
        ) {
            val pad = 6.dp.toPx()
            val span = (max - min).coerceAtLeast(1)
            val last = vitals.bpm.lastIndex.coerceAtLeast(1)
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            val path = Path()
            var gap = true
            vitals.bpm.forEachIndexed { i, bpm ->
                if (bpm > 0) {
                    val x = size.width * i / last
                    val y = pad + (size.height - 2 * pad) * (max - bpm) / span
                    if (gap) path.moveTo(x, y) else path.lineTo(x, y)
                }
                gap = bpm <= 0
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            picked?.let { i ->
                val x = size.width * i / last
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawCircle(color, 5.dp.toPx(), Offset(x, pad + (size.height - 2 * pad) * (max - vitals.bpm[i]) / span))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Start", style = style, color = muted)
        Text(tr("$minutes Min.", "$minutes min"), style = style, color = muted)
    }
}
