package de.gymtracker.ui.training

import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.BodyMap
import de.gymtracker.data.stats.BodyMapData
import de.gymtracker.core.stats.BodySide
import de.gymtracker.ui.common.LocalAppSettings
import de.gymtracker.ui.progress.BodyMapView
import de.gymtracker.ui.progress.zoneColor
import kotlin.math.roundToInt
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
import androidx.compose.ui.text.style.TextOverflow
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
    ) {
        // Alle Texte einzeilig: So bleiben zwei Kacheln nebeneinander auch bei großer Schrift gleich hoch.
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Höhe passt für das Wochenraster (Kopfzeile + 5 Wochen); beide Karten nebeneinander bleiben gleich hoch.
        Box(Modifier.fillMaxWidth().height(CHART_HEIGHT).padding(vertical = 8.dp), contentAlignment = Alignment.BottomCenter) { chart() }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(value, "tile-$title", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(" $unit", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
const val ZOOM_STEPS = "zoom-steps"
const val ZOOM_HISTORY = "zoom-history"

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
                val col = i % 7
                val row = i / 7
                drawRoundRect(
                    // Kommende Tage (null) bleiben als leere Kachel stehen.
                    color = if (trained == true) on else off,
                    topLeft = Offset(col * slot + (slot - t) / 2f, row * (t + gap)),
                    size = Size(t, t),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
    }
}

private val WEEKDAYS: List<String> get() = kotlinx.datetime.DayOfWeek.entries.map { de.gymtracker.core.program.WeekdaySchedule.shortLabel(it).take(2) }

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 8.dp))
}

/** "Überblick": vier Kacheln, die je in die passende Seite führen. */
@Composable
fun OverviewTiles(
    habitDays: List<Boolean?>,
    daysThisWeek: Int,
    bodyWeightText: String,
    weightUnit: String,
    bodyFatPercent: Double?,
    weightTrend: List<Double>,
    bodyMap: BodyMapData,
    weekMuscles: Map<Muscle, Double>,
    weekSets: Int,
    weeklyTonnage: List<Double>,
    tonnageText: String,
    onOpenCalendar: () -> Unit,
    onOpenBody: () -> Unit,
    onOpenProgress: (de.gymtracker.ui.progress.ProgressTarget) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(tr("Überblick", "Overview"))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val trainings = tr("Trainings", "Workouts")
            val thisWeek = tr("diese Woche", "this week")
            InsightCard(
                title = trainings, subtitle = tr("5 Wochen", "5 weeks"), value = daysThisWeek.toString(), unit = thisWeek,
                description = "$trainings: $daysThisWeek $thisWeek",
                modifier = Modifier.weight(1f), onClick = onOpenCalendar, zoomKey = ZOOM_TRAININGS,
            ) { WeekTiles(habitDays, colors.coral, colors.tileOff, tile = 9.dp) }
            val body = tr("Körper", "Body")
            // Der Fettanteil steht oben: Neben einem Gewicht wie "82,22" passt er nicht in die Zeile.
            val fat = bodyFatPercent?.let { tr(" · ${it.roundToInt()} % Fett", " · ${it.roundToInt()}% fat") } ?: ""
            InsightCard(
                title = body, subtitle = tr("Trend", "Trend") + fat, value = bodyWeightText, unit = weightUnit,
                description = "$body: $bodyWeightText $weightUnit$fat",
                modifier = Modifier.weight(1f), onClick = onOpenBody, zoomKey = ZOOM_WEIGHT,
            ) { MiniLine(weightTrend, colors.violet) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val muscles = tr("Muskeln", "Muscles")
            val sets = tr("Sätze", "sets")
            val settings = LocalAppSettings.current
            val zones = weekMuscles.mapValues { (m, n) -> settings.landmarks(m).zone(n) }
            fun zoneColors(side: BodySide) = BodyMap.slugValues(side, weekMuscles).mapNotNull { (slug, _) ->
                val zone = BodyMap.slugs(side).getValue(slug).mapNotNull { zones[it] }.maxByOrNull { it.ordinal } ?: return@mapNotNull null
                zoneColor(zone).takeIf { it != Color.Unspecified }?.let { slug to it }
            }.toMap()
            InsightCard(
                title = muscles, subtitle = tr("Woche", "Week"), value = weekSets.toString(), unit = sets,
                description = "$muscles: $weekSets $sets",
                modifier = Modifier.weight(1f), onClick = { onOpenProgress(de.gymtracker.ui.progress.ProgressTarget.MUSCLES) },
            ) { BodyMapView(bodyMap, zoneColors(BodySide.FRONT), zoneColors(BodySide.BACK), muscles, Modifier.width(110.dp)) }
            val volume = tr("Volumen", "Volume")
            InsightCard(
                title = volume, subtitle = tr("8 Wochen", "8 weeks"), value = tonnageText.substringBeforeLast(' '), unit = tonnageText.substringAfterLast(' '),
                description = "$volume: $tonnageText",
                modifier = Modifier.weight(1f), onClick = { onOpenProgress(de.gymtracker.ui.progress.ProgressTarget.TONNAGE) },
            ) { MiniBars(weeklyTonnage, colors.coral) }
        }
    }
}

/** Ein Balken je Woche, die laufende Woche (rechts) kräftig. */
@Composable
fun MiniBars(values: List<Double>, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics { }) {
        val max = values.maxOrNull()?.takeIf { it > 0 } ?: return@Canvas
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val h = (v / max).toFloat() * size.height
            drawRoundRect(
                color = if (i == values.lastIndex) color else color.copy(alpha = 0.45f),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
}
