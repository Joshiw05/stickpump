package de.gymtracker.ui.settings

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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    SettingsPage("Allgemein und Einheit", onBack) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Beim Öffnen zeigen", style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StartArea.entries.forEach { a ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.startArea == a, onClick = { viewModel.setStartArea(a) }, label = { Text(a.label) })
                }
            }
            Text(
                "Läuft gerade ein Training, öffnet die App immer das Workout.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionTitle("Sprache / Language")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageChoice()
            Text(
                "Gilt für die ganze App. Beim Wechsel startet Stickpump neu. / Applies to the whole app. Stickpump restarts when you switch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionTitle("Einheit")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    de.gymtracker.ui.common.StickFilterChip(selected = settings.unit == u, onClick = { viewModel.setUnit(u) }, label = { Text(u.symbol) })
                }
            }
            Text(
                "Gespeichert wird immer in kg, die Einheit ändert nur Anzeige und Eingabe. " +
                    "Gym-Profile (Stange, Scheiben, Hanteln, Stapel) werden dann ebenfalls in lb angezeigt; " +
                    "gerundet wird auf halbe Pfund. Bei lb am besten die Gym-Profile einmal in lb neu eingeben.",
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
    SettingsPage("Training und Timer", onBack) {
        SectionTitle("Anzeige im Training")
        ListItem(
            headlineContent = { Text("RIR anzeigen") },
            supportingContent = { Text("Wiederholungen in Reserve im Training und in Plänen") },
            trailingContent = { de.gymtracker.ui.common.StickSwitch(checked = settings.showRir, onCheckedChange = viewModel::setShowRir) },
        )
        ListItem(
            headlineContent = { Text("Pausenzeiten in Plänen anzeigen") },
            trailingContent = { de.gymtracker.ui.common.StickSwitch(checked = settings.showRestTimes, onCheckedChange = viewModel::setShowRestTimes) },
        )


        SectionTitle("Pausentimer")
        Text(
            "Pausen sind in jedem Training zuerst aus. Einschalten über den Timer oben im Training.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Stepper(
            label = "Standardpause",
            value = formatSeconds(settings.restSeconds),
            onMinus = { viewModel.setRestSeconds(settings.restSeconds - REST_STEP) },
            onPlus = { viewModel.setRestSeconds(settings.restSeconds + REST_STEP) },
            minusEnabled = settings.restSeconds > AppSettings.REST_RANGE.first,
            plusEnabled = settings.restSeconds < AppSettings.REST_RANGE.last,
        )
        Stepper(
            label = "Pause nach Aufwärmsätzen",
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
    SettingsPage("Volumen", onBack) {
        Stepper(
            label = "Gewicht von Nebenmuskeln",
            value = NumberInput.formatWeight(settings.secondaryWeight).localDecimal(),
            onMinus = { viewModel.setSecondaryWeight(settings.secondaryWeight - SECONDARY_STEP) },
            onPlus = { viewModel.setSecondaryWeight(settings.secondaryWeight + SECONDARY_STEP) },
            minusEnabled = settings.secondaryWeight > AppSettings.SECONDARY_RANGE.start,
            plusEnabled = settings.secondaryWeight < AppSettings.SECONDARY_RANGE.endInclusive,
        )
        Text(
            "Ein Satz zählt für den Hauptmuskel 1, für Nebenmuskeln mit diesem Faktor. Gilt rückwirkend für die Auswertung.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ListItem(
            headlineContent = { Text("Volumen-Richtwerte") },
            supportingContent = {
                Text(
                    if (settings.landmarkOverrides.isEmpty()) "MV, MEV, MAV, MRV je Muskel (Standardwerte)"
                    else "${settings.landmarkOverrides.size} Muskeln angepasst",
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

    SettingsPage("Daten und Sicherung", onBack) {
        SectionTitle("Manuelle Sicherung")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Die Sicherung enthält alle Trainings, Pläne, eigene Übungen, Gym-Profile und Einstellungen in einer ZIP-Datei. " +
                    "Verlinkte eigene Bilder und Videos sind nicht enthalten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { createBackup("Stickpump-Sicherung-${today()}.zip") },
                ) { Text("Sicherung erstellen") }
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { confirmRestore = true },
                ) { Text("Wiederherstellen") }
                if (backup is BackupUi.Working) {
                    CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = "Läuft" })
                }
            }
            Text(
                "CSV: der ganze Verlauf als Tabelle (ein Satz pro Zeile, Gewicht in kg). Importieren kannst du Exporte aus Strong und Hevy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { createCsv("Stickpump-Verlauf-${today()}.csv") },
                ) { Text("Als CSV exportieren") }
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { showCsvInfo = true },
                ) { Text("CSV importieren") }
            }
        }

        SectionTitle("Automatische Sicherung")
        AutoBackupSection()

        SectionTitle(platform.healthService)
        HealthSection()
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Daten wiederherstellen?") },
            text = {
                Text(
                    "Alle aktuellen Daten werden durch die Sicherung ersetzt. Der jetzige Stand wird vorher als before-restore.zip " +
                        "im App-Speicher abgelegt. Danach startet die App neu.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmRestore = false; pickBackup() }) { Text("Datei auswählen") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Abbrechen") } },
        )
    }

    if (showCsvInfo) {
        AlertDialog(
            onDismissRequest = { showCsvInfo = false },
            title = { Text("Verlauf aus Strong oder Hevy") },
            text = {
                Text(
                    "Exportiere in Strong (Einstellungen > Daten exportieren) oder Hevy (Profil > Einstellungen > Daten exportieren) " +
                        "deine Trainings als CSV und wähle die Datei hier aus. Übungen werden über den deutschen oder englischen Namen " +
                        "zugeordnet, unbekannte als eigene Übungen angelegt. RPE wird in RIR umgerechnet (RIR = 10 − RPE). " +
                        "Schon importierte Trainings werden übersprungen.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showCsvInfo = false; pickCsv() }) {
                    Text("Datei auswählen")
                }
            },
            dismissButton = { TextButton(onClick = { showCsvInfo = false }) { Text("Abbrechen") } },
        )
    }

    when (val b = backup) {
        is BackupUi.Done -> MessageDialog(b.title, b.message, viewModel::dismissBackupMessage)
        is BackupUi.Failed -> MessageDialog("Hat nicht geklappt", b.message, viewModel::dismissBackupMessage)
        is BackupUi.Restored -> AlertDialog(
            onDismissRequest = viewModel::restartApp,
            title = { Text("Wiederhergestellt") },
            text = { Text(b.message) },
            confirmButton = { TextButton(onClick = viewModel::restartApp) { Text("Neu starten") } },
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
