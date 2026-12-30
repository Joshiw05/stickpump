package de.gymtracker.ui.training

import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.dockPadding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.health.Steps
import de.gymtracker.core.health.StepsSummary
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.today
import de.gymtracker.data.health.StepsHistory
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.theme.appColors
import kotlinx.datetime.LocalDate

private enum class StepsRange(val days: Int) { WEEK(7), MONTH(30), QUARTER(90) }

/** Eigene Seite zur Schritte-Karte: Zeitraum wählen, Balken antippen, Kennzahlen darunter. */
@Composable
fun StepsScreen(onBack: () -> Unit, viewModel: StepsViewModel = appViewModel()) {
    val history by viewModel.history.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val platform = LocalAppGraph.current.platform
    val launcher = de.gymtracker.ui.settings.rememberHealthRequest { viewModel.refresh() }
    LaunchedEffect(Unit) { viewModel.refresh() }
    StepsContent(
        history, loaded, remember { today() }, platform.healthService, onBack,
        goalCard = { StepsGoalCard(platform.healthService) },
        onUnlock = { launcher(setOf(it)) },
    )
}

/** Die Seite ohne ViewModel, damit sie sich mit Beispieldaten zeichnen lässt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsContent(
    h: StepsHistory?,
    loaded: Boolean,
    today: LocalDate,
    service: String,
    onBack: () -> Unit,
    goalCard: @Composable () -> Unit = {},
    onUnlock: (String) -> Unit,
) {
    var range by remember { mutableStateOf(StepsRange.WEEK) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Schritte", "Steps")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (h == null) {
                if (loaded) item {
                    Text(
                        tr("Keine Schritte verfügbar. Prüfe die Freigabe in $service.", "No steps available. Check the permission in $service."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@LazyColumn
            }
            val ranges = StepsRange.entries.filter { it.days <= h.days.size }
            val active = if (range in ranges) range else StepsRange.WEEK
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ranges.forEach { r ->
                        StickFilterChip(selected = active == r, onClick = { range = r }, label = { Text(rangeLabel(r)) })
                    }
                }
            }
            val summary = Steps.summarize(h.days, h.goal, active.days)
            if (summary != null) {
                item(key = active) { StepsChartCard(summary, today, service) }
                item { StepsFigures(summary, active.days) }
            }
            item { goalCard() }
            h.unlockPermission?.let { permission ->
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(
                            tr("Für 3 Monate braucht Stickpump Zugriff auf ältere Daten in $service.", "For 3 months, Stickpump needs access to older data in $service."),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        OutlinedButton(onClick = { onUnlock(permission) }) { Text(tr("Erlauben", "Allow")) }
                    }
                }
            }
        }
    }
}

private fun rangeLabel(r: StepsRange) = when (r) {
    StepsRange.WEEK -> tr("Woche", "Week")
    StepsRange.MONTH -> tr("Monat", "Month")
    StepsRange.QUARTER -> tr("3 Monate", "3 months")
}

@Composable
private fun StepsChartCard(s: StepsSummary, today: LocalDate, service: String) {
    val last = s.days.lastIndex
    var selected by remember { mutableIntStateOf(last) }
    fun dateOf(i: Int) = today.minusDays(last - i)
    val dateText = if (selected == last) tr("Heute", "Today") else LocalizedDate.weekdayShortYear.format(dateOf(selected))
    val value = thousands(s.days[selected])
    val bar = MaterialTheme.appColors.violet
    val hit = MaterialTheme.appColors.green
    val pick = MaterialTheme.appColors.coral
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val max = maxOf(s.days.max(), (s.goal * 1.1).toLong()).toFloat()
    AppCard(Modifier.fillMaxWidth(), animateSize = false) {
        Text(dateText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RollingNumber(value, "steps-day", style = MaterialTheme.typography.headlineMedium)
        Text(
            tr("Ziel ${thousands(s.goal.toLong())}", "Goal ${thousands(s.goal.toLong())}"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val gap = if (s.days.size > 30) 1.dp else if (s.days.size > 7) 2.dp else 8.dp
        Canvas(
            Modifier.fillMaxWidth().height(160.dp).padding(top = 12.dp)
                .semantics { contentDescription = "$dateText: $value" }
                .pointerInput(s.days.size) {
                    detectTapGestures { p ->
                        selected = (p.x / size.width * s.days.size).toInt().coerceIn(0, last)
                    }
                },
        ) {
            val g = gap.toPx()
            val w = (size.width - g * last) / s.days.size
            s.days.forEachIndexed { i, v ->
                val h = (v / max * size.height).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = when { i == selected -> pick; v >= s.goal -> hit; else -> bar },
                    topLeft = Offset(i * (w + g), size.height - h), size = Size(w, h),
                    cornerRadius = CornerRadius(minOf(4.dp.toPx(), w / 2)),
                )
            }
            val y = size.height - s.goal / max * size.height
            drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            if (s.days.size == 7) {
                s.days.indices.forEach { Axis(if (it == last) tr("Heute", "Today") else weekdayShort(dateOf(it).dayOfWeek)) }
            } else {
                listOf(0, last / 2, last).forEach { Axis(LocalizedDate.dayMonth.format(dateOf(it))) }
            }
        }
        Text(
            tr("Balken antippen für den Tageswert. Grün: Ziel erreicht. Quelle: $service", "Tap a bar for the daily value. Green: goal reached. Source: $service"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Axis(text: String) =
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)

@Composable
private fun StepsFigures(s: StepsSummary, days: Int) {
    AppCard(Modifier.fillMaxWidth(), animateSize = false) {
        Figure(tr("Durchschnitt pro Tag", "Daily average"), thousands(s.average))
        HorizontalDivider()
        Figure(tr("Bester Tag", "Best day"), thousands(s.best))
        HorizontalDivider()
        Figure(tr("Tage mit erreichtem Ziel", "Days goal reached"), tr("${s.goalDays} von $days", "${s.goalDays} of $days"))
        HorizontalDivider()
        Figure(tr("Summe", "Total"), thousands(s.total))
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
