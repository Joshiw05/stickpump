package de.gymtracker.ui.training

import de.gymtracker.core.i18n.workingSetsText
import de.gymtracker.core.i18n.exercisesText
import de.gymtracker.ui.common.zoomContainer
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.CheckCircle
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.AppCard
import de.gymtracker.data.repo.NextDay
import de.gymtracker.core.stats.SessionStat
import de.gymtracker.core.stats.Summaries
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.stats.DashboardStats
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.workout.TimeFormat
import de.gymtracker.ui.common.LocalWeightUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.settings.BackupReminderCard
import de.gymtracker.ui.settings.SigningCard
import kotlinx.datetime.toLocalDateTime

@Composable
fun TrainingScreen(
    onOpenWorkout: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onBackfilled: (Long) -> Unit,
    onOpenCalendar: () -> Unit = {},
    onOpenBody: () -> Unit = {},
    onOpenProgress: (de.gymtracker.ui.progress.ProgressTarget) -> Unit = {},
    onOpenSteps: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenHealth: () -> Unit = {},
    viewModel: TrainingViewModel = appViewModel(),
    dashboard: DashboardViewModel = appViewModel(),
    body: de.gymtracker.ui.body.BodyCompositionViewModel = appViewModel(),
) {
    val unit = LocalWeightUnit.current
    val signing = LocalAppGraph.current.signing
    val backupReminder = LocalAppGraph.current.backupReminder
    val running by viewModel.running.collectAsState()
    val history by viewModel.history.collectAsState()
    val startInfo by viewModel.startInfo.collectAsState()
    val starting by viewModel.starting.collectAsState()
    var chooseDay by remember { mutableStateOf(false) }
    var chooseGym by remember { mutableStateOf(false) }
    var showBackfill by remember { mutableStateOf(false) }
    val gyms by viewModel.gymList.collectAsState()

    val zone = remember { TimeZone.currentSystemDefault() }
    val today = today(zone)
    val trained = remember(history) { DashboardStats.trainedDates(history.map { it.session.startedAt }, zone) }
    val bodyWeightKg by dashboard.bodyWeightKg.collectAsState()
    val weightTrend by dashboard.weightTrend.collectAsState()
    val stepsState by dashboard.stepsState.collectAsState()
    val platform = LocalAppGraph.current.platform
    val stepsLauncher = de.gymtracker.ui.settings.rememberHealthRequest { dashboard.refreshSteps() }
    LaunchedEffect(Unit) { dashboard.refreshSteps() }
    val composition by body.state.collectAsState()
    val weekMuscles by dashboard.weekMuscles.collectAsState()
    LaunchedEffect(history) { dashboard.refreshWeek() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = dockPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.dash_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                de.gymtracker.ui.nutrition.PartSwitchButton(de.gymtracker.ui.nutrition.AppPart.NUTRITION)
            }
        }
        signing?.let { item { SigningCard(it) } }
        if (history.isNotEmpty()) backupReminder?.let { item { BackupReminderCard(it, history.size) } }
        // Während eines Trainings nicht anbieten: Das Neuladen würde den Bildschirm wechseln.
        if (running == null) platform.appUpdate?.let { item { de.gymtracker.ui.settings.UpdateReadyCard(it) } }
        if (running == null) platform.appInstall?.let { item { de.gymtracker.ui.settings.InstallHintCard(it) } }
        if (running == null) item { de.gymtracker.ui.settings.HealthShortcutHintCard(onOpenHealth) }
        item { de.gymtracker.ui.settings.SupportHintCard(history.size, running != null, onOpenSupport) }
        item {
            val r = running
            if (r != null) {
                Card(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenWorkout),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.training_running), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(Res.string.training_started_at, r.startedAt.formatTime()))
                            Button(onClick = onOpenWorkout, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(Res.string.training_resume))
                            }
                        }
                    }
                }
            } else startInfo.let { info ->
                // Platz freihalten, bis der Plan geladen ist: Sonst rutscht der Startknopf unter dem Finger weg.
                if (info == null) AppCard(Modifier.fillMaxWidth()) { androidx.compose.foundation.layout.Spacer(Modifier.height(168.dp)) } else StartCard(
                    next = info.next,
                    starting = starting,
                    history = history,
                    zone = zone,
                    gymName = info.gymName,
                    onChooseGym = { chooseGym = true }.takeIf { gyms.size > 1 },
                    onStartDay = { viewModel.startDay(it) { onOpenWorkout() } },
                    onChooseDay = { chooseDay = true },
                    onStartFree = { viewModel.start { onOpenWorkout() } },
                )
            }
        }
        item {
            val now = Clock.System.now()
            val weekly = remember(history) {
                Summaries.weekly(history.map { SessionStat(it.session.startedAt, 0L, it.workingSets, it.tonnageKg) }, now, zone, 8)
            }
            OverviewTiles(
                habitDays = DashboardStats.weekGrid(trained, today),
                daysThisWeek = DashboardStats.daysThisWeek(trained, today),
                bodyWeightText = unit.display(bodyWeightKg),
                weightUnit = unit.symbol,
                bodyFatPercent = composition.latest?.bodyFatPercent,
                weightTrend = weightTrend,
                bodyMap = dashboard.bodyMap,
                weekMuscles = weekMuscles,
                weekSets = weekly.last().workingSets,
                weeklyTonnage = weekly.map { it.tonnageKg },
                tonnageText = unit.formatTonnage(weekly.last().tonnageKg),
                onOpenCalendar = onOpenCalendar,
                onOpenBody = onOpenBody,
                onOpenProgress = onOpenProgress,
            )
        }
        item {
            StepsCard(
                state = stepsState, today = today, service = platform.healthService,
                onAllow = { dashboard.stepsPermission?.let { stepsLauncher(setOf(it)) } },
                onOpen = onOpenSteps, modifier = Modifier.zoomContainer(ZOOM_STEPS),
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.training_history), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { showBackfill = true }) { Text(stringResource(Res.string.session_backfill)) }
            }
        }
        item {
            // Verlauf als kleine Kachel; die Trainings selbst stehen auf der Verlaufsseite, nach Kalenderwoche gegliedert.
            HistoryTile(history, onClick = onOpenHistory)
        }
    }
    if (showBackfill) {
        BackfillDialog(
            viewModel = viewModel,
            onDismiss = { showBackfill = false },
            onCreated = { showBackfill = false; onBackfilled(it) },
        )
    }
    if (chooseGym) {
        AlertDialog(
            onDismissRequest = { chooseGym = false },
            title = { Text(tr("Gym wählen", "Choose gym")) },
            text = {
                Column {
                    gyms.forEach { g ->
                        TextButton(onClick = { chooseGym = false; viewModel.selectGym(g.profile.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(g.profile.name + if (g.profile.isDefault) " ✓" else "")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseGym = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
    val next = startInfo?.next
    if (chooseDay && next != null) {
        AlertDialog(
            onDismissRequest = { chooseDay = false },
            title = { Text(tr("Training wählen", "Choose workout")) },
            text = {
                Column {
                    next.weekDays.forEach { (id, name) ->
                        val wd = next.weekdays[id]?.let { de.gymtracker.core.program.WeekdaySchedule.shortLabels(it) + " · " } ?: ""
                        val mark = if (id == next.dayId) tr(" (vorgeschlagen)", " (suggested)") else ""
                        TextButton(onClick = { chooseDay = false; viewModel.startDay(id) { onOpenWorkout() } }, modifier = Modifier.fillMaxWidth()) { Text(wd + name + mark) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseDay = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

/** Kompakte Karte oben: das nächste Plantraining, sonst nur der freie Start. */
@Composable
private fun StartCard(
    next: NextDay?,
    starting: Boolean,
    history: List<HistoryItem>,
    zone: TimeZone,
    gymName: String?,
    onChooseGym: (() -> Unit)?,
    onStartDay: (Long) -> Unit,
    onChooseDay: () -> Unit,
    onStartFree: () -> Unit,
) {
    val unit = LocalWeightUnit.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gym = gymName?.let { it + if (onChooseGym != null) " ▾" else "" }
    val gymModifier = onChooseGym?.let { Modifier.clickable(onClickLabel = tr("Gym wechseln", "Change gym"), onClick = it).padding(vertical = 4.dp) } ?: Modifier
    AppCard(Modifier.fillMaxWidth()) {
        if (next != null) {
            val today = today(zone)
            val wd = next.scheduledOn
            // Heute schon ein Plantraining beendet? Dann steht oben "erledigt" mit den Eckdaten.
            val done = history.firstOrNull { h ->
                h.session.endedAt != null && h.session.programDayId in next.weekDays.map { it.first } &&
                    h.session.startedAt.toLocalDateTime(zone).date == today
            }
            if (done != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(tr("Heute erledigt: ${done.session.name.ifBlank { "Training" }}", "Done today: ${done.session.name.ifBlank { "Workout" }}"), style = MaterialTheme.typography.titleMedium)
                        val minutes = done.session.duration()?.inWholeMinutes ?: 0
                        Text(
                            tr("$minutes Min.", "$minutes min") + " · ${exercisesText(done.exerciseCount)} · ${workingSetsText(done.workingSets)} · ${unit.formatTonnage(done.tonnageKg)}",
                            style = MaterialTheme.typography.bodySmall, color = muted,
                        )
                    }
                }
                androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 8.dp))
            }
            val day = wd?.let { WeekdaySchedule.longLabel(it) }
            Text(
                when {
                    day == null -> tr("Nächstes Training", "Next workout")
                    done != null -> tr("Als Nächstes · $day", "Next · $day")
                    next.scheduledToday -> tr("Heute · $day", "Today · $day")
                    else -> tr("Heute Ruhetag · nächstes am $day", "Rest day today · next on $day")
                },
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
            Text(next.dayName, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(
                    next.program.name,
                    tr("Woche ${next.weekNumber}/${next.totalWeeks}", "Week ${next.weekNumber}/${next.totalWeeks}"),
                    exercisesText(next.exerciseCount),
                    gym,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = muted, modifier = gymModifier,
            )
            Button(onClick = { onStartDay(next.dayId) }, enabled = next.exerciseCount > 0 && !starting, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(if (starting) tr("Wird gestartet …", "Starting …") else tr("Training starten", "Start workout"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (next.weekDays.size > 1) TextButton(onClick = onChooseDay) { Text(tr("Anderes Training", "Other workout")) }
                TextButton(onClick = onStartFree) { Text(tr("Freies Training", "Free workout")) }
            }
        } else {
            if (gym != null) Text(gym, style = MaterialTheme.typography.bodySmall, color = muted, modifier = gymModifier)
            Button(onClick = onStartFree, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(Res.string.training_start)) }
        }
    }
}

@Composable
private fun BackfillDialog(viewModel: TrainingViewModel, onDismiss: () -> Unit, onCreated: (Long) -> Unit) {
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf((Clock.System.now() - 1.hours).toLocal().let { LocalDateTime(it.date, LocalTime(it.hour, it.minute)) }) }
    var minutes by remember { mutableStateOf("60") }
    var error by remember { mutableStateOf<String?>(null) }
    val duration = minutes.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.session_backfill_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(Res.string.session_name)) }, modifier = Modifier.fillMaxWidth(),
                )
                DateTimeFields(start, onChange = { start = it; error = null })
                OutlinedTextField(
                    value = minutes, onValueChange = { minutes = it.filter(Char::isDigit); error = null }, singleLine = true,
                    label = { Text(stringResource(Res.string.session_duration_min)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = duration != null && duration > 0,
                onClick = { viewModel.backfill(name, start.toInstant(), duration!!) { id, msg -> if (id != null) onCreated(id) else error = msg } },
            ) { Text(stringResource(Res.string.session_edit_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
