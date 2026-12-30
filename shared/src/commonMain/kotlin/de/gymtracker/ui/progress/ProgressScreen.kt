package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.BodyMap
import de.gymtracker.core.stats.BodySide
import de.gymtracker.core.stats.ExercisePoint
import de.gymtracker.core.stats.RecoveryStatus
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.core.stats.VolumeZone
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.isoWeek
import de.gymtracker.core.time.plusDays
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat
import de.gymtracker.data.stats.LevelsResult
import de.gymtracker.data.stats.WeekVolume
import de.gymtracker.ui.common.LocalAppSettings
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.training.formatDate
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

private val TABS = listOf(tr("Übersicht", "Overview"), tr("Volumen", "Volume"), "Levels", tr("Übungen", "Exercises"), tr("Rekorde", "Records"))
private fun Instant.localDate() = toLocalDateTime(TimeZone.currentSystemDefault()).date

@Composable
fun ProgressScreen(viewModel: ProgressViewModel = appViewModel()) {
    val secondaryWeight = LocalAppSettings.current.secondaryWeight
    androidx.compose.runtime.LaunchedEffect(secondaryWeight) { viewModel.refresh() }
    // Tabs per Wischen wechseln (Pager) oder per Tippen auf den Reiter.
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { TABS.size })
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { viewModel.refresh() }
    // In der iPhone-Web-App kann eine Wischgeste ohne Loslassen enden, dann bliebe die Seite halb verschoben stehen.
    LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.currentPageOffsetFraction }.collectLatest { offset ->
            if (offset == 0f) return@collectLatest
            kotlinx.coroutines.delay(1500)
            // Außerhalb von collectLatest, sonst bräche die erste Bewegung das Einrasten selbst wieder ab.
            scope.launch {
                pager.scroll(androidx.compose.foundation.MutatePriority.PreventUserInput) {}
                pager.animateScrollToPage(pager.currentPage)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = pager.currentPage, edgePadding = 8.dp) {
            TABS.forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t) },
                )
            }
        }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (page) {
                    0 -> OverviewTab(viewModel)
                    1 -> VolumeTab(viewModel)
                    2 -> LevelsTab(viewModel)
                    3 -> ExercisesTab(viewModel)
                    else -> RecordsTab(viewModel)
                }
            }
        }
    }
}

// Übersicht

private enum class Metric(val label: String) { SETS(tr("Sätze", "Sets")), TONNAGE(tr("Volumen", "Volume")), SESSIONS(tr("Trainings", "Workouts")) }

private fun WeekSummary.value(m: Metric): Float = when (m) {
    Metric.SETS -> workingSets.toFloat()
    Metric.TONNAGE -> (tonnageKg / 1000.0).toFloat()
    Metric.SESSIONS -> sessions.toFloat()
}

private fun weekNumber(start: Instant): Int = start.localDate().isoWeek().second

@Composable
private fun OverviewTab(vm: ProgressViewModel) {
    val unit = LocalWeightUnit.current
    val weekly by vm.weekly.collectAsState()
    val loaded by vm.loaded.collectAsState()
    var metric by remember { mutableStateOf(Metric.SETS) }
    var selected by remember { mutableIntStateOf(-1) }
    if (weekly.isEmpty() || weekly.all { it.sessions == 0 }) {
        if (loaded) EmptyHint(tr("Noch keine abgeschlossenen Trainings. Sobald du ein Training beendest, erscheint hier deine Übersicht.", "No completed workouts yet. As soon as you finish a workout, your overview appears here."))
        return
    }
    val current = weekly.last()
    val previous = weekly.getOrNull(weekly.lastIndex - 1)
    val streak = de.gymtracker.core.stats.Summaries.weekStreak(weekly)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Diese Woche", "This week"), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat(tr("Trainings", "Workouts"), current.sessions.toString(), previous?.let { delta(current.sessions.toDouble() - it.sessions, "") })
                Stat(tr("Sätze", "Sets"), current.workingSets.toString(), previous?.let { delta(current.workingSets.toDouble() - it.workingSets, "") })
                Stat(tr("Volumen", "Volume"), unit.formatTonnage(current.tonnageKg), previous?.let { tonnageDelta(current.tonnageKg - it.tonnageKg, unit) })
                Stat(tr("Dauer", "Duration"), TimeFormat.duration(current.durationSeconds).let { it }, null)
            }
            Text(
                if (streak > 0) tr("Serie: $streak Wochen in Folge mit Training", "Streak: $streak weeks in a row with training") else tr("Noch keine Wochenserie", "No weekly streak yet"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Letzte ${weekly.size} Wochen", "Last ${weekly.size} weeks"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Metric.entries.forEach { m -> de.gymtracker.ui.common.StickFilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(m.label) }) }
                de.gymtracker.ui.common.InfoButton(if (metric == Metric.SETS) de.gymtracker.core.glossary.GlossaryTerm.WORKING_SET else de.gymtracker.core.glossary.GlossaryTerm.VOLUME)
            }
            val idx = if (selected in weekly.indices) selected else weekly.lastIndex
            BarChart(
                values = weekly.map { it.value(metric) },
                labels = weekly.map { "KW" + weekNumber(it.weekStart) },
                selected = idx,
                onSelect = { selected = it },
                valueText = { i ->
                    val w = weekly[i]
                    val v = when (metric) {
                        Metric.SETS -> tr("${w.workingSets} Sätze", "${w.workingSets} sets")
                        Metric.TONNAGE -> unit.formatTonnage(w.tonnageKg) + tr(" Volumen", " Volume")
                        Metric.SESSIONS -> tr("${w.sessions} Trainings", "${w.sessions} workouts")
                    }
                    tr("KW ${weekNumber(w.weekStart)} (ab ${w.weekStart.localDate().format(LocalizedDate.dayMonth)}): $v", "Wk ${weekNumber(w.weekStart)} (from ${w.weekStart.localDate().format(LocalizedDate.dayMonth)}): $v")
                },
                description = tr("Säulendiagramm ${metric.label} pro Woche der letzten ${weekly.size} Wochen", "Bar chart ${metric.label} per week for the last ${weekly.size} weeks"),
            )
        }
    }
}

/** Wochenvergleich des Volumens: kg als Tonnen, lb ganzzahlig. */
private fun tonnageDelta(diffKg: Double, unit: WeightUnit): String = when (unit) {
    WeightUnit.KG -> delta(diffKg / 1000.0, " t")
    WeightUnit.LB -> delta(unit.fromKg(diffKg).roundToInt().toDouble(), " lb")
}

private fun delta(d: Double, unit: String): String = when {
    d > 0.0 -> "+" + NumberInput.formatWeight(d) + unit + tr(" zur Vorwoche", " vs. last week")
    d < 0.0 -> NumberInput.formatWeight(d) + unit + tr(" zur Vorwoche", " vs. last week")
    else -> tr("wie Vorwoche", "same as last week")
}

@Composable
private fun Stat(label: String, value: String, note: String?) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (note != null) Text(note.replace(tr(" zur Vorwoche", " vs. last week"), " ↔"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// Volumen

internal fun zoneColor(zone: VolumeZone): Color = when (zone) {
    VolumeZone.NONE -> Color.Unspecified
    VolumeZone.BELOW_MAINTENANCE -> Color(0xFFF2A600)
    VolumeZone.MAINTENANCE -> Color(0xFF9BD3B0)
    VolumeZone.PRODUCTIVE -> Color(0xFF2E9E5B)
    VolumeZone.HIGH -> Color(0xFF136B3A)
    VolumeZone.OVER -> Color(0xFFD64545)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VolumeTab(vm: ProgressViewModel) {
    val settings = LocalAppSettings.current
    val volume by vm.volume.collectAsState()
    val ago by vm.volumeWeeksAgo.collectAsState()
    if (volume.isEmpty()) return
    val week: WeekVolume = volume[volume.lastIndex - ago]
    val start = week.weekStart.localDate()
    val end = start.plusDays(6)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { vm.shiftVolumeWeek(1) }, enabled = ago < ProgressViewModel.WEEKS - 1) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Vorherige Woche", "Previous week"))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (ago == 0) tr("Diese Woche", "This week") else tr("KW ${weekNumber(week.weekStart)}", "Wk ${weekNumber(week.weekStart)}"), style = MaterialTheme.typography.titleMedium)
            Text("${start.format(LocalizedDate.dayMonth)}–${end.format(LocalizedDate.dayMonth)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { vm.shiftVolumeWeek(-1) }, enabled = ago > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Nächste Woche", "Next week"))
        }
    }

    if (week.muscles.isEmpty()) {
        EmptyHint(tr("In dieser Woche gibt es keine abgeschlossenen Arbeitssätze.", "There are no completed working sets this week."))
    }

    val zones = week.muscles.mapValues { (m, sets) -> settings.landmarks(m).zone(sets) }
    fun colorsFor(side: BodySide): Map<String, Color> =
        BodyMap.slugValues(side, week.muscles).mapNotNull { (slug, _) ->
            // Fläche zeigt die höchste Zone der zugeordneten Muskeln
            val z = BodyMap.slugs(side).getValue(slug).mapNotNull { zones[it] }.maxByOrNull { it.ordinal } ?: return@mapNotNull null
            zoneColor(z).takeIf { it != Color.Unspecified }?.let { slug to it }
        }.toMap()
    BodyMapView(
        data = vm.bodyMap,
        frontColors = colorsFor(BodySide.FRONT),
        backColors = colorsFor(BodySide.BACK),
        description = tr("Körperkarte: Wochenvolumen je Muskel. ", "Body map: weekly volume per muscle. ") + week.muscles.entries.sortedBy { it.key.ordinal }
            .joinToString { tr("${it.key.label} ${NumberInput.formatWeight(it.value)} Sätze, ${zones.getValue(it.key).label}", "${it.key.label} ${NumberInput.formatWeight(it.value)} sets, ${zones.getValue(it.key).label}") },
        modifier = Modifier.height(320.dp),
    )
    BodyMapCredit()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VolumeZone.entries.filter { it != VolumeZone.NONE }.forEach { z -> Legend(zoneColor(z), z.label) }
    }

    Text(tr("Nach Körperregion", "By body region"), style = MaterialTheme.typography.titleMedium)
    val regions = week.regions
    BodyRegion.entries.forEach { r ->
        val sets = regions[r] ?: 0.0
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(r.label)
            Text(NumberInput.formatWeight(sets) + tr(" Sätze", " sets"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Text(tr("Nach Muskel", "By muscle"), style = MaterialTheme.typography.titleMedium)
    Text(
        tr("Gewichtete Arbeitssätze: Hauptmuskel 1, Nebenmuskel ${NumberInput.formatWeight(settings.secondaryWeight).localDecimal()}. Aufwärmsätze zählen nicht. Die Bereiche sind grobe Richtwerte, in den Einstellungen änderbar.", "Weighted working sets: main muscle 1, secondary muscle ${NumberInput.formatWeight(settings.secondaryWeight).localDecimal()}. Warm-up sets do not count. The ranges are rough guidelines and can be changed in Settings."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Muscle.entries.forEach { m ->
        val sets = week.muscles[m] ?: 0.0
        VolumeRow(m, sets, settings.landmarks(m))
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun VolumeRow(m: Muscle, sets: Double, lm: VolumeLandmarks) {
    val zone = lm.zone(sets)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val tick = MaterialTheme.colorScheme.onSurfaceVariant
    val fill = zoneColor(zone).takeIf { it != Color.Unspecified } ?: track
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(m.label, style = MaterialTheme.typography.bodyMedium)
            Text(
                NumberInput.formatWeight(sets) + " · " + zone.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(10.dp).padding(top = 4.dp)) {
            val max = (lm.mrv * 1.25).coerceAtLeast(sets).coerceAtLeast(1.0).toFloat()
            drawRoundRect(track, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            val w = (sets.toFloat() / max * size.width).coerceAtMost(size.width)
            if (w > 0f) drawRoundRect(fill, size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            // Marken für MEV und MAV; MRV ist die rechte Kante des produktiven Bereichs plus Puffer
            listOf(lm.mev, lm.mav, lm.mrv).filter { it > 0 }.forEach { v ->
                val x = (v / max * size.width).toFloat()
                drawLine(tick, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1.dp.toPx())
            }
        }
    }
}

// Levels

internal fun levelColor(score: Double): Color {
    val low = Color(0xFFD6E4F7)
    val high = Color(0xFF0B3C86)
    return lerpColor(low, high, (score / 5.0).toFloat())
}

internal fun humanize(id: String) = id.replace('_', ' ')

private fun levelName(names: List<String>, level: Int) = if (level == 0) tr("Noch kein Level", "No level yet") else names[level - 1]

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelsTab(vm: ProgressViewModel) {
    val unit = LocalWeightUnit.current
    val levels by vm.levels.collectAsState()
    val res: LevelsResult = levels ?: return

    var weightText by remember(res.bodyWeightKg, unit) { mutableStateOf(unit.format(res.bodyWeightKg)) }
    val parsed = unit.parse(weightText)
    val invalid = weightText.isNotBlank() && (parsed == null || parsed < 30.0 || parsed > 300.0)

    BodyDataCard()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = weightText,
            onValueChange = { weightText = it; unit.parse(it)?.takeIf { w -> w in 30.0..300.0 }?.let(vm::setBodyWeight) },
            label = { Text(tr("Körpergewicht (${unit.symbol})", "Body weight (${unit.symbol})")) },
            isError = invalid,
            supportingText = if (invalid) ({ Text(tr("${unit.display(30.0)}–${unit.display(300.0)} ${unit.symbol}", "${unit.display(30.0)}–${unit.display(300.0)} ${unit.symbol}")) }) else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(170.dp),
        )
        Column {
            Text(tr("Referenz", "Reference"), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                de.gymtracker.ui.common.StickFilterChip(selected = res.sex == Sex.MALE, onClick = { vm.setSex(Sex.MALE) }, label = { Text(tr("Männer", "Men")) })
                de.gymtracker.ui.common.StickFilterChip(selected = res.sex == Sex.FEMALE, onClick = { vm.setSex(Sex.FEMALE) }, label = { Text(tr("Frauen", "Women")) })
            }
        }
    }

    var recoveryMode by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        de.gymtracker.ui.common.StickFilterChip(selected = !recoveryMode, onClick = { recoveryMode = false }, label = { Text("Level") })
        de.gymtracker.ui.common.StickFilterChip(selected = recoveryMode, onClick = { recoveryMode = true }, label = { Text(tr("Erholung", "Recovery")) })
    }
    if (recoveryMode) {
        RecoveryMap(vm)
        return
    }

    if (res.muscles.isEmpty()) {
        EmptyHint(tr("Noch keine Level: Sie entstehen aus abgeschlossenen Sätzen mit Gewicht bei Übungen aus der Übungsbibliothek (z. B. Bankdrücken, Kniebeuge, Kreuzheben).", "No levels yet: they come from completed sets with weight on exercises from the exercise library (e.g. bench press, squat, deadlift)."))
    }

    fun colorsFor(side: BodySide): Map<String, Color> =
        BodyMap.slugValues(side, res.muscles.mapValues { it.value.result.score }).mapValues { levelColor(it.value) }
    BodyMapView(
        data = vm.bodyMap,
        frontColors = colorsFor(BodySide.FRONT),
        backColors = colorsFor(BodySide.BACK),
        description = tr("Körperkarte: Stärke-Level je Muskel. ", "Body map: strength level per muscle. ") + res.muscles.entries.sortedBy { it.key.ordinal }
            .joinToString { "${it.key.label}: ${levelName(res.levelNames, it.value.result.level)}" },
        modifier = Modifier.height(320.dp),
    )
    BodyMapCredit()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Level 0", style = MaterialTheme.typography.labelSmall)
        Box(
            Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp).align(Alignment.CenterVertically)
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(levelColor(0.0), levelColor(5.0))), RoundedCornerShape(4.dp)),
        )
        Text(tr("Level ${res.levelNames.size}", "Level ${res.levelNames.size}"), style = MaterialTheme.typography.labelSmall)
    }

    res.muscles.entries.sortedByDescending { it.value.result.score }.forEach { (m, ml) ->
        val r = ml.result
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(m.label, style = MaterialTheme.typography.bodyMedium)
                Text(tr("${levelName(res.levelNames, r.level)} (Level ${r.level})", "${levelName(res.levelNames, r.level)} (Level ${r.level})"), style = MaterialTheme.typography.bodyMedium)
            }
            androidx.compose.material3.LinearProgressIndicator(progress = { r.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            Text(
                tr("${res.exerciseNames[ml.viaKey] ?: humanize(ml.viaKey)} · geschätztes 1RM ${unit.display(ml.e1rmKg)} ${unit.symbol}", "${res.exerciseNames[ml.viaKey] ?: humanize(ml.viaKey)} · estimated 1RM ${unit.display(ml.e1rmKg)} ${unit.symbol}") +
                    (r.nextKg?.let { tr(" · nächstes Level ab ${unit.display(it)} ${unit.symbol}", " · next level from ${unit.display(it)} ${unit.symbol}") } ?: tr(" · höchstes Level erreicht", " · highest level reached")) +
                    (if (r.unconfirmed) tr(" · höheres Level noch unbestätigt: Schwelle in einem zweiten Training erreichen", " · higher level not yet confirmed: reach the threshold in a second workout") else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Text(
        tr("Level sind eine grobe Einordnung: geschätztes 1RM (Epley, mit RIR) im Verhältnis zum Körpergewicht, nach einer eigenen, editierbaren Tabelle. ", "Levels are a rough classification: estimated 1RM (Epley, with RIR) relative to body weight, using our own editable table. ") +
            tr("Hantelübungen zählen je Hantel, Maschinen unterscheiden sich stark. Nebenmuskeln zählen mit 70 %, Sätze über 10 Wiederholungen zählen nicht, und ab Level 4 muss die Schwelle in zwei Trainings erreicht sein. Muskeln ohne passende Übung bleiben grau.", "Dumbbell exercises count per dumbbell, machines differ a lot. Secondary muscles count at 70 %, sets above 10 reps do not count, and from level 4 the threshold must be reached in two workouts. Muscles without a matching exercise stay gray."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// Erholung

internal fun recoveryColor(status: RecoveryStatus): Color = when (status) {
    RecoveryStatus.FATIGUED -> Color(0xFFD9534F)
    RecoveryStatus.RECOVERING -> Color(0xFFF0C04A)
    RecoveryStatus.RECOVERED -> Color(0xFF5CB176)
    RecoveryStatus.UNTRAINED -> Color(0xFFB4B8BE)
}

/** Körperkarte im Modus "Erholung": Ermüdung aus den Arbeitssätzen der letzten Tage, mit Legende. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecoveryMap(vm: ProgressViewModel) {
    val recovery by vm.recovery.collectAsState()
    // Eine Fläche zeigt den am stärksten ermüdeten zugeordneten Muskel.
    fun colorsFor(side: BodySide): Map<String, Color> =
        BodyMap.slugValues(side, recovery.mapValues { it.value.status.rank.toDouble() }).mapValues { (_, rank) ->
            recoveryColor(RecoveryStatus.entries.first { it.rank == rank.toInt() })
        }
    BodyMapView(
        data = vm.bodyMap,
        frontColors = colorsFor(BodySide.FRONT),
        backColors = colorsFor(BodySide.BACK),
        description = tr("Körperkarte: Erholung je Muskel. ", "Body map: recovery per muscle. ") + recovery.entries.sortedBy { it.key.ordinal }
            .joinToString { "${it.key.label}: ${it.value.status.label}" },
        modifier = Modifier.height(320.dp),
    )
    BodyMapCredit()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RecoveryStatus.entries.forEach { st ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(12.dp).background(recoveryColor(st), RoundedCornerShape(3.dp)))
                Text(st.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    val tired = recovery.entries
        .filter { it.value.status == RecoveryStatus.FATIGUED || it.value.status == RecoveryStatus.RECOVERING }
        .sortedByDescending { it.value.fatigue }
    if (tired.isEmpty()) {
        Text(
            if (recovery.values.all { it.status == RecoveryStatus.UNTRAINED }) tr("In den letzten 7 Tagen kein Training.", "No training in the last 7 days.")
            else tr("Alles erholt.", "All recovered."),
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        tired.forEach { (m, r) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(m.label, style = MaterialTheme.typography.bodyMedium)
                Text(tr("${r.status.label} · erholt in ca. ${r.hoursUntilRecovered} h", "${r.status.label} · recovered in about ${r.hoursUntilRecovered} h"), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Text(
        tr("Grobe Schätzung aus deinen Arbeitssätzen: Hauptmuskel zählt 1, Nebenmuskel anteilig (Einstellung \"Gewicht von Nebenmuskeln\", Standard 0,5). ", "Rough estimate from your working sets: main muscle counts 1, secondary muscle proportionally (setting \"Weight of secondary muscles\", default 0.5). ") +
            tr("Die Ermüdung baut sich über 48 h (kleine Muskeln) bis 72 h (große Muskeln) ab. Wie erholt du dich fühlst, zählt mehr.", "Fatigue fades over 48 h (small muscles) to 72 h (large muscles). How recovered you feel matters more."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// Übungen

private enum class ExMetric(val label: String) {
    E1RM(tr("Geschätztes 1RM", "Estimated 1RM")), TOP(tr("Höchstes Gewicht", "Highest weight")), VOLUME(tr("Volumen", "Volume"))
}

private fun ExercisePoint.value(m: ExMetric): Float? = when (m) {
    ExMetric.E1RM -> e1rmKg?.toFloat()
    ExMetric.TOP -> topWeightKg.toFloat()
    ExMetric.VOLUME -> volumeKg.toFloat()
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ExercisesTab(vm: ProgressViewModel) {
    val unit = LocalWeightUnit.current
    val colors = MaterialTheme.appColors
    val trained by vm.trained.collectAsState()
    val selectedId by vm.selectedExercise.collectAsState()
    val series by vm.series.collectAsState()
    var metric by remember { mutableStateOf(ExMetric.E1RM) }
    var selected by remember(selectedId, metric) { mutableIntStateOf(-1) }
    var pickExercise by remember { mutableStateOf(false) }
    var metricMenu by remember { mutableStateOf(false) }

    if (trained.isEmpty()) {
        EmptyHint(tr("Noch keine Übungen mit abgeschlossenen Sätzen.", "No exercises with completed sets yet."))
        return
    }
    val current = trained.firstOrNull { it.exerciseId == selectedId }
    // Filterzeile wie in der Übungsbibliothek: farbige Auswahl-Chips mit Menü.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f, fill = false)) {
            de.gymtracker.ui.exercises.CategoryChip(current?.name ?: tr("Übung", "Exercise"), active = true, color = colors.violet, onClick = { pickExercise = true })
        }
        Box {
            de.gymtracker.ui.exercises.CategoryChip(metric.label, active = true, color = colors.coral, onClick = { metricMenu = true })
            androidx.compose.material3.DropdownMenu(expanded = metricMenu, onDismissRequest = { metricMenu = false }) {
                ExMetric.entries.forEach { m ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(m.label) }, onClick = { metric = m; metricMenu = false })
                }
            }
        }
        de.gymtracker.ui.common.InfoButton(if (metric == ExMetric.VOLUME) de.gymtracker.core.glossary.GlossaryTerm.VOLUME else de.gymtracker.core.glossary.GlossaryTerm.E1RM)
    }

    val points = series.mapNotNull { p -> p.value(metric)?.let { p to it } }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(current?.name ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 2)
            current?.let {
                Text(
                    "${it.sessions} ${if (it.sessions == 1) tr("Training", "Workout") else tr("Trainings", "Workouts")} · ${tr("zuletzt", "last")} ${it.lastAt.formatDate()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (points.size < 2) {
                Text(
                    if (points.isEmpty()) tr("Für diese Auswertung gibt es noch keine Werte.", "There are no values for this analysis yet.")
                    else tr("Der Verlauf erscheint ab dem zweiten Training.", "The progress chart appears from the second workout."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val idx = if (selected in points.indices) selected else points.lastIndex
                LineChart(
                    values = points.map { it.second },
                    labels = points.map { it.first.time.localDate().format(LocalizedDate.dayMonth) },
                    selected = idx,
                    onSelect = { selected = it },
                    valueText = { i -> "${dateText(points[i].first.time)} · ${formatPoint(points[i].first, metric, unit)}" },
                    description = tr("Liniendiagramm ${metric.label} über ${points.size} Trainings", "Line chart ${metric.label} over ${points.size} workouts"),
                )
            }
        }
    }
    if (points.isNotEmpty()) {
        val first = points.first().second
        val last = points.last().second
        val best = points.maxOf { it.second }
        fun kg(v: Float) = unit.display(v.toDouble()) + " " + unit.symbol
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(tr("Aktuell", "Current"), kg(last), Modifier.weight(1f))
            StatCard(tr("Bestwert", "Best"), kg(best), Modifier.weight(1f))
            StatCard(
                tr("Veränderung", "Change"),
                if (points.size < 2) "–" else (if (last >= first) "+" else "") + kg(last - first),
                Modifier.weight(1f),
            )
        }
    }

    if (pickExercise) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { pickExercise = false }, sheetState = de.gymtracker.ui.common.rememberKeyboardAwareSheetState()) {
            var q by remember { mutableStateOf("") }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Übung wählen", "Choose exercise"), style = MaterialTheme.typography.titleLarge)
                androidx.compose.material3.OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    placeholder = { Text(tr("Übung suchen", "Search exercise")) }, modifier = Modifier.fillMaxWidth(),
                )
            }
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxWidth().navigationBarsPadding(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            ) {
                val shown = trained.filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) }
                items(shown.size) { i ->
                    val t = shown[i]
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.selectExercise(t.exerciseId); pickExercise = false }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${t.sessions} ${if (t.sessions == 1) tr("Training", "Workout") else tr("Trainings", "Workouts")} · ${tr("zuletzt", "last")} ${t.lastAt.formatDate()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (t.exerciseId == selectedId) Text("✓", color = colors.violet)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

private fun dateText(time: Instant) = time.formatDate()

private fun formatPoint(p: ExercisePoint, m: ExMetric, unit: WeightUnit): String =
    unit.display((p.value(m) ?: 0f).toDouble()) + " " + unit.symbol
