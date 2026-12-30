package de.gymtracker.ui.body

import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.health.PhaseLoad
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import de.gymtracker.core.i18n.tr
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.workout.NumberInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.gymtracker.core.health.BodyComparison
import de.gymtracker.core.health.BodyComparisons
import de.gymtracker.core.health.ChangeStatus
import de.gymtracker.core.health.ChartAxis
import de.gymtracker.core.health.MetricChange
import de.gymtracker.core.health.PhaseDetector
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.appColors
import kotlin.math.abs
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeFormat

private fun day(d: Long, f: DateTimeFormat<LocalDate> = LocalizedDate.compact) = LocalDate.fromEpochDays(d).format(f)
private fun num(v: Double, digits: Int = 1) = NumberInput.formatDecimals(v, digits)
private fun signed(v: Double, digits: Int = 1) = (if (v > 0) "+" else if (v < 0) "−" else "±") + num(abs(v), digits)

/** Farben der Phasen. Halten neutral, Diät kühl, Aufbau warm. */
@Composable
private fun phaseColor(t: PhaseType): Color = when (t) {
    PhaseType.MAINTAIN -> MaterialTheme.colorScheme.onSurfaceVariant
    PhaseType.CUT -> Color(0xFF5AA0E0)
    PhaseType.BULK -> MaterialTheme.appColors.coral
}

private val Good = Color(0xFF4CC38A)
private val Bad = Color(0xFFF0605A)

/** Körperanalyse: Phasen erkennen und Körperfett, Fett-/fettfreie Masse und Kraft bei gleichem Gewicht vergleichen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyAnalysisScreen(onBack: () -> Unit, viewModel: BodyAnalysisViewModel = appViewModel()) {
    val health = LocalAppGraph.current.platform.healthService
    val state by viewModel.state.collectAsState()
    val unit = LocalWeightUnit.current
    var editing by remember { mutableStateOf<Int?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reloadStrength() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Körperanalyse", "Body analysis")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loaded && state.phases.isEmpty()) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(tr("Noch zu wenige Daten", "Not enough data yet"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("Für die Analyse braucht es Gewichtsmessungen über mehrere Wochen. Trag dein Gewicht unter Körperdaten ein", "The analysis needs weight measurements over several weeks. Enter your weight under Body data") +
                                tr(" oder verbinde $health.", " or connect $health."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@LazyColumn
            }
            item { PhaseChartCard(state, unit) }
            item { BandCard(state, unit, viewModel) }
            if (state.outliers.isNotEmpty()) item { OutlierCard(state) }
            item {
                PhaseListCard(state, unit, onToggle = viewModel::toggle, onEdit = { editing = it }, onReset = viewModel::resetToAutomatic)
            }
            state.comparisonHint?.let { hint ->
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            state.comparison?.let { c ->
                item { ComparisonCard(c, unit, state) }
                item { StrengthCard(c, unit, state.hasTrainingData) }
            }
            if (state.loads.any { it.sessions > 0 }) item { LoadCard(state, unit) }
            item { LegendCard() }
        }
    }

    editing?.let { idx ->
        val row = state.phases.getOrNull(idx)
        if (row == null) { editing = null; return@let }
        PhaseEditDialog(
            row = row,
            load = state.loads.firstOrNull { it.span.startDay == row.stats.span.startDay },
            unit = unit,
            isLast = idx == state.phases.lastIndex,
            onDismiss = { editing = null },
            onType = { viewModel.setType(idx, it); editing = null },
            onMoveEnd = { viewModel.moveEnd(idx, it); editing = null },
            onMerge = { viewModel.mergeWithNext(idx); editing = null },
            onSplit = { d, t -> viewModel.split(idx, d, t); editing = null },
        )
    }
}

@Composable
private fun PhaseChartCard(state: BodyAnalysisState, unit: WeightUnit) {
    val weightDays = state.days.filter { it.weightKg != null }
    if (weightDays.size < 2) return
    val smooth = remember(weightDays) { PhaseDetector.smoothed(weightDays.map { it.day }, weightDays.map { it.weightKg!! }) }
    val colors = state.phases.map { phaseColor(it.stats.span.type) }
    val lineColor = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Gewicht und Phasen", "Weight and phases"), style = MaterialTheme.typography.titleMedium)
        Text(tr("7-Tage-Schnitt", "7-day average"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        val values = smooth.map { unit.fromKg(it) }
        val center = state.bandCenterKg
        val bandLo = center?.let { unit.fromKg(it - state.bandToleranceKg) }
        val bandHi = center?.let { unit.fromKg(it + state.bandToleranceKg) }
        val min = (values + listOfNotNull(bandLo)).min()
        val max = (values + listOfNotNull(bandHi)).max()
        val yTicks = remember(min, max) { ChartAxis.niceTicks(min, max, 4) }
        val d0 = weightDays.first().day
        val d1 = weightDays.last().day
        val xTicks = remember(d0, d1) { ChartAxis.timeTicks(d0 * DAY_MS, d1 * DAY_MS, 4) }
        val desc = state.phases.joinToString("; ") { tr("${it.stats.span.type.label} ${day(it.stats.span.startDay)} bis ${day(it.stats.span.endDay - 1)}", "${it.stats.span.type.label} ${day(it.stats.span.startDay)} to ${day(it.stats.span.endDay - 1)}") }
        Box(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = tr("Gewichtsverlauf mit Phasen: $desc", "Weight over time with phases: $desc") }) {
            val density = LocalDensity.current
            val left = with(density) { 40.dp.toPx() }
            val bottom = with(density) { 20.dp.toPx() }
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width - left
                val h = size.height - bottom
                val lo = minOf(min, yTicks.firstOrNull() ?: min)
                val hi = maxOf(max, yTicks.lastOrNull() ?: max)
                val vSpan = (hi - lo).takeIf { it > 1e-6 } ?: 1.0
                val dSpan = (d1 - d0).coerceAtLeast(1).toFloat()
                fun x(d: Long) = left + (d - d0) / dSpan * w
                fun y(v: Double) = ((1 - (v - lo) / vSpan) * h).toFloat()
                state.phases.forEachIndexed { i, p ->
                    val sx = x(p.stats.span.startDay.coerceAtLeast(d0))
                    val ex = x((p.stats.span.endDay).coerceAtMost(d1 + 1)).coerceAtMost(size.width)
                    drawRect(colors[i].copy(alpha = 0.18f), Offset(sx, 0f), Size(ex - sx, h))
                }
                for (v in yTicks) {
                    val yy = y(v)
                    drawLine(grid, Offset(left, yy), Offset(size.width, yy), 1f)
                    val layout = measurer.measure(num(v, 0), labelStyle)
                    drawText(layout, topLeft = Offset(left - layout.size.width - 6f, yy - layout.size.height / 2f))
                }
                xTicks.forEachIndexed { i, t ->
                    val d = t / DAY_MS
                    val layout = measurer.measure(day(d, if (d1 - d0 > 300) LocalizedDate.monthYear else LocalizedDate.dayMonth), labelStyle)
                    val cx = x(d)
                    val lx = when (i) {
                        0 -> cx
                        xTicks.lastIndex -> cx - layout.size.width
                        else -> cx - layout.size.width / 2f
                    }.coerceIn(left, size.width - layout.size.width)
                    drawText(layout, topLeft = Offset(lx, h + 4f))
                }
                if (bandLo != null && bandHi != null) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    drawRect(lineColor.copy(alpha = 0.7f), Offset(left, y(bandHi)), Size(w, y(bandLo) - y(bandHi)), style = Stroke(1.5f, pathEffect = dash))
                }
                val path = Path()
                weightDays.forEachIndexed { i, dd ->
                    val px = x(dd.day)
                    val py = y(values[i])
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Spacer(Modifier.height(6.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhaseType.entries.forEach { t -> LegendDot(phaseColor(t), t.label) }
            center?.let { LegendDot(null, tr("Band ${unit.display(it)} ${unit.symbol}", "Band ${unit.display(it)} ${unit.symbol}")) }
        }
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun LegendDot(color: Color?, label: String) {
    val outline = MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                if (color != null) drawCircle(color)
                else drawCircle(outline, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandCard(state: BodyAnalysisState, unit: WeightUnit, vm: BodyAnalysisViewModel) {
    val center = state.bandCenterKg ?: return
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Vergleichsgewicht", "Comparison weight"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Verglichen werden nur Tage, an denen dein Gewicht in diesem Band lag.", "Only days on which your weight was within this band are compared."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.setBand(center - 0.5, state.bandToleranceKg) }) { Text("−0,5") }
            Text(
                "${unit.display(center)} ${unit.symbol}",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { contentDescription = tr("Vergleichsgewicht ${unit.display(center)} ${unit.symbol}", "Comparison weight ${unit.display(center)} ${unit.symbol}") },
            )
            OutlinedButton(onClick = { vm.setBand(center + 0.5, state.bandToleranceKg) }) { Text("+0,5") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5, 0.75, 1.0, 1.5).forEach { t ->
                de.gymtracker.ui.common.StickFilterChip(
                    selected = abs(state.bandToleranceKg - t) < 1e-6,
                    onClick = { vm.setBand(center, t) },
                    label = { Text("±${unit.display(t)} ${unit.symbol}") },
                )
            }
            TextButton(onClick = vm::resetBandToCurrent) { Text(tr("Aktuelles Gewicht", "Current weight")) }
        }
    }
}

@Composable
private fun OutlierCard(state: BodyAnalysisState) {
    Column(
        Modifier.fillMaxWidth().background(Color(0x33F7B731), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(tr("⚠ Körperfett-Ausreißer nicht gewertet", "⚠ Body fat outliers not counted"), style = MaterialTheme.typography.titleSmall)
        state.outliers.take(5).forEach { o ->
            Text(
                tr("${day(o.day)}: ${num(o.value)} % (Umgebung ${num(o.reference)} %)", "${day(o.day)}: ${num(o.value)} % (surroundings ${num(o.reference)} %)"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (state.outliers.size > 5) Text(tr("und ${state.outliers.size - 5} weitere", "and ${state.outliers.size - 5} more"), style = MaterialTheme.typography.bodySmall)
        Text(
            tr("Mindestens ${num(de.gymtracker.core.health.BodyFatOutliers.THRESHOLD)} %-Punkte Abstand zu den Werten der umliegenden Woche. Typisch: Waagenwechsel, anderer Messmodus oder Messung nach dem Training.", "At least ${num(de.gymtracker.core.health.BodyFatOutliers.THRESHOLD)} percentage points away from the values of the surrounding week. Typical causes: switching scales, a different measuring mode or measuring after a workout."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PhaseListCard(
    state: BodyAnalysisState,
    unit: WeightUnit,
    onToggle: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onReset: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (open) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand")) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("Phasen (${state.phases.size})", "Phases (${state.phases.size})"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        if (!open) return@AppCard
        Text(tr("Zwei Phasen zum Vergleichen anhaken.", "Tick two phases to compare."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.phases.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider()
            val s = row.stats
            val checked = i in state.selected
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onToggle(i) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { onToggle(i) })
                PhaseDot(phaseColor(s.span.type))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("${s.span.type.label} · ${day(s.span.startDay)} – ${day(s.span.endDay - 1)} · ${s.span.days / 7} Wo.", "${s.span.type.label} · ${day(s.span.startDay)} – ${day(s.span.endDay - 1)} · ${s.span.days / 7} wk"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        tr("${unit.display(s.startWeightKg)} → ${unit.display(s.endWeightKg)} ${unit.symbol} · ${signed(s.ratePercentPerWeek, 2)} %/Wo.", "${unit.display(s.startWeightKg)} → ${unit.display(s.endWeightKg)} ${unit.symbol} · ${signed(s.ratePercentPerWeek, 2)} %/wk") +
                            (s.meanBodyFat?.let { tr(" · Fett Ø ${num(it)} % (${s.bodyFatCount})", " · fat avg ${num(it)} % (${s.bodyFatCount})") } ?: tr(" · kein Körperfett", " · no body fat")),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        row.band?.let { b ->
                            tr("Im Band: ${day(b.firstDay)} – ${day(b.lastDay)}, ", "In band: ${day(b.firstDay)} – ${day(b.lastDay)}, ") +
                                (b.bodyFatMean?.let { tr("Fett ${num(it)} % (${b.bodyFatCount})", "fat ${num(it)} % (${b.bodyFatCount})") } ?: tr("ohne Körperfett", "without body fat"))
                        } ?: tr("Erreicht das Vergleichsgewicht nicht", "Does not reach the comparison weight"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onEdit(i) }) { Icon(Icons.Filled.Edit, tr("Phase ${s.span.type.label} ab ${day(s.span.startDay)} bearbeiten", "Edit phase ${s.span.type.label} from ${day(s.span.startDay)}")) }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.manual) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Von Hand bearbeitet.", "Edited by hand."), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onReset) { Text(tr("Automatisch neu erkennen", "Detect again automatically")) }
            }
        } else {
            Text(
                tr("Automatisch erkannt aus den Wendepunkten im 7-Tage-Schnitt. Über den Stift änderst du Typ und Grenzen.", "Detected automatically from the turning points in the 7-day average. Use the pencil to change type and limits."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Bewegtes Gewicht (Tonnage) je Phase, auf die Woche normiert, damit kurze und lange Phasen vergleichbar sind. */
@Composable
private fun LoadCard(state: BodyAnalysisState, unit: WeightUnit) {
    val maxKg = state.loads.maxOf { it.kgPerWeek }.coerceAtLeast(1.0)
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Bewegtes Gewicht je Phase", "Weight moved per phase"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            tr("Summe aus Gewicht × Wiederholungen aller Arbeitssätze, pro Woche gerechnet.", "Sum of weight × reps of all working sets, calculated per week."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        state.loads.forEachIndexed { i, l ->
            val type = l.span.type
            val prev = state.loads.getOrNull(i - 1)
            val change = prev?.let { de.gymtracker.core.health.PhaseLoads.changePercent(it, l) }
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PhaseDot(phaseColor(type))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${type.label} · ${day(l.span.startDay)} – ${day(l.span.endDay - 1)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    change?.let { Text("${arrow(it)} ${signed(it, 0)} %", style = MaterialTheme.typography.labelMedium) }
                }
                val color = phaseColor(type)
                val track = MaterialTheme.colorScheme.surfaceVariant
                Canvas(Modifier.fillMaxWidth().height(12.dp).padding(vertical = 3.dp).clearAndSetSemantics { }) {
                    drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                    drawRoundRect(
                        color,
                        size = androidx.compose.ui.geometry.Size((size.width * (l.kgPerWeek / maxKg)).toFloat().coerceAtLeast(size.height), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    )
                }
                Text(
                    if (l.sessions == 0) tr("Kein Training in dieser Phase", "No training in this phase")
                    else tr("${unit.formatTonnage(l.kgPerWeek)}/Wo. · ${num(l.sessionsPerWeek)} Trainings/Wo. · Ø ${unit.formatTonnage(l.kgPerSession ?: 0.0)} je Training · ${l.sessions} Trainings gesamt", "${unit.formatTonnage(l.kgPerWeek)}/wk · ${num(l.sessionsPerWeek)} workouts/wk · avg ${unit.formatTonnage(l.kgPerSession ?: 0.0)} per workout · ${l.sessions} workouts in total"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            tr("Prozent: Änderung des Wochenvolumens zur Phase davor (erst ab 1 Woche Länge). Kein Urteil über gut oder schlecht: in der Diät ist weniger Volumen normal.", "Percent: change of weekly volume compared with the phase before (from 1 week in length). Not a judgment of good or bad: less volume is normal on a diet."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PhaseDot(color: Color) {
    Box(Modifier.size(10.dp)) { Canvas(Modifier.fillMaxSize()) { drawCircle(color) } }
}

/** Farbige Kennzeichnung mit Pfeil und Text, nie Farbe allein. */
@Composable
private fun StatusChip(status: ChangeStatus, text: String) {
    val (bg, fg) = when (status) {
        ChangeStatus.BETTER -> Good.copy(alpha = 0.18f) to Good
        ChangeStatus.WORSE -> Bad.copy(alpha = 0.18f) to Bad
        ChangeStatus.WITHIN_NOISE, ChangeStatus.INSUFFICIENT ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val suffix = when (status) {
        ChangeStatus.BETTER -> tr(", besser", ", better")
        ChangeStatus.WORSE -> tr(", schlechter", ", worse")
        ChangeStatus.WITHIN_NOISE -> tr(", unter Messrauschen", ", below measurement noise")
        ChangeStatus.INSUFFICIENT -> ""
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics { contentDescription = text + suffix },
    )
}

private fun arrow(d: Double) = if (d > 0) "▲" else if (d < 0) "▼" else "="

@Composable
private fun ComparisonCard(c: BodyComparison, unit: WeightUnit, state: BodyAnalysisState) {
    val center = state.bandCenterKg ?: return
    val (a, b) = state.selected.sorted().map { state.phases[it] }
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Vergleich bei ${unit.display(center)} ${unit.symbol}", "Comparison at ${unit.display(center)} ${unit.symbol}"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        CompareHeader(
            "${a.stats.span.type.label}\n${day(c.before.firstDay, LocalizedDate.dayMonth)}–${day(c.before.lastDay)}",
            "${b.stats.span.type.label}\n${day(c.after.firstDay, LocalizedDate.dayMonth)}–${day(c.after.lastDay)}",
        )
        CompareRow(tr("Gewicht im Band", "Weight in band"), "${unit.display(c.before.weightMeanKg)} ${unit.symbol}", "${unit.display(c.after.weightMeanKg)} ${unit.symbol}", null)
        CompareRow(tr("Körperfett", "Body fat"), c.bodyFat.before?.let { num(it) + " %" }, c.bodyFat.after?.let { num(it) + " %" }) {
            metricChip(c.bodyFat) { d -> "${arrow(d)} ${num(abs(d))} %-Pkt." }
        }
        CompareRow(tr("Fettmasse", "Fat mass"), c.fatMass.before?.let { unit.display(it) + " " + unit.symbol }, c.fatMass.after?.let { unit.display(it) + " " + unit.symbol }) {
            metricChip(c.fatMass) { d -> "${arrow(d)} ${unit.display(abs(d))} ${unit.symbol}" }
        }
        CompareRow(tr("Fettfreie Masse", "Fat-free mass"), c.leanMass.before?.let { unit.display(it) + " " + unit.symbol }, c.leanMass.after?.let { unit.display(it) + " " + unit.symbol }) {
            metricChip(c.leanMass) { d -> "${arrow(d)} ${unit.display(abs(d))} ${unit.symbol}" }
        }
        CompareRow(tr("Kraft (Median)", "Strength (median)"), null, null) {
            val m = c.strength.medianPercent
            StatusChip(c.strength.status, if (m == null) tr("keine Daten", "no data") else "${arrow(m)} ${num(abs(m))} %")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Ergebnis: ${c.verdict}", "Result: ${c.verdict}"),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            tr("Körperfettmessungen im Band: ${c.before.bodyFatCount} bzw. ${c.after.bodyFatCount}. Fett- und fettfreie Masse sind aus Gewicht und Körperfett der Waage geschätzt.", "Body fat measurements in the band: ${c.before.bodyFatCount} and ${c.after.bodyFatCount}. Fat and fat-free mass are estimated from the scale's weight and body fat."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun metricChip(m: MetricChange, text: (Double) -> String) {
    val d = m.delta
    when {
        d == null -> StatusChip(ChangeStatus.INSUFFICIENT, tr("keine Daten", "no data"))
        m.status == ChangeStatus.INSUFFICIENT -> StatusChip(ChangeStatus.INSUFFICIENT, tr("zu wenige Messungen", "too few measurements"))
        else -> StatusChip(m.status, text(d))
    }
}

@Composable
private fun CompareHeader(a: String, b: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Spacer(Modifier.weight(1.2f))
        Text(a, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(b, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Text(tr("Änderung", "Change"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1.3f))
    }
}

@Composable
private fun CompareRow(label: String, a: String?, b: String?, chip: (@Composable () -> Unit)?) {
    HorizontalDivider(Modifier.padding(vertical = 2.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.2f))
        Text(a ?: "–", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(b ?: "–", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Box(Modifier.weight(1.3f), contentAlignment = Alignment.CenterEnd) { chip?.invoke() }
    }
}

@Composable
private fun StrengthCard(c: BodyComparison, unit: WeightUnit, hasTrainingData: Boolean) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Kraft je Übung", "Strength per exercise"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(tr("Bester geschätzter 1RM im Zeitraum der Band-Tage", "Best estimated 1RM in the period of the band days"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (c.strength.exercises.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (hasTrainingData) tr("Keine Übung wurde in beiden Zeiträumen an mindestens ${BodyComparisons.MIN_SESSIONS} Tagen trainiert.", "No exercise was trained on at least ${BodyComparisons.MIN_SESSIONS} days in both periods.")
                else tr("Keine Trainingsdaten. Trainings kannst du auch nachträglich eintragen.", "No training data. You can also add workouts afterwards."),
                style = MaterialTheme.typography.bodyMedium,
            )
            return@AppCard
        }
        Spacer(Modifier.height(4.dp))
        CompareHeader(tr("Vorher", "Before"), tr("Nachher", "After"))
        c.strength.exercises.forEach { e ->
            CompareRow(e.name, "${unit.display(e.beforeKg)} ${unit.symbol}", "${unit.display(e.afterKg)} ${unit.symbol}") {
                StatusChip(e.status, "${arrow(e.changePercent)} ${num(abs(e.changePercent))} %")
            }
        }
        c.strength.medianPercent?.let { m ->
            CompareRow(tr("Gesamt (Median)", "Overall (median)"), null, null) { StatusChip(c.strength.status, "${arrow(m)} ${num(abs(m))} %") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Nur Übungen mit mindestens ${BodyComparisons.MIN_SESSIONS} Trainingstagen auf beiden Seiten. Gesamt = Median der Einzelübungen.", "Only exercises with at least ${BodyComparisons.MIN_SESSIONS} training days on both sides. Overall = median of the individual exercises."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegendCard() {
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("So lesen sich die Farben", "How to read the colors"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusChip(ChangeStatus.BETTER, tr("▲▼ besser", "▲▼ better"))
            StatusChip(ChangeStatus.WORSE, tr("▲▼ schlechter", "▲▼ worse"))
            StatusChip(ChangeStatus.WITHIN_NOISE, tr("unter Messrauschen", "below measurement noise"))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Grün oder Rot nur, wenn die Änderung über dem Messrauschen liegt: Körperfett ${num(BodyComparisons.BODY_FAT_NOISE)} %-Punkt ", "Green or red only if the change is above the measurement noise: body fat ${num(BodyComparisons.BODY_FAT_NOISE)} percentage point ") +
                tr("(Tag-zu-Tag-Fehler einer Impedanzwaage ca. 1 %-Punkt), Kraft ${num(BodyComparisons.STRENGTH_NOISE_PERCENT)} %. ", "(day-to-day error of an impedance scale about 1 percentage point), strength ${num(BodyComparisons.STRENGTH_NOISE_PERCENT)} %. ") +
                tr("Ein Urteil zum Körperfett erst ab ${BodyComparisons.MIN_BODY_FAT_COUNT} Messungen je Phase. Vergleichbar ist nur, was unter gleichen Bedingungen gemessen wurde (morgens, nüchtern).", "A verdict on body fat only from ${BodyComparisons.MIN_BODY_FAT_COUNT} measurements per phase. Only values measured under the same conditions are comparable (morning, fasted)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhaseEditDialog(
    row: PhaseRow,
    load: PhaseLoad?,
    unit: WeightUnit,
    isLast: Boolean,
    onDismiss: () -> Unit,
    onType: (PhaseType) -> Unit,
    onMoveEnd: (Long) -> Unit,
    onMerge: () -> Unit,
    onSplit: (Long, PhaseType) -> Unit,
) {
    val span = row.stats.span
    var end by remember(span) { mutableLongStateOf(span.endDay) }
    var splitAt by remember(span) { mutableLongStateOf(span.startDay + span.days / 2) }
    var splitType by remember(span) { mutableStateOf(PhaseType.MAINTAIN) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Phase bearbeiten", "Edit phase")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${day(span.startDay)} – ${day(span.endDay - 1)}", style = MaterialTheme.typography.bodyMedium)
                load?.takeIf { it.sessions > 0 }?.let {
                    Text(
                        tr("Bewegtes Gewicht: ${unit.formatTonnage(it.kgPerWeek)} pro Woche · ${it.sessions} Trainings", "Weight moved: ${unit.formatTonnage(it.kgPerWeek)} per week · ${it.sessions} workouts"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(tr("Typ", "Type"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhaseType.entries.forEach { t -> de.gymtracker.ui.common.StickFilterChip(selected = span.type == t, onClick = { onType(t) }, label = { Text(t.label) }) }
                }
                if (!isLast) {
                    Text(tr("Ende verschieben", "Move end"), style = MaterialTheme.typography.titleSmall)
                    DayStepper(end - 1, onChange = { end = it + 1 }, min = span.startDay, max = null)
                    if (end != span.endDay) TextButton(onClick = { onMoveEnd(end) }) { Text(tr("Ende auf ${day(end - 1)} setzen", "Set end to ${day(end - 1)}")) }
                }
                if (span.days >= 2) {
                    Text(tr("Teilen", "Split"), style = MaterialTheme.typography.titleSmall)
                    DayStepper(splitAt, onChange = { splitAt = it }, min = span.startDay + 1, max = span.endDay - 1)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhaseType.entries.forEach { t -> de.gymtracker.ui.common.StickFilterChip(selected = splitType == t, onClick = { splitType = t }, label = { Text(tr("danach ${t.label}", "then ${t.label}")) }) }
                    }
                    TextButton(onClick = { onSplit(splitAt, splitType) }) { Text(tr("Ab ${day(splitAt)} teilen", "Split from ${day(splitAt)}")) }
                }
                if (!isLast) OutlinedButton(onClick = onMerge) { Text(tr("Mit nächster Phase zusammenführen", "Merge with next phase")) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Fertig", "Done")) } },
    )
}

@Composable
private fun DayStepper(value: Long, onChange: (Long) -> Unit, min: Long, max: Long?) {
    fun set(v: Long) = onChange(v.coerceAtLeast(min).let { if (max != null) it.coerceAtMost(max) else it })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { set(value - 7) }) { Text("−7") }
        TextButton(onClick = { set(value - 1) }) { Text("−1") }
        Text(day(value), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        TextButton(onClick = { set(value + 1) }) { Text("+1") }
        TextButton(onClick = { set(value + 7) }) { Text("+7") }
    }
}
