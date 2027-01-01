package de.gymtracker.ui.nutrition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.training.MiniBars
import de.gymtracker.ui.training.MiniLine
import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import de.gymtracker.ui.common.Button
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.nutrition.CheckIn
import de.gymtracker.core.nutrition.CheckInStatus
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.plusDays
import de.gymtracker.core.time.today
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.ui.body.AddWeightDialog
import de.gymtracker.ui.body.BodyDataViewModel
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.Floribaer
import de.gymtracker.ui.common.FloribaerPose
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.progress.BarChart
import de.gymtracker.ui.progress.LineChart
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

data class CoachState(
    val target: CalorieTargetEntity,
    val checkIn: CheckIn,
    /** Kalorien der letzten Tage, 0 = nichts eingetragen. */
    val kcal: List<Pair<LocalDate, Int>> = emptyList(),
)

class CoachViewModel(private val repo: NutritionRepository) : ViewModel() {
    private val _state = MutableStateFlow<CoachState?>(null)
    val state: StateFlow<CoachState?> = _state.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun refresh() = viewModelScope.launch { load() }

    private suspend fun load() {
        val today = today()
        _state.value = withContext(Dispatchers.Default) {
            val target = repo.observeTarget().first() ?: return@withContext null
            val checkIn = repo.checkIn(today) ?: return@withContext null
            val from = today.minusDays(DAYS - 1)
            val kcal = repo.kcalPerDay(from)
            CoachState(target, checkIn, List(DAYS) { from.plusDays(it) }.map { it to (kcal[it] ?: 0.0).roundToInt() })
        }
    }

    /** Antwort auf den angezeigten Vorschlag. Erst hier ändert sich das Ziel. */
    fun answer(accept: Boolean) {
        val shown = _state.value?.checkIn ?: return
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                repo.finishCheckIn(shown, accept)
                load()
            } finally {
                _busy.value = false
            }
        }
    }

    private companion object {
        const val DAYS = 14
    }
}

private const val WEIGHT_DAYS = 28

@Composable
fun CoachScreen(onEditGoal: () -> Unit, viewModel: CoachViewModel = appViewModel(), body: BodyDataViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val bodyState by body.state.collectAsState()
    var addWeight by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    // Neue Messung: der Coach rechnet gleich neu.
    LaunchedEffect(bodyState.entries) { if (bodyState.loaded) viewModel.refresh() }

    CoachContent(state, bodyState.entries, busy, onAnswer = viewModel::answer, onAddWeight = { addWeight = true }, onEditGoal = onEditGoal)
    if (addWeight) {
        AddWeightDialog(
            LocalWeightUnit.current, onDismiss = { addWeight = false },
            onSave = { kg, fat -> body.addManual(kg, fat); addWeight = false },
        )
    }
}

@Composable
fun CoachContent(
    state: CoachState?,
    entries: List<BodyMetricEntity>,
    busy: Boolean,
    onAnswer: (Boolean) -> Unit,
    onAddWeight: () -> Unit,
    onEditGoal: () -> Unit,
    animate: Boolean = true,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = dockPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Coach", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                    Text(tr("Wochen-Check-in", "Weekly check-in"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PartSwitchButton(AppPart.WORKOUT)
            }
        }
        val s = state ?: return@LazyColumn
        item { Speech(s.checkIn, animate) }
        if (s.checkIn.reasons.isNotEmpty()) item { Reasons(s, busy, onAnswer) }
        item { Text(tr("Überblick", "Overview"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) }
        item { GoalCard(s.target, onEditGoal) }
        item { Overview(entries, s.kcal, onAddWeight) }
    }
}

@Composable
private fun Speech(c: CheckIn, animate: Boolean) {
    val pose = when (c.status) {
        CheckInStatus.KEEP -> FloribaerPose.CHEER
        CheckInStatus.NEEDS_DATA -> FloribaerPose.THINK
        CheckInStatus.CHANGE, CheckInStatus.NOT_DUE -> FloribaerPose.THUMB
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Floribaer(size = 130.dp, animate = animate, pose = pose, description = if (pose == FloribaerPose.CHEER) tr("Floribär jubelt", "Floribär cheers") else pose.description)
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp),
            modifier = Modifier.weight(1f),
        ) { Text(c.headline, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
    }
}

@Composable
private fun Reasons(s: CoachState, busy: Boolean, onAnswer: (Boolean) -> Unit) {
    val c = s.checkIn
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Warum?", "Why?"), style = MaterialTheme.typography.titleMedium)
            c.reasons.forEach { Text(LocalWeightUnit.current.inText(it), style = MaterialTheme.typography.bodyMedium) }
            val proposal = c.proposal
            if (c.status == CheckInStatus.CHANGE && proposal != null) {
                Text(tr("Neu: ${proposal.macroText()}", "New: ${proposal.macroText()}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { onAnswer(true) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("${proposal.kcal.grouped()} kcal übernehmen", "Apply ${proposal.kcal.grouped()} kcal")) }
                TextButton(onClick = { onAnswer(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Bei ${s.target.kcal.grouped()} bleiben", "Stay at ${s.target.kcal.grouped()}")) }
            } else if (c.status == CheckInStatus.KEEP) {
                Button(onClick = { onAnswer(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Alles klar", "Got it")) }
            }
        }
    }
}

@Composable
private fun GoalCard(t: CalorieTargetEntity, onEdit: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Tagesziel: ${t.goal.nutritionLabel}", "Daily target: ${t.goal.nutritionLabel}"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text(tr("Ändern", "Change")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RollingNumber(t.kcal.grouped(), "kcal-target", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.alignByBaseline())
            Text(tr("kcal · Bedarf ${t.maintenanceKcal.grouped()}", "kcal · need ${t.maintenanceKcal.grouped()}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
        }
        Text(tr("${t.proteinG} g Eiweiß · ${t.carbsG} g Kohlenhydrate · ${t.fatG} g Fett", "${t.proteinG} g protein · ${t.carbsG} g carbohydrates · ${t.fatG} g fat"), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Zwei Kacheln für Kalorien und Gewicht; ein Tipp zeigt darunter das große Diagramm mit Einzelwerten. */
@Composable
private fun Overview(entries: List<BodyMetricEntity>, kcal: List<Pair<LocalDate, Int>>, onAddWeight: () -> Unit) {
    val unit = LocalWeightUnit.current
    val colors = MaterialTheme.appColors
    val days = weightDays(entries)
    var open by rememberSaveable { mutableStateOf("") }
    // Heute ist noch nicht vorbei und zählt nicht in den Schnitt.
    val logged = kcal.dropLast(1).filter { it.second > 0 }.ifEmpty { kcal.filter { it.second > 0 } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(
                tr("Kalorien", "Calories"), tr("14 Tage", "14 days"),
                if (logged.isEmpty()) "–" else logged.map { it.second }.average().roundToInt().grouped(), tr("Ø kcal", "avg kcal"),
                Modifier.weight(1f), onClick = { open = if (open == "kcal") "" else "kcal" },
            ) { MiniBars(kcal.map { it.second.toDouble() }, colors.coral) }
            Tile(
                tr("Gewicht", "Weight"), tr("4 Wochen", "4 weeks"),
                days.lastOrNull()?.let { unit.display(it.second) } ?: "–", unit.symbol,
                Modifier.weight(1f), onClick = { open = if (open == "weight") "" else "weight" },
                action = { TextButton(onClick = onAddWeight) { Text(tr("Eintragen", "Log")) } },
            ) { MiniLine(days.map { it.second }, colors.violet) }
        }
        if (open == "kcal") KcalCard(kcal)
        if (open == "weight") WeightCard(entries)
    }
}

@Composable
private fun Tile(
    title: String,
    range: String,
    value: String,
    unit: String,
    modifier: Modifier,
    onClick: () -> Unit,
    action: @Composable () -> Unit = {},
    chart: @Composable () -> Unit,
) {
    AppCard(modifier, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(range, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.padding(vertical = 8.dp)) { chart() }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(" $unit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            action()
        }
    }
}

/** Ein Wert pro Tag: die letzte Messung, damit der Coach dasselbe Gewicht zeigt wie Dashboard und Körperdaten. */
@Composable
private fun weightDays(entries: List<BodyMetricEntity>): List<Pair<LocalDate, Double>> =
    remember(entries) {
        val zone = TimeZone.currentSystemDefault()
        val since = today(zone).minusDays(WEIGHT_DAYS)
        entries.sortedBy { it.timestampMs }.mapNotNull { e -> e.weightKg?.let { Instant.fromEpochMilliseconds(e.timestampMs).toLocalDateTime(zone).date to it } }
            .filter { it.first > since }.groupBy({ it.first }, { it.second }).mapValues { it.value.last() }.toList().sortedBy { it.first }
    }

@Composable
private fun WeightCard(entries: List<BodyMetricEntity>) {
    val unit = LocalWeightUnit.current
    val days = weightDays(entries)
    var selected by remember(days) { mutableIntStateOf(days.lastIndex.coerceAtLeast(0)) }
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Gewicht, letzte 4 Wochen", "Weight, last 4 weeks"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        if (days.isEmpty()) {
            Text(tr("Noch keine Messung in diesem Zeitraum.", "No measurement in this period yet."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LineChart(
                values = days.map { unit.fromKg(it.second).toFloat() }, labels = days.map { "${it.first.day}." },
                selected = selected, onSelect = { selected = it },
                valueText = { i -> tr("${unit.display(days[i].second)} ${unit.symbol} am ${days[i].first.format(LocalizedDate.dayMonthShort)}", "${unit.display(days[i].second)} ${unit.symbol} on ${days[i].first.format(LocalizedDate.dayMonthShort)}") },
                description = tr("Gewichtsverlauf der letzten 4 Wochen", "Weight over the last 4 weeks"),
                color = MaterialTheme.appColors.violet,
            )
        }
    }
}

@Composable
private fun KcalCard(days: List<Pair<LocalDate, Int>>) {
    var selected by remember(days) { mutableIntStateOf(days.lastIndex) }
    AppCard(Modifier.fillMaxWidth()) {
        Text(tr("Kalorien, letzte 14 Tage", "Calories, last 14 days"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        BarChart(
            values = days.map { it.second.toFloat() }, labels = days.map { "${it.first.day}." },
            selected = selected, onSelect = { selected = it },
            valueText = { i -> days[i].let { (d, k) -> if (k == 0) tr("Nichts eingetragen am ${d.format(LocalizedDate.dayMonthShort)}", "Nothing logged on ${d.format(LocalizedDate.dayMonthShort)}") else tr("${k.grouped()} kcal am ${d.format(LocalizedDate.dayMonthShort)}", "${k.grouped()} kcal on ${d.format(LocalizedDate.dayMonthShort)}") } },
            description = tr("Gegessene Kalorien der letzten 14 Tage", "Calories eaten over the last 14 days"),
            color = MaterialTheme.appColors.coral,
        )
    }
}
