package de.gymtracker.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.backup.AutoBackupPlanner
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.data.backup.DriveBackupFolder
import de.gymtracker.data.backup.FolderEntry
import java.text.DateFormat
import java.util.Date

/**
 * Abschnitt "Automatische Sicherung" in den Einstellungen: Ordner (Google Drive, Nextcloud, lokaler Ordner),
 * Intervall, Aufbewahrung, Status und Wiederherstellen aus dem Ordner.
 */
@Composable
fun AutoBackupSection(viewModel: AutoBackupViewModel = hiltViewModel()) {
    val config by viewModel.config.collectAsState()
    val ui by viewModel.ui.collectAsState()
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<FolderEntry?>(null) }
    val busy = ui is AutoBackupUi.Working

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let(viewModel::setFolder)
    }

    DriveConsentLauncher(viewModel)

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Sichert automatisch in einen Ordner deiner Wahl, z. B. in Google Drive, Nextcloud oder einen Syncthing-Ordner. " +
                "Es gibt keinen Server der App. Nach einer Neuinstallation denselben Ordner wählen und " +
                "„Aus Ordner wiederherstellen“ antippen. Optional geht es auch direkt über dein Google-Konto: Die Sicherungen liegen dann " +
                "in einem versteckten App-Bereich deines Google Drive, den nur diese App lesen kann. Ohne Verbindung bleibt die App offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (config.folderUri == null) {
            Text(
                "Noch keine automatische Sicherung eingerichtet. Ohne Sicherung gehen die Daten bei einer Deinstallation verloren.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { pickFolder.launch(null) }) { Text("Ordner wählen") }
                OutlinedButton(enabled = !busy, onClick = viewModel::connectDrive) { Text("Mit Google Drive verbinden") }
            }
        } else {
            ListItem(
                headlineContent = { Text(if (config.folderUri == DriveBackupFolder.STORE_ID) "Sicherungsziel" else "Sicherungsordner") },
                supportingContent = { Text(config.folderLabel ?: config.folderUri.orEmpty()) },
                modifier = Modifier.clickable(enabled = !busy) { if (config.folderUri == DriveBackupFolder.STORE_ID) viewModel.connectDrive() else pickFolder.launch(null) },
            )
            Text("Intervall", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupInterval.entries.forEach { i ->
                    FilterChip(selected = config.interval == i, onClick = { viewModel.setInterval(i) }, label = { Text(i.label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aufbewahren: ${config.keep} Sicherungen", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    enabled = config.keep > AutoBackupPlanner.KEEP_RANGE.first,
                    onClick = { viewModel.setKeep(config.keep - 1) },
                    modifier = Modifier.semantics { contentDescription = "Eine Sicherung weniger aufbewahren" },
                ) { Text("−") }
                OutlinedButton(
                    enabled = config.keep < AutoBackupPlanner.KEEP_RANGE.last,
                    onClick = { viewModel.setKeep(config.keep + 1) },
                    modifier = Modifier.semantics { contentDescription = "Eine Sicherung mehr aufbewahren" },
                ) { Text("+") }
            }
            Text(
                config.lastSuccessMs?.let { "Letzte Sicherung: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
                    ?: "Noch keine Sicherung erstellt.",
                style = MaterialTheme.typography.bodySmall,
            )
            config.lastError?.let {
                Text("Letzter Fehler: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !busy, onClick = viewModel::backupNow) { Text("Jetzt sichern") }
                OutlinedButton(enabled = !busy, onClick = viewModel::loadBackups) { Text("Aus Ordner wiederherstellen") }
                if (busy) CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = "Läuft" })
            }
            TextButton(enabled = !busy, onClick = { confirmRemove = true }) { Text("Ordner entfernen") }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Automatische Sicherung beenden?") },
            text = { Text("Die bisherigen Sicherungsdateien bleiben im Ordner liegen. Es wird nur nichts Neues mehr gesichert.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; viewModel.removeFolder() }) { Text("Beenden") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Abbrechen") } },
        )
    }

    when (val s = ui) {
        is AutoBackupUi.Message -> MessageDialog(s.title, s.text, viewModel::dismiss)
        is AutoBackupUi.Choose -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Sicherung wählen") },
            text = {
                Column {
                    s.entries.forEach { e ->
                        ListItem(
                            headlineContent = { Text(AutoBackupPlanner.parseTimestamp(e.name)?.toString()?.replace('T', ' ') ?: e.name) },
                            supportingContent = { Text("${e.size / 1024} KB") },
                            modifier = Modifier.clickable { confirmRestore = e; viewModel.dismiss() },
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text("Abbrechen") } },
        )
        is AutoBackupUi.Restored -> AlertDialog(
            onDismissRequest = viewModel::restartApp,
            title = { Text("Wiederhergestellt") },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = viewModel::restartApp) { Text("Neu starten") } },
        )
        else -> Unit
    }

    confirmRestore?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Daten wiederherstellen?") },
            text = {
                Text(
                    "Alle aktuellen Daten werden durch diese Sicherung ersetzt. Der jetzige Stand wird vorher als before-restore.zip " +
                        "im App-Speicher abgelegt. Danach startet die App neu.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmRestore = null; viewModel.restore(e) }) { Text("Wiederherstellen") } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Abbrechen") } },
        )
    }
}

/** Startet den Google-Zustimmungsdialog, sobald das ViewModel ihn anfordert (Einstellungen und Onboarding). */
@Composable
fun DriveConsentLauncher(viewModel: AutoBackupViewModel) {
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        viewModel.onDriveConsentResult(r.data)
    }
    val pendingConsent by viewModel.driveConsent.collectAsState()
    LaunchedEffect(pendingConsent) {
        pendingConsent?.let {
            consent.launch(IntentSenderRequest.Builder(it).build())
            viewModel.onDriveConsentLaunched()
        }
    }
}
