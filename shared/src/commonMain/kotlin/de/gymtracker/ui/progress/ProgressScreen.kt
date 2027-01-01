package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.workoutsText
import de.gymtracker.core.i18n.setsText
import de.gymtracker.core.i18n.groupedThousands
import de.gymtracker.core.i18n.trCount
import androidx.compose.ui.semantics.heading
import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.BodyMap
import de.gymtracker.core.stats.BodySide
import de.gymtracker.core.stats.RecoveryStatus
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.core.stats.VolumeZone
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.isoWeek
import de.gymtracker.core.time.plusDays
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat
import de.gymtracker.data.stats.WeekVolume
import de.gymtracker.ui.common.LocalAppSettings
import de.gymtracker.ui.common.LocalWeightUnit
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

private val TABS = listOf(tr("Übersicht", "Overview"), tr("Muskeln", "Muscles"), tr("Erholung", "Recovery"), tr("Rekorde", "Records"))
private fun Instant.localDate() = toLocalDateTime(TimeZone.currentSystemDefault()).date

@Composable
fun ProgressScreen(viewModel: ProgressViewModel = appViewModel(), onOpenBody: () -> Unit = {}, target: ProgressTarget? = null, onTargetOpened: () -> Unit = {}) {
    val secondaryWeight = LocalAppSettings.current.secondaryWeight
    // Läuft bei jedem Öffnen der Seite und wenn sich die Gewichtung der Nebenmuskeln ändert.
    LaunchedEffect(secondaryWeight) { viewModel.refresh() }
    // Tabs per Wischen wechseln (Pager) oder per Tippen auf den Reiter.
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { TABS.size })
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var metric by remember { mutableStateOf(Metric.SETS) }
    // Sprung von einer Dashboard-Kachel: einmal ausführen, danach gilt wieder, was man selbst wählt.
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        if (target == ProgressTarget.TONNAGE) metric = Metric.TONNAGE
        pager.scrollToPage(if (target == ProgressTarget.MUSCLES) 1 else 0)
        onTargetOpened()
    }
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
        Text(tr("Statistik", "Statistics"), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        de.gymtracker.ui.common.SegmentedRow(
            TABS,
            pager.currentPage,
            { scope.launch { pager.animateScrollToPage(it) } },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).aboveDock().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (page) {
                    0 -> OverviewTab(viewModel, metric) { metric = it }
                    1 -> VolumeTab(viewModel)
                    2 -> RecoveryTab(viewModel, onOpenBody)
                    else -> RecordsTab(viewModel)
                }
            }
        }
    }
}

// Übersicht

/** Ziel einer Dashboard-Kachel in der Auswertung: Sätze je Muskel oder der Tonnage-Verlauf. */
enum class ProgressTarget { MUSCLES, TONNAGE }

private enum class Metric(val label: String) { SETS(tr("Sätze", "Sets")), TONNAGE(tr("Volumen", "Volume")), SESSIONS(tr("Trainings", "Workouts")) }

private fun WeekSummary.value(m: Metric): Float = when (m) {
    Metric.SETS -> workingSets.toFloat()
    Metric.TONNAGE -> (tonnageKg / 1000.0).toFloat()
    Metric.SESSIONS -> sessions.toFloat()
}

private fun weekNumber(start: Instant): Int = start.localDate().isoWeek().second

@Composable
private fun OverviewTab(vm: ProgressViewModel, metric: Metric, onMetric: (Metric) -> Unit) {
    val unit = LocalWeightUnit.current
    val weekly by vm.weekly.collectAsState()
    val loaded by vm.loaded.collectAsState()
    var selected by remember { mutableIntStateOf(-1) }
    if (weekly.isEmpty() || weekly.all { it.sessions == 0 }) {
        if (loaded) EmptyHint(tr("Noch keine abgeschlossenen Trainings. Sobald du ein Training beendest, erscheint hier deine Übersicht.", "No completed workouts yet. As soon as you finish a workout, your overview appears here."))
        return
    }
    val current = weekly.last()
    val previous = weekly.getOrNull(weekly.lastIndex - 1)
    val streak = de.gymtracker.core.stats.Summaries.weekStreak(weekly)

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(tr("Trainings", "Workouts"), current.sessions.toString(), previous?.let { delta(current.sessions.toDouble() - it.sessions, "") }, Modifier.weight(1f))
        Stat(tr("Sätze", "Sets"), current.workingSets.toString(), previous?.let { delta(current.workingSets.toDouble() - it.workingSets, "") }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(tr("Volumen", "Volume"), unit.formatTonnage(current.tonnageKg), previous?.let { tonnageDelta(current.tonnageKg - it.tonnageKg, unit) }, Modifier.weight(1f))
        Stat(tr("Dauer", "Duration"), weekDuration(current.durationSeconds), null, Modifier.weight(1f))
    }
    AppCard(Modifier.fillMaxWidth()) {
        Text(
            if (streak > 0) tr("Serie: ", "Streak: ") + trCount(streak, "Woche mit Training", "Wochen in Folge mit Training", "week with training", "weeks in a row with training") else tr("Noch keine Wochenserie", "No weekly streak yet"),
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Letzte ${weekly.size} Wochen", "Last ${weekly.size} weeks"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                de.gymtracker.ui.common.InfoButton(if (metric == Metric.SETS) de.gymtracker.core.glossary.GlossaryTerm.WORKING_SET else de.gymtracker.core.glossary.GlossaryTerm.VOLUME)
            }
            de.gymtracker.ui.common.SegmentedRow(
                Metric.entries.map { it.label },
                metric.ordinal,
                { onMetric(Metric.entries[it]) },
                container = MaterialTheme.colorScheme.surfaceContainerLow,
            )
            val idx = if (selected in weekly.indices) selected else weekly.lastIndex
            BarChart(
                values = weekly.map { it.value(metric) },
                labels = weekly.map { tr("KW", "Wk") + weekNumber(it.weekStart) },
                selected = idx,
                onSelect = { selected = it },
                valueText = { i ->
                    val w = weekly[i]
                    val v = when (metric) {
                        Metric.SETS -> setsText(w.workingSets)
                        Metric.TONNAGE -> unit.formatTonnage(w.tonnageKg) + tr(" Volumen", " volume")
                        Metric.SESSIONS -> workoutsText(w.sessions)
                    }
                    tr("KW ${weekNumber(w.weekStart)} (ab ${w.weekStart.localDate().format(LocalizedDate.dayMonth)}): $v", "Wk ${weekNumber(w.weekStart)} (from ${w.weekStart.localDate().format(LocalizedDate.dayMonth)}): $v")
                },
                color = MaterialTheme.appColors.coral,
                description = tr("Säulendiagramm ${metric.label} pro Woche der letzten ${weekly.size} Wochen", "Bar chart ${metric.label} per week for the last ${weekly.size} weeks"),
            )
        }
    }
}

/** Wochenvergleich des Volumens: kg als Tonnen, lb ganzzahlig. */
private fun tonnageDelta(diffKg: Double, unit: WeightUnit): String = when (unit) {
    WeightUnit.KG -> delta(diffKg / 1000.0, " t")
    WeightUnit.LB -> unit.fromKg(diffKg).roundToInt().let { lb ->
        if (lb == 0) "=" else (if (lb > 0) "+" else "−") + kotlin.math.abs(lb).groupedThousands() + " lb"
    }
}

private fun delta(d: Double, unit: String): String = when {
    d > 0.0 -> "+" + NumberInput.formatWeight(d).localDecimal() + unit
    d < 0.0 -> "−" + NumberInput.formatWeight(-d).localDecimal() + unit
    else -> "="
}

/** Wochendauer kompakt: ab einer Stunde "2:01 h", darunter Minuten. */
private fun weekDuration(seconds: Long): String =
    if (seconds >= 3600) "${seconds / 3600}:${(seconds % 3600 / 60).toString().padStart(2, '0')} h" else "${seconds / 60} min"

/** Wert-Kachel; rechts oben die Änderung zur Vorwoche. */
@Composable
private fun Stat(label: String, value: String, note: String?, modifier: Modifier = Modifier) {
    val spoken = note?.let { tr("Änderung zur Vorwoche: ", "Change vs. last week: ") + it }
    AppCard(modifier) {
        // Die Änderung steht neben der Beschriftung, neben langen Werten wie "78.075 lb" ist kein Platz.
        RollingNumber(value, "progress-$label", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { contentDescription = spoken!! })
        }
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

    AppCard(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
    } }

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
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyMapView(
                data = vm.bodyMap,
                frontColors = colorsFor(BodySide.FRONT),
                backColors = colorsFor(BodySide.BACK),
                description = tr("Körperkarte: Wochenvolumen je Muskel. ", "Body map: weekly volume per muscle. ") + week.muscles.entries.sortedBy { it.key.ordinal }
                    .joinToString { tr("${it.key.label} ${NumberInput.formatWeight(it.value).localDecimal()} Sätze, ${zones.getValue(it.key).label}", "${it.key.label} ${NumberInput.formatWeight(it.value)} sets, ${zones.getValue(it.key).label}") },
                modifier = Modifier.height(320.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                VolumeZone.entries.filter { it != VolumeZone.NONE }.forEach { z -> Legend(zoneColor(z), z.label) }
            }
            BodyMapCredit()
        }
    }

    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Nach Körperregion", "By body region"), style = MaterialTheme.typography.titleMedium)
            val regions = week.regions
            val most = BodyRegion.entries.maxOf { regions[it] ?: 0.0 }.coerceAtLeast(1.0)
            BodyRegion.entries.forEach { r ->
                val sets = regions[r] ?: 0.0
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Box(Modifier.weight(1.6f)) {
                        if (sets > 0) Box(Modifier.fillMaxWidth((sets / most).toFloat()).height(6.dp).background(MaterialTheme.appColors.coral, RoundedCornerShape(3.dp)))
                    }
                    Text(
                        NumberInput.formatWeight(sets).localDecimal() + tr(" Sätze", " sets"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                NumberInput.formatWeight(sets).localDecimal() + " · " + zone.label,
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

// Erholung

@Composable
private fun RecoveryTab(vm: ProgressViewModel, onOpenBody: () -> Unit) {
    BodyDataCard(onOpenBody)
    RecoveryMap(vm)
}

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
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyMapView(
                data = vm.bodyMap,
                frontColors = colorsFor(BodySide.FRONT),
                backColors = colorsFor(BodySide.BACK),
                description = tr("Körperkarte: Erholung je Muskel. ", "Body map: recovery per muscle. ") + recovery.entries.sortedBy { it.key.ordinal }
                    .joinToString { "${it.key.label}: ${it.value.status.label}" },
                modifier = Modifier.height(320.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RecoveryStatus.entries.forEach { st -> Legend(recoveryColor(st), st.label) }
            }
            BodyMapCredit()
        }
    }
    val tired = recovery.entries
        .filter { it.value.status == RecoveryStatus.FATIGUED || it.value.status == RecoveryStatus.RECOVERING }
        .sortedByDescending { it.value.hoursUntilRecovered }
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tired.isEmpty()) {
                Text(
                    if (recovery.values.all { it.status == RecoveryStatus.UNTRAINED }) tr("In den letzten 7 Tagen kein Training.", "No training in the last 7 days.")
                    else tr("Alles erholt.", "All recovered."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                tired.forEach { (m, r) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(recoveryColor(r.status), RoundedCornerShape(5.dp)))
                        Text(m.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 10.dp))
                        // Farbe allein trägt nicht: der Status steht für Screenreader mit im Text.
                        val spoken = "${r.status.label}, "
                        val time = tr("erholt in ca. ${r.hoursUntilRecovered} h", "recovered in about ${r.hoursUntilRecovered} h")
                        Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { contentDescription = spoken + time })
                    }
                }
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
