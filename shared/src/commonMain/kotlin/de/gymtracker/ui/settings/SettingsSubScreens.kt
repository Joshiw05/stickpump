package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberOpenFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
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
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.StartArea

/** Unterseite der Einstellungen: Leiste mit Zurück-Pfeil, scrollbarer Inhalt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            content()
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 16.dp))
        }
    }
}

/** Start der App und Gewichtseinheit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneralSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    SettingsPage(tr("Allgemein und Einheit", "General and unit"), onBack) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Beim Öffnen zeigen", "Show when opening"), style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StartArea.entries.forEach { a ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.startArea == a, onClick = { viewModel.setStartArea(a) }, label = { Text(a.label) })
                }
            }
            Text(
                tr("Läuft gerade ein Training, öffnet die App immer das Workout.", "If a workout is running, the app always opens the workout."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionTitle(tr("Sprache / Language", "Sprache / Language"))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageChoice()
            Text(
                "Gilt für die ganze App. Beim Wechsel startet Stickpump neu. / Applies to the whole app. Stickpump restarts when you switch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionTitle(tr("Einheit", "Unit"))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.unit == u, onClick = { viewModel.setUnit(u) }, label = { Text(u.symbol) })
                }
            }
            Text(
                tr("Gespeichert wird immer in kg, die Einheit ändert nur Anzeige und Eingabe. ", "Data is always stored in kg; the unit only changes display and input. ") +
                    tr("Gym-Profile (Stange, Scheiben, Hanteln, Stapel) werden dann ebenfalls in lb angezeigt; ", "Gym profiles (bar, plates, dumbbells, stacks) are then also shown in lb; ") +
                    tr("gerundet wird auf halbe Pfund. Bei lb am besten die Gym-Profile einmal in lb neu eingeben.", "values are rounded to half pounds. With lb it is best to re-enter the gym profiles in lb once."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

    }
}

/** RIR-Anzeige und Pausentimer. */
@Composable
fun TrainingSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    SettingsPage(tr("Training und Timer", "Workout and timer"), onBack) {
        SectionTitle(tr("Anzeige im Training", "Display during workouts"))
        ListItem(
            headlineContent = { Text(tr("RIR anzeigen", "Show RIR")) },
            supportingContent = { Text(tr("Wiederholungen in Reserve im Training und in Plänen", "Reps in reserve in workouts and plans")) },
            trailingContent = { de.gymtracker.ui.common.StickSwitch(checked = settings.showRir, onCheckedChange = viewModel::setShowRir) },
        )
        ListItem(
            headlineContent = { Text(tr("Pausenzeiten in Plänen anzeigen", "Show rest times in plans")) },
            trailingContent = { de.gymtracker.ui.common.StickSwitch(checked = settings.showRestTimes, onCheckedChange = viewModel::setShowRestTimes) },
        )


        SectionTitle(tr("Pausentimer", "Rest timer"))
        Text(
            tr("Pausen sind in jedem Training zuerst aus. Einschalten über den Timer oben im Training.", "Rests are off at the start of every workout. Switch them on with the timer at the top of the workout."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Stepper(
            label = tr("Standardpause", "Default rest"),
            value = formatSeconds(settings.restSeconds),
            onMinus = { viewModel.setRestSeconds(settings.restSeconds - REST_STEP) },
            onPlus = { viewModel.setRestSeconds(settings.restSeconds + REST_STEP) },
            minusEnabled = settings.restSeconds > AppSettings.REST_RANGE.first,
            plusEnabled = settings.restSeconds < AppSettings.REST_RANGE.last,
        )
        Stepper(
            label = tr("Pause nach Aufwärmsätzen", "Rest after warm-up sets"),
            value = formatSeconds(settings.warmupRestSeconds),
            onMinus = { viewModel.setWarmupRestSeconds(settings.warmupRestSeconds - REST_STEP) },
            onPlus = { viewModel.setWarmupRestSeconds(settings.warmupRestSeconds + REST_STEP) },
            minusEnabled = settings.warmupRestSeconds > AppSettings.REST_RANGE.first,
            plusEnabled = settings.warmupRestSeconds < AppSettings.REST_RANGE.last,
        )

    }
}

/** Gewichtung der Nebenmuskeln und Richtwerte. */
@Composable
fun VolumeSettingsScreen(onBack: () -> Unit, onOpenLandmarks: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    SettingsPage(tr("Volumen", "Volume"), onBack) {
        Stepper(
            label = tr("Gewicht von Nebenmuskeln", "Weight of secondary muscles"),
            value = NumberInput.formatWeight(settings.secondaryWeight).localDecimal(),
            onMinus = { viewModel.setSecondaryWeight(settings.secondaryWeight - SECONDARY_STEP) },
            onPlus = { viewModel.setSecondaryWeight(settings.secondaryWeight + SECONDARY_STEP) },
            minusEnabled = settings.secondaryWeight > AppSettings.SECONDARY_RANGE.start,
            plusEnabled = settings.secondaryWeight < AppSettings.SECONDARY_RANGE.endInclusive,
        )
        Text(
            tr("Ein Satz zählt für den Hauptmuskel 1, für Nebenmuskeln mit diesem Faktor. Gilt rückwirkend für die Auswertung.", "A set counts 1 for the main muscle and with this factor for secondary muscles. Applies retroactively to the analysis."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ListItem(
            headlineContent = { Text(tr("Volumen-Richtwerte", "Volume guidelines")) },
            supportingContent = {
                Text(
                    if (settings.landmarkOverrides.isEmpty()) tr("MV, MEV, MAV, MRV je Muskel (Standardwerte)", "MV, MEV, MAV, MRV per muscle (defaults)")
                    else tr("${settings.landmarkOverrides.size} Muskeln angepasst", "${settings.landmarkOverrides.size} muscles customized"),
                )
            },
            modifier = Modifier.clickable(onClick = onOpenLandmarks),
        )

    }
}

/** Manuelle Sicherung, CSV und automatische Sicherung. */
@Composable
fun DataSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val backup by viewModel.backupState.collectAsState()
    val platform = LocalAppGraph.current.platform
    var confirmRestore by remember { mutableStateOf(false) }
    val createBackup = rememberSaveFile("application/zip", viewModel::export)
    val pickBackup = rememberOpenFile(listOf("*/*"), viewModel::restore)
    val createCsv = rememberSaveFile("text/csv", viewModel::exportCsv)
    val pickCsv = rememberOpenFile(listOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*"), viewModel::importCsv)
    var showCsvInfo by remember { mutableStateOf(false) }

    SettingsPage(tr("Daten und Sicherung", "Data and backup"), onBack) {
        SectionTitle(tr("Manuelle Sicherung", "Manual backup"))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("Die Sicherung enthält alle Trainings, Pläne, eigene Übungen, Gym-Profile und Einstellungen in einer ZIP-Datei. ", "The backup contains all workouts, plans, custom exercises, gym profiles and settings in one ZIP file. ") +
                    tr("Verlinkte eigene Bilder und Videos sind nicht enthalten.", "Linked custom images and videos are not included."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { createBackup("Stickpump-Sicherung-${today()}.zip") },
                ) { Text(tr("Sicherung erstellen", "Create backup")) }
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { confirmRestore = true },
                ) { Text(tr("Wiederherstellen", "Restore")) }
            }
            if (backup is BackupUi.Working) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(tr("Wird verarbeitet …", "Working …"), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                tr("CSV: der ganze Verlauf als Tabelle (ein Satz pro Zeile, Gewicht in kg). Importieren kannst du Exporte aus Strong und Hevy.", "CSV: the whole history as a table (one set per row, weight in kg). You can import exports from Strong and Hevy."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { createCsv("Stickpump-Verlauf-${today()}.csv") },
                ) { Text(tr("Als CSV exportieren", "Export as CSV")) }
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { showCsvInfo = true },
                ) { Text(tr("CSV importieren", "Import CSV")) }
            }
        }

        val reminder = LocalAppGraph.current.backupReminder
        if (reminder != null) {
            SectionTitle(tr("Erinnerung an die Sicherung", "Backup reminder"))
            BackupReminderSection(reminder)
        } else {
            SectionTitle(tr("Automatische Sicherung", "Automatic backup"))
            AutoBackupSection()
        }

        if (platform.hasHealth) {
            SectionTitle(platform.healthService)
            HealthSection()
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(tr("Daten wiederherstellen?", "Restore data?")) },
            text = {
                Text(
                    tr(
                        "Alle aktuellen Daten werden durch die Sicherung ersetzt. Der jetzige Stand wird vorher als before-restore.zip im App-Speicher abgelegt. Danach startet die App neu.",
                        "All current data is replaced by the backup. The current state is first saved as before-restore.zip in the app storage. The app then restarts.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmRestore = false; pickBackup() }) { Text(tr("Datei auswählen", "Choose file")) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }

    if (showCsvInfo) {
        AlertDialog(
            onDismissRequest = { showCsvInfo = false },
            title = { Text(tr("Verlauf aus Strong oder Hevy", "History from Strong or Hevy")) },
            text = {
                Text(
                    tr("Exportiere in Strong (Einstellungen > Daten exportieren) oder Hevy (Profil > Einstellungen > Daten exportieren) ", "Export your workouts as CSV in Strong (Settings > Export data) or Hevy (Profile > Settings > Export data) ") +
                        tr("deine Trainings als CSV und wähle die Datei hier aus. Übungen werden über den deutschen oder englischen Namen ", "and choose the file here. Exercises are matched by their German or English name, ") +
                        tr("zugeordnet, unbekannte als eigene Übungen angelegt. RPE wird in RIR umgerechnet (RIR = 10 − RPE). ", "unknown ones are created as custom exercises. RPE is converted to RIR (RIR = 10 − RPE). ") +
                        tr("Schon importierte Trainings werden übersprungen.", "Workouts already imported are skipped."),
                )
            },
            confirmButton = {
                TextButton(onClick = { showCsvInfo = false; pickCsv() }) {
                    Text(tr("Datei auswählen", "Choose file"))
                }
            },
            dismissButton = { TextButton(onClick = { showCsvInfo = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }

    when (val b = backup) {
        is BackupUi.Done -> MessageDialog(b.title, b.message, viewModel::dismissBackupMessage)
        is BackupUi.Failed -> MessageDialog(tr("Hat nicht geklappt", "That did not work"), b.message, viewModel::dismissBackupMessage)
        is BackupUi.Restored -> AlertDialog(
            onDismissRequest = viewModel::restartApp,
            title = { Text(tr("Wiederhergestellt", "Restored")) },
            text = { Text(b.message) },
            confirmButton = { TextButton(onClick = viewModel::restartApp) { Text(tr("Neu starten", "Restart")) } },
        )
        else -> Unit
    }
}

/** Health Connect oder Apple Health. */
@Composable
fun HealthSettingsScreen(onBack: () -> Unit) {
    val platform = LocalAppGraph.current.platform
    SettingsPage(platform.healthService, onBack) {
        HealthSection()
    }
}
