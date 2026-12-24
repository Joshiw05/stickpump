package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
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
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.backup.AutoBackupPlanner
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.backup.DRIVE_TARGET
import de.gymtracker.data.backup.FolderEntry
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.rememberPickFolder
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/**
 * Abschnitt "Automatische Sicherung" in den Einstellungen: Ordner (Google Drive, Nextcloud, lokaler Ordner),
 * Intervall, Aufbewahrung, Status und Wiederherstellen aus dem Ordner.
 */
@Composable
fun AutoBackupSection(viewModel: AutoBackupViewModel = appViewModel()) {
    val config by viewModel.config.collectAsState()
    val ui by viewModel.ui.collectAsState()
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<FolderEntry?>(null) }
    val busy = ui is AutoBackupUi.Working

    val pickFolder = rememberPickFolder(onDenied = viewModel::folderDenied, onPicked = viewModel::setFolder)
    val connectDrive = LocalAppGraph.current.platform.rememberDriveConnect(viewModel)

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("Sichert automatisch in einen Ordner deiner Wahl, z. B. in ${LocalAppGraph.current.platform.folderExamples}. ", "Backs up automatically to a folder of your choice, e.g. in ${LocalAppGraph.current.platform.folderExamples}. ") +
                tr("Es gibt keinen Server der App. Nach einer Neuinstallation denselben Ordner wählen und ", "The app has no server. After a reinstall, choose the same folder and ") +
                tr("„Aus Ordner wiederherstellen“ antippen.", "tap “Restore from folder”.") +
                if (connectDrive == null) "" else tr(" Optional geht es auch direkt über dein Google-Konto: Die Sicherungen liegen dann ", " Optionally it also works directly through your Google account: the backups are then stored ") +
                    tr("in einem versteckten App-Bereich deines Google Drive, den nur diese App lesen kann. Ohne Verbindung bleibt die App offline.", "in a hidden app area of your Google Drive that only this app can read. Without a connection the app stays offline."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (config.folderUri == null) {
            Text(
                tr("Noch keine automatische Sicherung eingerichtet. Ohne Sicherung gehen die Daten bei einer Deinstallation verloren.", "No automatic backup set up yet. Without a backup your data is lost when you uninstall."),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = pickFolder) { Text(tr("Ordner wählen", "Choose folder")) }
                if (connectDrive != null) OutlinedButton(enabled = !busy, onClick = { connectDrive(false) }) { Text(tr("Mit Google Drive verbinden", "Connect to Google Drive")) }
            }
        } else {
            ListItem(
                headlineContent = { Text(if (config.folderUri == DRIVE_TARGET) tr("Sicherungsziel", "Backup destination") else tr("Sicherungsordner", "Backup folder")) },
                supportingContent = { Text(config.folderLabel ?: config.folderUri.orEmpty()) },
                modifier = Modifier.clickable(enabled = !busy) { if (config.folderUri == DRIVE_TARGET) connectDrive?.invoke(false) else pickFolder() },
            )
            Text(tr("Intervall", "Interval"), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupInterval.entries.forEach { i ->
                    de.gymtracker.ui.common.StickFilterChip(selected = config.interval == i, onClick = { viewModel.setInterval(i) }, label = { Text(i.label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Aufbewahren: ${config.keep} Sicherungen", "Keep: ${config.keep} backups"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    enabled = config.keep > AutoBackupPlanner.KEEP_RANGE.first,
                    onClick = { viewModel.setKeep(config.keep - 1) },
                    modifier = Modifier.semantics { contentDescription = tr("Eine Sicherung weniger aufbewahren", "Keep one backup fewer") },
                ) { Text("−") }
                OutlinedButton(
                    enabled = config.keep < AutoBackupPlanner.KEEP_RANGE.last,
                    onClick = { viewModel.setKeep(config.keep + 1) },
                    modifier = Modifier.semantics { contentDescription = tr("Eine Sicherung mehr aufbewahren", "Keep one backup more") },
                ) { Text("+") }
            }
            Text(
                config.lastSuccessMs?.let { tr("Letzte Sicherung: ", "Last backup: ") + Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault()).format(LocalizedDate.dateTime) }
                    ?: tr("Noch keine Sicherung erstellt.", "No backup created yet."),
                style = MaterialTheme.typography.bodySmall,
            )
            config.lastError?.let {
                Text(tr("Letzter Fehler: $it", "Last error: $it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !busy, onClick = viewModel::backupNow) { Text(tr("Jetzt sichern", "Back up now")) }
                OutlinedButton(enabled = !busy, onClick = viewModel::loadBackups) { Text(tr("Aus Ordner wiederherstellen", "Restore from folder")) }
                if (busy) CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = tr("Läuft", "Running") })
            }
            TextButton(enabled = !busy, onClick = { confirmRemove = true }) { Text(tr("Ordner entfernen", "Remove folder")) }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(tr("Automatische Sicherung beenden?", "Stop automatic backup?")) },
            text = { Text(tr("Die bisherigen Sicherungsdateien bleiben im Ordner liegen. Es wird nur nichts Neues mehr gesichert.", "The existing backup files stay in the folder. Nothing new is backed up anymore.")) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; viewModel.removeFolder() }) { Text(tr("Beenden", "Stop")) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }

    when (val s = ui) {
        is AutoBackupUi.Message -> MessageDialog(s.title, s.text, viewModel::dismiss)
        is AutoBackupUi.Choose -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(tr("Sicherung wählen", "Choose backup")) },
            text = {
                Column {
                    s.entries.forEach { e ->
                        ListItem(
                            headlineContent = { Text(AutoBackupPlanner.parseTimestamp(e.name)?.toString()?.replace('T', ' ') ?: e.name) },
                            supportingContent = { Text(tr("${e.size / 1024} KB", "${e.size / 1024} KB")) },
                            modifier = Modifier.clickable { confirmRestore = e; viewModel.dismiss() },
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text(tr("Abbrechen", "Cancel")) } },
        )
        is AutoBackupUi.Restored -> AlertDialog(
            onDismissRequest = viewModel::restartApp,
            title = { Text(tr("Wiederhergestellt", "Restored")) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = viewModel::restartApp) { Text(tr("Neu starten", "Restart")) } },
        )
        else -> Unit
    }

    confirmRestore?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(tr("Daten wiederherstellen?", "Restore data?")) },
            text = {
                Text(
                    tr("Alle aktuellen Daten werden durch diese Sicherung ersetzt. Der jetzige Stand wird vorher als before-restore.zip ", "All current data is replaced by this backup. The current state is first saved as before-restore.zip ") +
                        tr("im App-Speicher abgelegt. Danach startet die App neu.", "in the app storage. The app then restarts."),
                )
            },
            confirmButton = { TextButton(onClick = { confirmRestore = null; viewModel.restore(e) }) { Text(tr("Wiederherstellen", "Restore")) } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}
