package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Säulendiagramm einer Reihe. Eine Achse, Basislinie bei 0, die ausgewählte Säule (Standard: letzte)
 * ist voll gefärbt, die übrigen gedämpft. Antippen wählt eine Säule; ihr Wert steht in Textform darüber,
 * die Farbe allein trägt also keine Information.
 */
@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    valueText: (Int) -> String,
    modifier: Modifier = Modifier,
    description: String = "",
    color: Color = Color.Unspecified,
) {
    require(values.size == labels.size) { tr("values und labels müssen gleich lang sein", "values and labels must have the same length") }
    val bar = color.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary
    val muted = bar.copy(alpha = 0.35f)
    val axis = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Text(if (values.isEmpty()) "" else valueText(selected.coerceIn(values.indices)), style = MaterialTheme.typography.titleSmall)
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp)
                .semantics { contentDescription = description }
                .pointerInput(values.size) {
                    detectTapGestures { p -> if (values.isNotEmpty()) onSelect((p.x / (size.width / values.size)).toInt().coerceIn(values.indices)) }
                },
        ) {
            if (values.isEmpty()) return@Canvas
            val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1e-6f)
            val slot = size.width / values.size
            val barWidth = slot * 0.6f
            val corner = CornerRadius(4.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = if (v <= 0f) 0f else (v / max * (size.height - 2.dp.toPx())).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = if (i == selected) bar else muted,
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = corner,
                )
            }
            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        // Beschriftung nur an wenigen Säulen, damit nichts kollidiert
        Row(Modifier.fillMaxWidth()) {
            val step = if (labels.size > 8) 3 else 1
            labels.forEachIndexed { i, l ->
                Text(
                    if ((labels.lastIndex - i) % step == 0) l else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    // Sichtbar statt "KW4…": Nur jede dritte Säule hat ein Label, der Platz daneben ist frei.
                    overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Liniendiagramm einer Reihe (2 dp Linie, Marker 8 dp). Y-Achse beginnt nicht bei 0, damit Veränderungen sichtbar
 * bleiben; Minimum und Maximum stehen als Text daneben. Antippen wählt einen Punkt.
 */
@Composable
fun LineChart(
    values: List<Float>,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    valueText: (Int) -> String,
    modifier: Modifier = Modifier,
    description: String = "",
    color: Color = Color.Unspecified,
) {
    require(values.size == labels.size) { tr("values und labels müssen gleich lang sein", "values and labels must have the same length") }
    val line = color.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val grid = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Text(if (values.isEmpty()) "" else valueText(selected.coerceIn(values.indices)), style = MaterialTheme.typography.titleSmall)
        Row {
            Column(Modifier.padding(end = 6.dp).height(140.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                val min = values.minOrNull()
                val max = values.maxOrNull()
                Text(max?.let { fmt(it) } ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(min?.let { fmt(it) } ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(
                Modifier.weight(1f).height(140.dp)
                    .semantics { contentDescription = description }
                    .pointerInput(values.size) {
                        detectTapGestures { p ->
                            if (values.isNotEmpty()) {
                                val slot = size.width / values.size
                                onSelect((p.x / slot).toInt().coerceIn(values.indices))
                            }
                        }
                    },
            ) {
                if (values.isEmpty()) return@Canvas
                val min = values.min()
                val max = values.max()
                val span = (max - min).takeIf { it > 1e-6f } ?: 1f
                val pad = 8.dp.toPx()
                val slot = size.width / values.size
                fun x(i: Int) = slot * (i + 0.5f)
                fun y(v: Float) = if (max - min <= 1e-6f) size.height / 2 else pad + (1f - (v - min) / span) * (size.height - 2 * pad)
                drawLine(grid, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 1.dp.toPx())
                val path = Path()
                values.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
                drawPath(path, line, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                values.forEachIndexed { i, v ->
                    val r = if (i == selected) 5.dp.toPx() else 4.dp.toPx()
                    drawCircle(surface, r + 2.dp.toPx(), Offset(x(i), y(v))) // Ring in Flächenfarbe
                    drawCircle(line, r, Offset(x(i), y(v)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 36.dp)) {
            val step = if (labels.size > 6) (labels.size / 4).coerceAtLeast(1) else 1
            labels.forEachIndexed { i, l ->
                Text(
                    if ((labels.lastIndex - i) % step == 0) l else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    // Sichtbar statt "KW4…": Nur jede dritte Säule hat ein Label, der Platz daneben ist frei.
                    overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun fmt(v: Float): String = if (v >= 100 || v % 1f == 0f) v.roundToInt().toString() else ((v * 10).roundToInt() / 10f).toString().localDecimal()

/** Gleichmäßiger Verlauf zwischen zwei Farben, t in 0..1. */
fun lerpColor(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
