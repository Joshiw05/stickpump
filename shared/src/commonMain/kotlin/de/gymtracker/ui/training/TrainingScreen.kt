package de.gymtracker.ui.training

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
import de.gymtracker.ui.common.OutlinedButton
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
    onOpenComposition: () -> Unit = {},
    onOpenSteps: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenHealth: () -> Unit = {},
    viewModel: TrainingViewModel = appViewModel(),
    dashboard: DashboardViewModel = appViewModel(),
) {
    val unit = LocalWeightUnit.current
    val signing = LocalAppGraph.current.signing
    val backupReminder = LocalAppGraph.current.backupReminder
    val running by viewModel.running.collectAsState()
    val history by viewModel.history.collectAsState()
    val nextDay by viewModel.nextDay.collectAsState()
    var chooseDay by remember { mutableStateOf(false) }
    var chooseGym by remember { mutableStateOf(false) }
    var showBackfill by remember { mutableStateOf(false) }
    val gyms by viewModel.gymList.collectAsState()
    val activeGym = gyms.firstOrNull { it.profile.isDefault }

    val zone = remember { TimeZone.currentSystemDefault() }
    val today = today(zone)
    val trained = remember(history) { DashboardStats.trainedDates(history.map { it.session.startedAt }, zone) }
    val bodyWeightKg by dashboard.bodyWeightKg.collectAsState()
    val weightTrend by dashboard.weightTrend.collectAsState()
    val stepsState by dashboard.stepsState.collectAsState()
    val platform = LocalAppGraph.current.platform
    val stepsLauncher = de.gymtracker.ui.settings.rememberHealthRequest { dashboard.refreshSteps() }
    LaunchedEffect(Unit) { dashboard.refreshSteps() }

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
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.training_running), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(Res.string.training_started_at, r.startedAt.formatTime()))
                        Button(onClick = onOpenWorkout, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(Res.string.training_resume))
                        }
                    }
                }
            } else {
                val next = nextDay
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (next != null) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val wd = next.weekdays[next.dayId]
                                // Heute schon ein Plantraining beendet? Dann steht oben "erledigt" mit den Eckdaten.
                                val doneToday = history.firstOrNull { h ->
                                    h.session.endedAt != null && h.session.programDayId in next.weekDays.map { it.first } &&
                                        h.session.startedAt.toLocalDateTime(zone).date == today
                                }
                                if (doneToday != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(androidx.compose.material.icons.Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text(tr("Heute erledigt: ${doneToday.session.name.ifBlank { tr("Training", "Workout") }}", "Done today: ${doneToday.session.name.ifBlank { "Workout" }}"), style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                tr("${doneToday.session.duration()?.inWholeMinutes ?: 0} Min. · ${doneToday.exerciseCount} Übungen · ${doneToday.workingSets} Arbeitssätze · ${unit.formatTonnage(doneToday.tonnageKg)}", "${doneToday.session.duration()?.inWholeMinutes ?: 0} min · ${doneToday.exerciseCount} exercises · ${doneToday.workingSets} working sets · ${unit.formatTonnage(doneToday.tonnageKg)}"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    androidx.compose.material3.HorizontalDivider()
                                }
                                Text(
                                    when {
                                        wd == null -> tr("Nächstes Training", "Next workout")
                                        doneToday != null -> tr("Als Nächstes · ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}", "Next · ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}")
                                        next.scheduledToday -> tr("Heute · ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}", "Today · ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}")
                                        else -> tr("Heute Ruhetag · nächstes am ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}", "Rest day today · next on ${de.gymtracker.core.program.WeekdaySchedule.longLabel(wd)}")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(next.dayName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    tr("${next.program.name} · Woche ${next.weekNumber}/${next.totalWeeks} · ${next.exerciseCount} Übungen", "${next.program.name} · Week ${next.weekNumber}/${next.totalWeeks} · ${next.exerciseCount} exercises"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { viewModel.startDay(next.dayId) { onOpenWorkout() } },
                                    enabled = next.exerciseCount > 0,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(tr("Training starten", "Start workout")) }
                                if (next.weekDays.size > 1) {
                                    TextButton(onClick = { chooseDay = true }) { Text(tr("Anderes Training wählen", "Choose another workout")) }
                                }
                            }
                        }
                    }
                    if (activeGym != null) {
                        TextButton(onClick = { if (gyms.size > 1) chooseGym = true }, enabled = gyms.size > 1) {
                            Text(tr("Gym: ${activeGym.profile.name}", "Gym: ${activeGym.profile.name}") + if (gyms.size > 1) tr(" (wechseln)", " (change)") else "")
                        }
                    }
                    OutlinedButton(onClick = { viewModel.start { onOpenWorkout() } }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (next != null) tr("Freies Training", "Free workout") else stringResource(Res.string.training_start))
                    }
                }
            }
        }
        item {
            val lastSets = DashboardStats.lastWorkoutSets(history.map { it.workingSets })
            DashboardSections(
                lastSets = lastSets,
                habitDays = DashboardStats.weekGrid(trained, today),
                daysThisWeek = DashboardStats.daysThisWeek(trained, today),
                bodyWeightText = unit.display(bodyWeightKg),
                weightUnit = unit.symbol,
                insightsTitle = stringResource(Res.string.dash_insights),
                workoutsTitle = stringResource(Res.string.dash_workouts),
                workoutsSubtitle = stringResource(Res.string.dash_last_workouts),
                setsValue = lastSets.lastOrNull()?.toString() ?: "–",
                setsUnit = stringResource(Res.string.dash_sets_unit),
                weightTitle = stringResource(Res.string.dash_weight_trend),
                weightSubtitle = stringResource(Res.string.dash_body_weight),
                habitsTitle = stringResource(Res.string.dash_habits),
                habitsSubtitle = stringResource(Res.string.dash_last_30_days),
                thisWeekText = stringResource(Res.string.dash_this_week, DashboardStats.daysThisWeek(trained, today)),
                onOpenCalendar = onOpenCalendar,
                onOpenBody = onOpenBody,
                weightTrend = weightTrend,
            )
        }
        item { de.gymtracker.ui.body.BodyCompositionCard(onOpen = onOpenComposition) }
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
    val next = nextDay
    if (chooseDay && next != null) {
        AlertDialog(
            onDismissRequest = { chooseDay = false },
            title = { Text(tr("Training wählen", "Choose workout")) },
            text = {
                Column {
                    next.weekDays.forEach { (id, name) ->
                        val wd = next.weekdays[id]?.let { de.gymtracker.core.program.WeekdaySchedule.shortLabel(it) + " · " } ?: ""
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
