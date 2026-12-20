package de.gymtracker.ui.training

import de.gymtracker.ui.common.zoomContainer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.theme.appColors

/** Karte mit Titel, Untertitel, kleinem Diagramm und Kennzahl unten, wie im Dashboard-Raster. */
@Composable
fun InsightCard(
    title: String,
    subtitle: String,
    value: String,
    unit: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    zoomKey: String? = null,
    chart: @Composable () -> Unit,
) {
    // Mit zoomKey wächst die Kachel beim Antippen als Container zum Ziel-Screen (siehe zoomContainer).
    val zoom = if (zoomKey != null) Modifier.zoomContainer(zoomKey) else Modifier
    AppCard(
        modifier = modifier.then(zoom).semantics(mergeDescendants = true) { contentDescription = description },
        onClick = onClick,
        animateSize = false,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Höhe passt für das Wochenraster (Kopfzeile + 5 Wochen); beide Karten nebeneinander bleiben gleich hoch.
        Box(Modifier.fillMaxWidth().height(CHART_HEIGHT).padding(vertical = 8.dp), contentAlignment = Alignment.BottomCenter) { chart() }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(" $unit", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val CHART_HEIGHT = 108.dp

/** Schlüssel für den Kachel-Zoom: gleicher Wert auf Kachel und Ziel-Screen (siehe AppNav). */
const val ZOOM_TRAININGS = "zoom-trainings"
const val ZOOM_WEIGHT = "zoom-weight"

/** Balken der Arbeitssätze pro Training (ältestes links). */
@Composable
fun MiniBars(values: List<Int>, color: Color, modifier: Modifier = Modifier) {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(48.dp).clearAndSetSemantics { }) {
        val n = 7
        val gap = 6.dp.toPx()
        val barW = (size.width - gap * (n - 1)) / n
        val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        for (i in 0 until n) {
            val slot = i - (n - values.size) // rechtsbündig: neueste Trainings rechts
            val x = i * (barW + gap)
            val v = values.getOrNull(slot)
            val h = if (v == null) 6.dp.toPx() else (size.height * (v.toFloat() / max)).coerceAtLeast(6.dp.toPx())
            drawRoundRect(
                color = if (v == null) empty else color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
}

/** Linie mit hohlen Punkten. Ohne Verlauf (weniger als 2 Werte) nur eine gestrichelte Grundlinie. */
@Composable
fun MiniLine(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.surface
    Canvas(modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics { }) {
        val r = 3.dp.toPx()
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        if (values.size < 2) {
            val y = size.height / 2
            val n = 7
            val step = (size.width - 2 * r) / (n - 1)
            drawLine(color.copy(alpha = 0.5f), Offset(r, y), Offset(size.width - r, y), strokeWidth = 2.dp.toPx())
            for (i in 0 until n) {
                val c = Offset(r + i * step, y)
                drawCircle(bg, r, c)
                drawCircle(color.copy(alpha = 0.5f), r, c, style = stroke)
            }
            return@Canvas
        }
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 1e-9 } ?: 1.0
        val step = (size.width - 2 * r) / (values.size - 1)
        val pts = values.mapIndexed { i, v ->
            Offset(r + i * step, (size.height - r - ((v - lo) / span).toFloat() * (size.height - 2 * r)))
        }
        for (i in 0 until pts.size - 1) drawLine(color, pts[i], pts[i + 1], strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        pts.forEach { drawCircle(bg, r, it); drawCircle(color, r, it, style = stroke) }
    }
}

/** Kachelraster der letzten Tage (ältester oben links), 10 Spalten wie in der Referenz. */
@Composable
fun HabitTiles(days: List<Boolean>, on: Color, off: Color, modifier: Modifier = Modifier, columns: Int = 10, tile: Dp = 14.dp) {
    HabitGrid(days, on, off, modifier, columns, tile)
}

/** Wochenraster: Spalten Montag bis Sonntag mit Kopfzeile, Zeilen = Wochen (aktuelle Woche unten). */
@Composable
fun WeekTiles(days: List<Boolean?>, on: Color, off: Color, modifier: Modifier = Modifier, tile: Dp = 10.dp) {
    Column(modifier.clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Gleiche Spaltenbreite wie das Raster darunter (Breite / 7), damit Kürzel und Kacheln übereinander stehen.
        Row(Modifier.fillMaxWidth()) {
            WEEKDAYS.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
        }
        val rows = (days.size + 6) / 7
        Canvas(Modifier.fillMaxWidth().height(tile * rows + 4.dp * (rows - 1))) {
            val t = tile.toPx()
            val gap = 4.dp.toPx()
            val slot = size.width / 7f
            days.forEachIndexed { i, trained ->
                if (trained == null) return@forEachIndexed
                val col = i % 7
                val row = i / 7
                drawRoundRect(
                    color = if (trained) on else off,
                    topLeft = Offset(col * slot + (slot - t) / 2f, row * (t + gap)),
                    size = Size(t, t),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
    }
}

private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

@Composable
private fun HabitGrid(days: List<Boolean>, on: Color, off: Color, modifier: Modifier, columns: Int, tile: Dp) {
    val rows = (days.size + columns - 1) / columns
    Canvas(modifier.fillMaxWidth().height(tile * rows + 4.dp * (rows - 1)).clearAndSetSemantics { }) {
        val t = tile.toPx()
        val gap = 4.dp.toPx()
        val total = columns * t + (columns - 1) * gap
        val left = ((size.width - total) / 2f).coerceAtLeast(0f)
        days.forEachIndexed { i, trained ->
            val col = i % columns
            val row = i / columns
            drawRoundRect(
                color = if (trained) on else off,
                topLeft = Offset(left + col * (t + gap), row * (t + gap)),
                size = Size(t, t),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 8.dp))
}

/** Die Dashboard-Abschnitte "Insights & Analytics" und "Gewohnheiten". */
@Composable
fun DashboardSections(
    lastSets: List<Int>,
    habitDays: List<Boolean?>,
    daysThisWeek: Int,
    bodyWeightText: String,
    weightUnit: String,
    insightsTitle: String,
    workoutsTitle: String,
    workoutsSubtitle: String,
    setsValue: String,
    setsUnit: String,
    weightTitle: String,
    weightSubtitle: String,
    habitsTitle: String,
    habitsSubtitle: String,
    thisWeekText: String,
    onOpenCalendar: () -> Unit,
    onOpenBody: () -> Unit,
    weightTrend: List<Double> = emptyList(),
) {
    val colors = MaterialTheme.appColors
    // Eine Übersicht statt zwei "Workouts"-Karten: Trainings (30 Tage, diese Woche) und Gewicht nebeneinander.
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(insightsTitle)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InsightCard(
                title = workoutsTitle, subtitle = habitsSubtitle, value = thisWeekText.substringBefore(' '),
                unit = thisWeekText.substringAfter(' ', ""),
                description = "$workoutsTitle, $habitsSubtitle: $thisWeekText",
                modifier = Modifier.weight(1f), onClick = onOpenCalendar, zoomKey = ZOOM_TRAININGS,
            ) { WeekTiles(habitDays, colors.coral, colors.tileOff, tile = 9.dp) }
            InsightCard(
                title = weightTitle, subtitle = weightSubtitle, value = bodyWeightText, unit = weightUnit,
                description = "$weightTitle: $bodyWeightText $weightUnit",
                modifier = Modifier.weight(1f), onClick = onOpenBody, zoomKey = ZOOM_WEIGHT,
            ) { MiniLine(weightTrend, colors.violet) }
        }
    }
}
