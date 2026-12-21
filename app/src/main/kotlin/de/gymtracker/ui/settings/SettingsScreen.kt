package de.gymtracker.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.StartArea
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onOpenGyms: () -> Unit,
    onOpenLandmarks: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenVersion: () -> Unit = {},
    onOpenNutrition: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsState()
    val backup by viewModel.backupState.collectAsState()
    var confirmRestore by remember { mutableStateOf(false) }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        uri?.let(viewModel::export)
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(viewModel::restore)
    }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        uri?.let(viewModel::exportCsv)
    }
    val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(viewModel::importCsv)
    }
    var showCsvInfo by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionTitle("Version")
        val current = androidx.compose.ui.platform.LocalContext.current.let { c ->
            runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty().substringBefore('-')
        }
        ListItem(
            headlineContent = { Text("Stickpump $current (${de.gymtracker.core.release.Changelog.channelOf(current).label})") },
            supportingContent = { Text("Versionsübersicht und Patchnotes") },
            modifier = Modifier.clickable(onClick = onOpenVersion),
        )
        HorizontalDivider()
        SectionTitle("Allgemein")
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
        SectionTitle("Ernährung")
        val nutrition by viewModel.nutritionSummary.collectAsState()
        ListItem(
            headlineContent = { Text("Angaben und Ziel ändern") },
            supportingContent = { Text(nutrition ?: "Noch nicht eingerichtet") },
            modifier = Modifier.clickable(onClick = onOpenNutrition),
        )
        HorizontalDivider()
        SectionTitle("Training")
        ListItem(
            headlineContent = { Text("Gym-Profile") },
            supportingContent = { Text("Equipment, Scheiben, Hanteln, Gewichtsstapel") },
            modifier = Modifier.clickable(onClick = onOpenGyms),
        )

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

        SectionTitle("Volumen")
        Stepper(
            label = "Gewicht von Nebenmuskeln",
            value = NumberInput.formatWeight(settings.secondaryWeight).replace('.', ','),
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

        SectionTitle("Daten")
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
                    onClick = { createBackup.launch("Stickpump-Sicherung-${LocalDate.now()}.zip") },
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
                    onClick = { createCsv.launch("Stickpump-Verlauf-${LocalDate.now()}.csv") },
                ) { Text("Als CSV exportieren") }
                OutlinedButton(
                    enabled = backup !is BackupUi.Working,
                    onClick = { showCsvInfo = true },
                ) { Text("CSV importieren") }
            }
        }

        SectionTitle("Automatische Sicherung")
        AutoBackupSection()

        SectionTitle("Health Connect")
        HealthConnectSection()

        SectionTitle("Über")
        ListItem(
            headlineContent = { Text("Lizenzen und Quellen") },
            supportingContent = { Text("Übungsdaten, Körperkarte und verwendete Bibliotheken") },
            modifier = Modifier.clickable(onClick = onOpenLicenses),
        )
        HorizontalDivider()
        Text(
            "Eigene Lizenz: privates Projekt. Die Anzeige der Level und Volumen-Bereiche sind grobe Richtwerte, keine Trainingsberatung.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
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
                TextButton(onClick = { confirmRestore = false; pickBackup.launch(arrayOf("*/*")) }) { Text("Datei auswählen") }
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
                TextButton(onClick = { showCsvInfo = false; pickCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) }) {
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

private const val REST_STEP = 15
private const val SECONDARY_STEP = 0.25

internal fun formatSeconds(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
internal fun MessageDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Zeile mit Beschriftung, Wert und −/+-Tasten. Die Tasten sind mindestens 48 dp groß. */
@Composable
internal fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onMinus, enabled = minusEnabled) {
            Icon(Icons.Filled.Remove, "$label verringern")
        }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = onPlus, enabled = plusEnabled) {
            Icon(Icons.Filled.Add, "$label erhöhen")
        }
    }
}
