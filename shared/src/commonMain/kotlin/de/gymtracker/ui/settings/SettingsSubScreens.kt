package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.trCount
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberOpenFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Remove
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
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
import de.gymtracker.ui.common.AppCard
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
internal fun SettingsPage(title: String, onBack: () -> Unit, snackbarHost: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).aboveDock().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

/** Karte einer Einstellungsseite: Titel, optional eine kurze Zeile, darunter der Inhalt mit gleichmäßigem Abstand. */
@Composable
internal fun SettingsCard(title: String, description: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    AppCard(modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Start der App, Sprache und Gewichtseinheit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneralSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    SettingsPage(tr("Allgemein und Einheit", "General and unit"), onBack) {
        SettingsCard(
            tr("Beim Öffnen zeigen", "Show when opening"),
            tr("Läuft gerade ein Training, öffnet die App immer das Workout.", "If a workout is running, the app always opens the workout."),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StartArea.entries.forEach { a ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.startArea == a, onClick = { viewModel.setStartArea(a) }, label = { Text(a.label) })
                }
            }
        }
        SettingsCard(
            "Sprache / Language",
            "Gilt für die ganze App, Stickpump startet beim Wechsel neu. / Applies to the whole app, Stickpump restarts when you switch.",
        ) { LanguageChoice() }
        SettingsCard(
            tr("Einheit", "Unit"),
            tr("Gespeichert wird immer in kg, die Einheit ändert nur Anzeige und Eingabe.", "Data is always stored in kg; the unit only changes display and input."),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.unit == u, onClick = { viewModel.setUnit(u) }, label = { Text(u.symbol) })
                }
            }
            Text(
                tr("Bei lb zeigen auch die Gym-Profile Pfund (gerundet auf halbe Pfund). Am besten gibst du sie einmal in lb neu ein.", "With lb the gym profiles also show pounds (rounded to half pounds). It is best to re-enter them in lb once."),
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
        SettingsCard(tr("Anzeige im Training", "Display during workouts")) {
            SwitchRow(
                tr("RIR anzeigen", "Show RIR"),
                tr("Wiederholungen in Reserve im Training und in Plänen", "Reps in reserve in workouts and plans"),
                settings.showRir, viewModel::setShowRir,
            )
            SwitchRow(tr("Pausenzeiten in Plänen anzeigen", "Show rest times in plans"), null, settings.showRestTimes, viewModel::setShowRestTimes)
            SwitchRow(tr("Nach der Spindnummer fragen", "Ask for the locker number"), tr("Einmal beim Start eines Trainings", "Once when starting a workout"), settings.askLocker, viewModel::setAskLocker)
        }
        SettingsCard(
            tr("Pausentimer", "Rest timer"),
            tr("Pausen sind in jedem Training zuerst aus. Einschalten über den Timer oben im Training.", "Rests are off at the start of every workout. Switch them on with the timer at the top of the workout."),
        ) {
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
}

/** Gewichtung der Nebenmuskeln und Richtwerte. */
@Composable
fun VolumeSettingsScreen(onBack: () -> Unit, onOpenLandmarks: () -> Unit, viewModel: SettingsViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsState()
    SettingsPage(tr("Volumen", "Volume"), onBack) {
        SettingsCard(
            tr("Nebenmuskeln", "Secondary muscles"),
            tr("Ein Satz zählt für den Hauptmuskel 1, für Nebenmuskeln mit diesem Faktor. Gilt rückwirkend für die Auswertung.", "A set counts 1 for the main muscle and with this factor for secondary muscles. Applies retroactively to the analysis."),
        ) {
            Stepper(
                label = tr("Faktor", "Factor"),
                value = NumberInput.formatWeight(settings.secondaryWeight).localDecimal(),
                onMinus = { viewModel.setSecondaryWeight(settings.secondaryWeight - SECONDARY_STEP) },
                onPlus = { viewModel.setSecondaryWeight(settings.secondaryWeight + SECONDARY_STEP) },
                minusEnabled = settings.secondaryWeight > AppSettings.SECONDARY_RANGE.start,
                plusEnabled = settings.secondaryWeight < AppSettings.SECONDARY_RANGE.endInclusive,
            )
        }
        SettingsEntry(
            Icons.Filled.BarChart,
            tr("Volumen-Richtwerte", "Volume guidelines"),
            if (settings.landmarkOverrides.isEmpty()) tr("MV, MEV, MAV, MRV je Muskel (Standardwerte)", "MV, MEV, MAV, MRV per muscle (defaults)")
            else trCount(settings.landmarkOverrides.size, "Muskel angepasst", "Muskeln angepasst", "muscle customized", "muscles customized"),
            onOpenLandmarks,
        )
    }
}

/** Zeile mit Titel, optionaler Erklärung und Schalter. */
@Composable
internal fun SwitchRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        de.gymtracker.ui.common.StickSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** Manuelle Sicherung, CSV und automatische Sicherung. */
@OptIn(ExperimentalLayoutApi::class)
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
        val working = backup is BackupUi.Working
        SettingsCard(
            tr("Sicherung", "Backup"),
            tr("Alles in einer ZIP-Datei: Trainings, Pläne, Übungen mit eigenen Videos, Gym-Profile, Einstellungen. Links auf Videos im Netz sind nur Links.", "Everything in one ZIP file: workouts, plans, exercises with your own videos, gym profiles, settings. Links to videos on the web stay links."),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !working, onClick = { createBackup("Stickpump-Sicherung-${today()}.zip") }) { Text(tr("Sicherung erstellen", "Create backup")) }
                OutlinedButton(enabled = !working, onClick = { confirmRestore = true }) { Text(tr("Wiederherstellen", "Restore")) }
            }
            if (working) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(tr("Wird verarbeitet …", "Working …"), style = MaterialTheme.typography.bodyMedium)
            }
        }
        StorageStatusCard(working) { createBackup("Stickpump-Sicherung-${today()}.zip") }
        SettingsCard(
            tr("Verlauf als CSV", "History as CSV"),
            tr("Ein Satz pro Zeile, Gewicht in kg. Import aus Strong und Hevy.", "One set per row, weight in kg. Import from Strong and Hevy."),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !working, onClick = { createCsv("Stickpump-Verlauf-${today()}.csv") }) { Text(tr("Exportieren", "Export")) }
                OutlinedButton(enabled = !working, onClick = { showCsvInfo = true }) { Text(tr("Importieren", "Import")) }
            }
        }
        val reminder = LocalAppGraph.current.backupReminder
        if (reminder != null) {
            SettingsCard(tr("Erinnerung an die Sicherung", "Backup reminder")) { BackupReminderSection(reminder) }
        } else {
            SettingsCard(tr("Automatische Sicherung", "Automatic backup")) { AutoBackupSection() }
        }
        if (platform.hasHealth) {
            SettingsCard(platform.healthService) { HealthSection() }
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
        if (platform.hasHealthShortcut) HealthShortcutCards() else SettingsCard(platform.healthService) { HealthSection() }
    }
}

/** Nur Web: sagt, ob der Browser die Daten dauerhaft schützt. Wenn nicht, steht hier die Sicherung als Ausweg. */
@Composable
private fun StorageStatusCard(working: Boolean, onBackup: () -> Unit) {
    val platform = LocalAppGraph.current.platform
    var protected by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(platform) { protected = platform.storageProtected() }
    StorageStatus(protected, working, onBackup)
}

@Composable
fun StorageStatus(protected: Boolean?, working: Boolean, onBackup: () -> Unit) {
    when (protected) {
        true -> SettingsCard(tr("Speicher", "Storage"), tr("Der Browser schützt die Daten von Stickpump: Er räumt sie nicht von selbst auf.", "The browser protects Stickpump's data: it will not clear it on its own.")) {}
        false -> SettingsCard(
            tr("Speicher nicht geschützt", "Storage not protected"),
            tr(
                "Der Browser darf die Daten von Stickpump löschen, wenn der Speicher knapp wird oder du die Website lange nicht öffnest. Eine Sicherung schützt dich davor.",
                "The browser may delete Stickpump's data when storage runs low or if you do not open the site for a long time. A backup protects you from that.",
            ),
        ) {
            OutlinedButton(enabled = !working, onClick = onBackup) { Text(tr("Jetzt sichern", "Back up now")) }
        }
        null -> Unit
    }
}
