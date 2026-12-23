package de.gymtracker.ui.body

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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/** Körperdaten: Gewichts- und Körperfettverlauf, Messungen, manuelle Eingabe. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyDataScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAnalysis: () -> Unit = {},
    viewModel: BodyDataViewModel = appViewModel(),
) {
    val health = LocalAppGraph.current.platform.healthService
    val state by viewModel.state.collectAsState()
    val unit = LocalWeightUnit.current
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<BodyMetricEntity?>(null) }
    val colors = MaterialTheme.appColors

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Körperdaten") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, "Gewicht eintragen") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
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
                        Text("Noch keine Körperdaten", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Trag dein Gewicht selbst ein oder verbinde $health, dann erscheinen hier Verlauf und Messungen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showAdd = true }) { Text("Gewicht eintragen") }
                            OutlinedButton(onClick = onOpenSettings) { Text(health) }
                        }
                    }
                }
            }
            if (state.entries.isNotEmpty()) {
                item {
                    AppCard(Modifier.fillMaxWidth(), onClick = onOpenAnalysis) {
                        Text("Körperanalyse", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Phasen erkennen und vergleichen: Körperfett und Kraft bei gleichem Gewicht.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    TrendCard(
                        title = "Gewicht",
                        current = state.latestWeight?.weightKg?.let { unit.display(it) + " " + unit.symbol },
                        change = state.weightChange?.let { changeText(it) { d -> unit.display(kotlin.math.abs(d)) + " " + unit.symbol } },
                        points = state.weights.map { TrendPoint(it.timeMs, unit.fromKg(it.value)) },
                        average = state.weightAverage.map { TrendPoint(it.timeMs, unit.fromKg(it.value)) },
                        lineColor = colors.violet,
                        avgColor = colors.coral,
                        valueText = { v -> NumberInput.formatDecimals(v, 1) },
                        legend = "Messungen · 7-Tage-Schnitt",
                        unitSuffix = " " + unit.symbol,
                    )
                }
                if (state.bodyFat.isNotEmpty() || state.latestBodyFat != null) {
                    item {
                        TrendCard(
                            title = "Körperfett",
                            current = state.latestBodyFat?.bodyFatPercent?.let { fmtPercent(it) + " %" },
                            change = state.bodyFatChange?.let { changeText(it) { d -> fmtPercent(kotlin.math.abs(d)) + " %-Pkt." } },
                            points = state.bodyFat,
                            average = emptyList(),
                            lineColor = colors.green,
                            avgColor = colors.green,
                            valueText = { v -> fmtPercent(v) },
                            legend = null,
                            unitSuffix = " %",
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Messungen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                        TextButton(onClick = { showAdd = true }) { Text("Gewicht eintragen") }
                    }
                }
                items(state.entries, key = { it.id }) { e ->
Box(Modifier.animateItem()) {
                    EntryRow(e, unit, onDelete = { toDelete = e })
                }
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
            title = { Text("Messung löschen?") },
            text = { Text("Manuelle Messung vom ${fmtDate(e.timestampMs)} wird gelöscht.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteManual(e.id); toDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

private fun changeText(c: TrendChange, fmt: (Double) -> String): String {
    val sign = when {
        c.delta > 0.0001 -> "+"
        c.delta < -0.0001 -> "−"
        else -> "±"
    }
    return "$sign${fmt(c.delta)} im Zeitraum"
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
) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(current ?: "–", style = MaterialTheme.typography.headlineMedium)
            change?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (points.isEmpty()) {
            Text("Keine Werte im gewählten Zeitraum.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            if (sel != null) fmtDate(sel.timeMs) + " · " + valueText(sel.value) + unitSuffix + (selAvg?.let { " · Schnitt " + valueText(it.value) + unitSuffix } ?: "")
            else "Tippe oder wische über das Diagramm, um einzelne Messpunkte zu sehen.",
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
                    contentDescription = "$title-Verlauf: ${points.size} Messungen, von ${valueText(points.first().value)} bis ${valueText(points.last().value)}"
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
                Text("Messung", style = MaterialTheme.typography.labelSmall)
                Box(Modifier.size(width = 16.dp, height = 10.dp)) {
                    Canvas(Modifier.fillMaxSize()) { drawLine(avgColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx()) }
                }
                Text("7-Tage-Schnitt", style = MaterialTheme.typography.labelSmall)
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
                    e.bodyFatPercent?.let { fmtPercent(it) + " % Körperfett" },
                    // Waagen wie Health Connect liefern auch Messungen ohne Gewicht oder Körperfett.
                    e.leanMassKg?.let { unit.display(it) + " " + unit.symbol + " Magermasse" },
                    e.bodyWaterKg?.let { unit.display(it) + " " + unit.symbol + " Körperwasser" },
                    e.boneMassKg?.let { unit.display(it) + " " + unit.symbol + " Knochenmasse" },
                    e.bmrKcal?.let { NumberInput.formatGrouped(it.roundToInt()) + " kcal Grundumsatz" },
                )
                Text(parts.joinToString(" · ").ifEmpty { "Ohne Werte" }, style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (e.source == MetricSource.HEALTH_CONNECT) LocalAppGraph.current.platform.healthService else "Manuell",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (e.source == MetricSource.MANUAL) {
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Messung vom ${fmtDate(e.timestampMs)} löschen") }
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
        title = { Text("Gewicht eintragen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    label = { Text("Gewicht (${unit.symbol})") },
                    singleLine = true,
                    isError = weight.isNotBlank() && !weightOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = fat,
                    onValueChange = { fat = it },
                    label = { Text("Körperfett in % (optional)") },
                    singleLine = true,
                    isError = !fatOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(
                    "Wird mit heutigem Datum gespeichert und als Körpergewicht für die Levels übernommen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = weightOk && fatOk, onClick = { onSave(kg!!, fatValue) }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
