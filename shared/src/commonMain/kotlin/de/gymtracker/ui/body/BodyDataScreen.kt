package de.gymtracker.ui.body

import de.gymtracker.ui.common.moveItem
import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.workout.NumberInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.health.BodyRange
import de.gymtracker.core.health.ChartAxis
import de.gymtracker.core.health.TrendChange
import de.gymtracker.core.health.TrendPoint
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.appColors
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.toLocalDateTime

private fun fmtDate(ms: Long, f: DateTimeFormat<LocalDate> = LocalizedDate.full) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).date.format(f)
private fun fmtPercent(v: Double) = NumberInput.formatDecimals(v, 1)

/** Körper: Verlauf, Zusammensetzung und Analyse auf einer Seite; "+" trägt das Gewicht ein. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyDataScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: BodyDataViewModel = appViewModel(),
) {
    val health = LocalAppGraph.current.platform.healthService
    val state by viewModel.state.collectAsState()
    val unit = LocalWeightUnit.current
    var tab by rememberSaveable { mutableStateOf(0) }
    var metric by rememberSaveable { mutableStateOf(BodyTrend.WEIGHT) }
    var allEntries by rememberSaveable { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<BodyMetricEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Körper", "Body")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, tr("Gewicht eintragen", "Log weight")) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        de.gymtracker.ui.common.SegmentedRow(
            listOf(tr("Verlauf", "History"), tr("Zusammensetzung", "Composition"), tr("Analyse", "Analysis")),
            tab, { tab = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (tab == 1) BodyCompositionTab() else if (tab == 2) BodyAnalysisTab() else LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BodyRange.entries.toList()) { r ->
                        de.gymtracker.ui.common.StickFilterChip(selected = state.range == r, onClick = { viewModel.selectRange(r) }, label = { Text(r.label) })
                    }
                }
            }
            if (state.loaded && state.entries.isEmpty()) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(tr("Noch keine Körperdaten", "No body data yet"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("Trag dein Gewicht selbst ein oder verbinde $health, dann erscheinen hier Verlauf und Messungen.", "Enter your weight yourself or connect $health, then progress and measurements appear here."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showAdd = true }) { Text(tr("Gewicht eintragen", "Log weight")) }
                            OutlinedButton(onClick = onOpenSettings) { Text(health) }
                        }
                    }
                }
            }
            if (state.entries.isNotEmpty()) {
                val shown = metric.takeIf { it in state.trends } ?: BodyTrend.WEIGHT
                if (state.trends.size > 1) item { TrendSelector(state, unit, shown) { metric = it } }
                bodyTrendItems(state, unit, shown)
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Messungen", "Measurements"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                        if (state.entries.size > SHOWN_ENTRIES) TextButton(onClick = { allEntries = !allEntries }) {
                            Text(if (allEntries) tr("Weniger", "Less") else tr("Alle ${state.entries.size}", "All ${state.entries.size}"))
                        }
                    }
                }
                items(if (allEntries) state.entries else state.entries.take(SHOWN_ENTRIES), key = { it.id }) { e ->
Box(moveItem()) {
                    EntryRow(e, unit, onDelete = { toDelete = e })
                }
}
                item { Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Gewicht eintragen", "Log weight")) } }
            }
        }
        }
    }

    if (showAdd) {
        AddWeightDialog(
            unit = unit,
            onDismiss = { showAdd = false },
            onSave = { kg, fat ->
                viewModel.addManual(kg, fat)
                showAdd = false
            },
        )
    }
    toDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(tr("Messung löschen?", "Delete measurement?")) },
            text = { Text(tr("Manuelle Messung vom ${fmtDate(e.timestampMs)} wird gelöscht.", "The manual measurement from ${fmtDate(e.timestampMs)} will be deleted.")) },
            confirmButton = { TextButton(onClick = { viewModel.deleteManual(e.id); toDelete = null }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

private const val SHOWN_ENTRIES = 4

enum class BodyTrend { WEIGHT, FAT, MUSCLE }

private val BodyDataState.trends: List<BodyTrend>
    get() = listOfNotNull(BodyTrend.WEIGHT, BodyTrend.FAT.takeIf { bodyFat.isNotEmpty() || latestBodyFat != null }, BodyTrend.MUSCLE.takeIf { muscleKg.isNotEmpty() })

/** Eine Kachel je Größe mit dem letzten Wert; die gewählte bestimmt das Diagramm darunter. */
@Composable
private fun TrendSelector(state: BodyDataState, unit: WeightUnit, selected: BodyTrend, onSelect: (BodyTrend) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.trends.forEach { t ->
            val (label, value, color) = when (t) {
                BodyTrend.WEIGHT -> Triple(tr("Gewicht", "Weight"), state.latestWeight?.weightKg?.let { unit.display(it) + " " + unit.symbol }, MaterialTheme.appColors.violet)
                BodyTrend.FAT -> Triple(tr("Körperfett", "Body fat"), state.latestBodyFat?.bodyFatPercent?.let { fmtPercent(it) + " %" }, MaterialTheme.appColors.green)
                BodyTrend.MUSCLE -> Triple(tr("Muskeln*", "Muscle*"), state.muscleKg.lastOrNull()?.let { unit.display(it.value) + " " + unit.symbol }, MaterialTheme.appColors.rirBlue)
            }
            Surface(
                selected = t == selected, onClick = { onSelect(t) }, modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (t == selected) BorderStroke(2.dp, color) else null,
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(value ?: "–", style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1)
                }
            }
        }
    }
}

/** Die Verlaufskarten von „Körper“: Gewicht, Körperfett und geschätzte Muskelmasse (kg oder %). */
fun androidx.compose.foundation.lazy.LazyListScope.bodyTrendItems(state: BodyDataState, unit: WeightUnit, only: BodyTrend? = null) {
        if (only == null || only == BodyTrend.WEIGHT) item {
            TrendCard(
                title = tr("Gewicht", "Weight"),
                current = state.latestWeight?.weightKg?.let { unit.display(it) + " " + unit.symbol },
                change = state.weightChange?.let { changeText(it) { d -> unit.display(kotlin.math.abs(d)) + " " + unit.symbol } },
                points = state.weights.map { TrendPoint(it.timeMs, unit.fromKg(it.value)) },
                average = state.weightAverage.map { TrendPoint(it.timeMs, unit.fromKg(it.value)) },
                lineColor = MaterialTheme.appColors.violet,
                avgColor = MaterialTheme.appColors.coral,
                valueText = { v -> NumberInput.formatDecimals(v, 1) },
                legend = tr("Messungen · 7-Tage-Schnitt", "Measurements · 7-day average"),
                unitSuffix = " " + unit.symbol,
            )
        }
        if ((only == null || only == BodyTrend.FAT) && (state.bodyFat.isNotEmpty() || state.latestBodyFat != null)) {
            item {
                MassCard(
                    tr("Körperfett", "Body fat"), unit, MaterialTheme.appColors.green, percentFirst = true,
                    kg = state.bodyFatKg, kgChange = state.bodyFatKgChange, percent = state.bodyFat, percentChange = state.bodyFatChange,
                    latestPercent = state.latestBodyFat?.bodyFatPercent,
                )
            }
        }
        if ((only == null || only == BodyTrend.MUSCLE) && state.muscleKg.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MassCard(
                        tr("Muskelmasse*", "Muscle mass*"), unit, MaterialTheme.appColors.rirBlue, percentFirst = false,
                        kg = state.muscleKg, kgChange = state.muscleKgChange, percent = state.musclePercent, percentChange = state.musclePercentChange,
                    )
                    Text(
                        tr("* geschätzt: Magermasse minus Knochenmasse der Waage.", "* estimated: lean mass minus bone mass from your scale."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
}

/** Verlauf einer Masse, oben rechts umschaltbar zwischen Gewicht und Anteil am Körpergewicht. */
@Composable
private fun MassCard(
    title: String,
    unit: WeightUnit,
    color: Color,
    percentFirst: Boolean,
    kg: List<TrendPoint>,
    kgChange: TrendChange?,
    percent: List<TrendPoint>,
    percentChange: TrendChange?,
    latestPercent: Double? = percent.lastOrNull()?.value,
) {
    var chosen by rememberSaveable { mutableStateOf(percentFirst) }
    // Ohne Gewicht in der Messung gibt es nur den Anteil.
    val asPercent = chosen || kg.isEmpty()
    val points = remember(asPercent, kg, percent, unit) { if (asPercent) percent else kg.map { TrendPoint(it.timeMs, unit.fromKg(it.value)) } }
    TrendCard(
        title = title,
        current = if (asPercent) latestPercent?.let { fmtPercent(it) + " %" } else unit.display(kg.last().value) + " " + unit.symbol,
        change = if (asPercent) percentChange?.let { changeText(it) { d -> fmtPercent(kotlin.math.abs(d)) + tr(" %-Pkt.", " pp") } }
        else kgChange?.let { changeText(it) { d -> unit.display(kotlin.math.abs(d)) + " " + unit.symbol } },
        points = points,
        average = remember(points) { de.gymtracker.core.health.BodyTrend.movingAverage(points) },
        lineColor = color,
        avgColor = MaterialTheme.appColors.coral,
        valueText = ::fmtPercent,
        legend = tr("Messungen · 7-Tage-Schnitt", "Measurements · 7-day average"),
        unitSuffix = if (asPercent) " %" else " " + unit.symbol,
        action = if (kg.isEmpty()) null else ({
            de.gymtracker.ui.common.StickFilterChip(selected = !asPercent, onClick = { chosen = false }, label = { Text(unit.symbol) })
            de.gymtracker.ui.common.StickFilterChip(selected = asPercent, onClick = { chosen = true }, label = { Text("%") })
        }),
    )
}

private fun changeText(c: TrendChange, fmt: (Double) -> String): String {
    val sign = when {
        c.delta > 0.0001 -> "+"
        c.delta < -0.0001 -> "−"
        else -> "±"
    }
    return tr("$sign${fmt(c.delta)} im Zeitraum", "$sign${fmt(c.delta)} in the period")
}

@Composable
internal fun TrendCard(
    title: String,
    current: String?,
    change: String?,
    points: List<TrendPoint>,
    average: List<TrendPoint>,
    lineColor: Color,
    avgColor: Color,
    valueText: (Double) -> String,
    legend: String?,
    unitSuffix: String = "",
    action: (@Composable () -> Unit)? = null,
) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            action?.invoke()
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RollingNumber(current ?: "–", "trend-$title", style = MaterialTheme.typography.headlineMedium)
            change?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (points.isEmpty()) {
            Text(tr("Keine Werte im gewählten Zeitraum.", "No values in the chosen period."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@AppCard
        }
        val all = points.map { it.value } + average.map { it.value }
        val min = all.min()
        val max = all.max()
        // Ausgewählter Messpunkt (Antippen oder Wischen über das Diagramm).
        var selected by remember(points) { mutableStateOf<Int?>(null) }
        val sel = selected?.let { points.getOrNull(it) }
        val selAvg = sel?.let { s -> ChartAxis.nearestIndex(average, s.timeMs)?.let { average[it] }?.takeIf { kotlin.math.abs(it.timeMs - s.timeMs) < 36L * 3600 * 1000 } }
        Text(
            if (sel != null) fmtDate(sel.timeMs) + " · " + valueText(sel.value) + unitSuffix + (selAvg?.let { tr(" · Schnitt ", " · average ") + valueText(it.value) + unitSuffix } ?: "")
            else tr("Tippe oder wische über das Diagramm, um einzelne Messpunkte zu sehen.", "Tap or swipe across the chart to see individual measurements."),
            style = MaterialTheme.typography.bodySmall,
            color = if (sel != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        val grid = MaterialTheme.colorScheme.outlineVariant
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val markColor = MaterialTheme.colorScheme.onSurface
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
        val t0 = points.first().timeMs
        val t1 = points.last().timeMs
        val yTicks = remember(min, max) { ChartAxis.niceTicks(min, max, 4) }
        val xTicks = remember(t0, t1) { ChartAxis.timeTicks(t0, t1, 4) }
        val xFmt = if (t1 - t0 > 300L * 24 * 3600 * 1000) LocalizedDate.monthYear else LocalizedDate.dayMonth
        Box(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics {
                    contentDescription = tr("$title-Verlauf: ${points.size} Messungen, von ${valueText(points.first().value)} bis ${valueText(points.last().value)}", "$title over time: ${points.size} measurements, from ${valueText(points.first().value)} to ${valueText(points.last().value)}")
                },
        ) {
            val left = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
            val bottom = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }
            val pad = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
            fun pick(x: Float, width: Float) {
                if (points.size == 1) { selected = 0; return }
                val frac = ((x - left - pad) / (width - left - 2 * pad)).coerceIn(0f, 1f)
                selected = ChartAxis.nearestIndex(points, t0 + ((t1 - t0) * frac).toLong())
            }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(points) { detectTapGestures { o -> pick(o.x, size.width.toFloat()) } }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> pick(o.x, size.width.toFloat()) },
                            onHorizontalDrag = { change, _ -> change.consume(); pick(change.position.x, size.width.toFloat()) },
                        )
                    },
            ) {
                val w = size.width - left
                val h = size.height - bottom
                val span = (t1 - t0).coerceAtLeast(1L).toFloat()
                val vSpan = (max - min).let { if (it < 1e-6) 1.0 else it }
                fun x(t: Long) = if (points.size == 1) left + w / 2 else left + pad + (t - t0) / span * (w - 2 * pad)
                fun y(v: Double) = if (max - min < 1e-6) h / 2 else (pad + (1 - (v - min) / vSpan) * (h - 2 * pad)).toFloat()
                // Y-Achse: Hilfslinien mit runden Zwischenwerten.
                for (v in yTicks) {
                    val yy = y(v)
                    drawLine(grid, Offset(left, yy), Offset(size.width, yy), 1f)
                    val layout = measurer.measure(valueText(v), labelStyle)
                    drawText(layout, topLeft = Offset(left - layout.size.width - 6f, yy - layout.size.height / 2f))
                }
                // X-Achse: Datum an mehreren Stellen.
                if (points.size > 1) {
                    xTicks.forEachIndexed { i, t ->
                        val layout = measurer.measure(fmtDate(t, xFmt), labelStyle)
                        val cx = x(t)
                        val lx = when (i) {
                            0 -> cx - pad
                            xTicks.lastIndex -> cx - layout.size.width + pad
                            else -> cx - layout.size.width / 2f
                        }.coerceIn(left, size.width - layout.size.width)
                        drawLine(grid, Offset(cx, h), Offset(cx, h + 4f), 1f)
                        drawText(layout, topLeft = Offset(lx, h + 6f))
                    }
                }
                fun line(ps: List<TrendPoint>, c: Color, sw: Float) {
                    if (ps.size < 2) return
                    val path = Path()
                    ps.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.timeMs), y(p.value)) else path.lineTo(x(p.timeMs), y(p.value)) }
                    drawPath(path, c, style = Stroke(width = sw, cap = StrokeCap.Round))
                }
                line(points, lineColor.copy(alpha = if (average.isEmpty()) 1f else 0.55f), 2.dp.toPx())
                val r = if (points.size > 150) 2.dp.toPx() else 3.dp.toPx()
                points.forEach { p -> drawCircle(lineColor, r, Offset(x(p.timeMs), y(p.value))) }
                line(average, avgColor, 3.dp.toPx())
                sel?.let { s ->
                    val sx = x(s.timeMs)
                    drawLine(markColor.copy(alpha = 0.6f), Offset(sx, 0f), Offset(sx, h), 1.5f)
                    drawCircle(markColor, 6.dp.toPx(), Offset(sx, y(s.value)))
                    drawCircle(lineColor, 4.dp.toPx(), Offset(sx, y(s.value)))
                }
            }
        }
        legend?.let {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp)) { Canvas(Modifier.fillMaxSize()) { drawCircle(lineColor) } }
                Text(tr("Messung", "Measurement"), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.size(width = 16.dp, height = 10.dp)) {
                    Canvas(Modifier.fillMaxSize()) { drawLine(avgColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx()) }
                }
                Text(tr("7-Tage-Schnitt", "7-day average"), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun EntryRow(e: BodyMetricEntity, unit: WeightUnit, onDelete: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fmtDate(e.timestampMs), style = MaterialTheme.typography.titleSmall)
                val parts = listOfNotNull(
                    e.weightKg?.let { unit.display(it) + " " + unit.symbol },
                    e.bodyFatPercent?.let { fmtPercent(it) + tr(" % Körperfett", " % body fat") },
                    // Waagen wie Health Connect liefern auch Messungen ohne Gewicht oder Körperfett.
                    e.leanMassKg?.let { unit.display(it) + " " + unit.symbol + tr(" Magermasse", " lean mass") },
                    e.bodyWaterKg?.let { unit.display(it) + " " + unit.symbol + tr(" Körperwasser", " body water") },
                    e.boneMassKg?.let { unit.display(it) + " " + unit.symbol + tr(" Knochenmasse", " bone mass") },
                    e.bmrKcal?.let { NumberInput.formatGrouped(it.roundToInt()) + tr(" kcal Grundumsatz", " kcal basal metabolic rate") },
                )
                Text(parts.joinToString(" · ").ifEmpty { tr("Ohne Werte", "Without values") }, style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (e.source == MetricSource.HEALTH_CONNECT) LocalAppGraph.current.platform.healthService else tr("Manuell", "Manual"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (e.source == MetricSource.MANUAL) {
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, tr("Messung vom ${fmtDate(e.timestampMs)} löschen", "Delete measurement from ${fmtDate(e.timestampMs)}")) }
            }
        }
    }
}

@Composable
internal fun AddWeightDialog(unit: WeightUnit, onDismiss: () -> Unit, onSave: (Double, Double?) -> Unit) {
    var weight by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    val kg = unit.parse(weight)
    val fatValue = fat.replace(',', '.').trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val weightOk = kg != null && kg in ProfileStore.MIN_WEIGHT..ProfileStore.MAX_WEIGHT
    val fatOk = fat.isBlank() || (fatValue != null && fatValue in 1.0..75.0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Gewicht eintragen", "Log weight")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    label = { Text(tr("Gewicht (${unit.symbol})", "Weight (${unit.symbol})")) },
                    singleLine = true,
                    isError = weight.isNotBlank() && !weightOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = fat,
                    onValueChange = { fat = it },
                    label = { Text(tr("Körperfett in % (optional)", "Body fat in % (optional)")) },
                    singleLine = true,
                    isError = !fatOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(
                    tr("Wird mit heutigem Datum gespeichert und als Körpergewicht für die Levels übernommen.", "Saved with today's date and used as body weight for the levels."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = weightOk && fatOk, onClick = { onSave(kg!!, fatValue) }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}
