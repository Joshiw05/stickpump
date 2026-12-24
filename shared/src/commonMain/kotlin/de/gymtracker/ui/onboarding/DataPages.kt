package de.gymtracker.ui.onboarding

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.settings.BackupUi
import de.gymtracker.ui.settings.MessageDialog
import de.gymtracker.ui.settings.SettingsViewModel
import de.gymtracker.LocalAppGraph
import de.gymtracker.data.backup.DRIVE_TARGET
import de.gymtracker.ui.common.rememberOpenFile
import de.gymtracker.ui.common.rememberPickFolder
import de.gymtracker.ui.settings.AutoBackupUi
import de.gymtracker.ui.settings.rememberHealthSetup
import kotlinx.datetime.format

@Composable
internal fun HealthPage(viewModel: OnboardingViewModel) {
    val platform = LocalAppGraph.current.platform
    val name = platform.healthService
    val result by viewModel.health.collectAsState()
    val setup = rememberHealthSetup(onResult = viewModel::onHealthResult)
    IconHeader(Icons.Outlined.Favorite, name)
    Text(
        tr("Mit $name übernimmt Stickpump dein Körpergewicht und deinen Körperfettanteil aus anderen Apps (z. B. Waage) ", "With $name, Stickpump takes your body weight and body fat from other apps (e.g. a scale) ") +
            tr("und trägt deine Trainings als Krafttraining ein.", "and records your workouts as strength training."),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        tr("Du entscheidest im nächsten Dialog, was erlaubt ist. Die Daten bleiben auf deinem Gerät.", "You decide in the next dialog what is allowed. The data stays on your device."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    de.gymtracker.ui.training.StepsGoalCard(name)
    when {
        result == null -> Button(onClick = setup, modifier = Modifier.fillMaxWidth()) { Text(tr("Mit $name verbinden", "Connect to $name")) }
        result?.available == false -> Text(
            tr("$name ist auf diesem Gerät nicht verfügbar. ${platform.healthMissingHint}", "$name is not available on this device. ${platform.healthMissingHint}"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        else -> {
            val r = result!!
            if (!r.readGranted && !r.writeGranted) {
                Text(tr("Keine Berechtigung erteilt. Du kannst das später in den Einstellungen nachholen.", "No permission granted. You can do this later in Settings."), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = setup) { Text(tr("Erneut fragen", "Ask again")) }
            } else {
                if (r.readGranted) Done(tr("Körperdaten werden übernommen.", "Body data will be imported."))
                if (r.writeGranted) Done(tr("Trainings werden in $name eingetragen.", "Workouts will be recorded in $name."))
            }
        }
    }
}

@Composable
internal fun BackupPage(backup: AutoBackupViewModel = appViewModel()) {
    val config by backup.config.collectAsState()
    val ui by backup.ui.collectAsState()
    val pickFolder = rememberPickFolder(onDenied = backup::folderDenied, onPicked = backup::setFolder)
    val platform = LocalAppGraph.current.platform
    val connectDrive = platform.rememberDriveConnect(backup)
    val onDrive = config.folderUri == DRIVE_TARGET
    IconHeader(Icons.Outlined.CloudUpload, tr("Sicherung", "Backup"))
    Text(
        tr("Damit beim Handywechsel oder Verlust nichts verloren geht, sichert Stickpump deine Daten automatisch (täglich und nach jedem Training). ", "So nothing is lost when you switch or lose your phone, Stickpump backs up your data automatically (daily and after every workout). ") +
            if (connectDrive == null) "" else tr("Wähle einen der beiden Wege.", "Choose one of the two options."),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (connectDrive != null) OptionCard(
        icon = Icons.Outlined.CloudUpload,
        title = tr("Google Drive", "Google Drive"),
        text = tr("Direkt in einen versteckten App-Bereich deines Google Drive, den nur Stickpump lesen kann. Auf einem neuen Handy holst du die letzte ", "Straight into a hidden app area of your Google Drive that only Stickpump can read. On a new phone you bring back the latest ") +
            tr("Sicherung im Onboarding mit einem Tipp zurück. Optional, die App funktioniert auch ohne.", "backup with one tap during onboarding. Optional, the app works without it too."),
        action = if (onDrive) tr("Erneut verbinden", "Reconnect") else tr("Mit Google Drive verbinden", "Connect to Google Drive"),
        onAction = { connectDrive(false) },
        done = if (onDrive) tr("Sicherung täglich nach Google Drive.", "Daily backup to Google Drive.") else null,
    )
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = tr("Eigener Speicherort", "Your own location"),
        text = tr("Regelmäßige Sicherungsdatei in einem Ordner deiner Wahl, z. B. ${platform.folderExamples}. ", "A regular backup file in a folder of your choice, e.g. ${platform.folderExamples}. ") +
            tr("Welche Anbieter erscheinen, hängt von den installierten Apps ab.", "Which providers appear depends on the apps installed."),
        action = if (config.folderUri == null || onDrive) tr("Ordner wählen", "Choose folder") else tr("Anderen Ordner wählen", "Choose another folder"),
        onAction = pickFolder,
        done = config.folderLabel?.takeIf { !onDrive }?.let { tr("Sicherung täglich nach „$it“.", "Daily backup to “$it”.") },
    )
    if (ui is AutoBackupUi.Working) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    (ui as? AutoBackupUi.Message)?.let { m ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::dismiss,
            title = { Text(m.title) },
            text = { Text(m.text) },
            confirmButton = { TextButton(onClick = backup::dismiss) { Text("OK") } },
        )
    }
}

/** Direkt nach der Begrüßung: letzte Sicherung aus Google Drive oder einem Ordner zurückholen. Danach startet die App neu, das Onboarding entfällt. */
@Composable
internal fun RestorePage(backup: AutoBackupViewModel = appViewModel()) {
    val ui by backup.ui.collectAsState()
    val pickFolder = rememberPickFolder(onDenied = backup::folderDenied, onPicked = backup::restoreFromFolder)
    val connectDrive = LocalAppGraph.current.platform.rememberDriveConnect(backup)
    val busy = ui is AutoBackupUi.Working
    IconHeader(Icons.Outlined.CloudDownload, tr("Schon mal benutzt?", "Used it before?"))
    Text(
        tr("Hast du Stickpump vorher gesichert, holst du hier deine letzte Sicherung zurück: Pläne, Trainings und Einstellungen. ", "If you backed up Stickpump before, bring back your latest backup here: plans, workouts and settings. ") +
            tr("Die übrigen Schritte entfallen dann.", "The remaining steps are then skipped."),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (connectDrive != null) OptionCard(
        icon = Icons.Outlined.CloudDownload,
        title = tr("Aus Google Drive", "From Google Drive"),
        text = tr("Mit deinem Google-Konto verbinden und die neueste Sicherung laden.", "Connect with your Google account and load the latest backup."),
        action = tr("Letzte Sicherung laden", "Load latest backup"),
        onAction = { if (!busy) connectDrive(true) },
    )
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = tr("Aus einem Ordner", "From a folder"),
        text = tr("Den Ordner wählen, in den Stickpump bisher automatisch gesichert hat.", "Choose the folder Stickpump has been backing up to."),
        action = tr("Ordner wählen", "Choose folder"),
        onAction = { if (!busy) pickFolder() },
    )
    Text(
        tr("Neu hier? Einfach auf „Weiter“ tippen.", "New here? Just tap “Continue”."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (busy) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    when (val s = ui) {
        is AutoBackupUi.LatestFound -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::dismiss,
            title = { Text(tr("Sicherung gefunden", "Backup found")) },
            text = {
                val time = de.gymtracker.core.backup.AutoBackupPlanner.parseTimestamp(s.entry.name)?.let {
                    it.format(LocalizedDate.dateTime)
                } ?: s.entry.name
                Text(tr("Neueste Sicherung in „${s.label}“ vom $time (${s.entry.size / 1024} KB). Jetzt wiederherstellen? Die App startet danach neu.", "Latest backup in “${s.label}” from $time (${s.entry.size / 1024} KB). Restore it now? The app restarts afterwards."))
            },
            confirmButton = { TextButton(onClick = { backup.restoreLatest(s) }) { Text(tr("Wiederherstellen", "Restore")) } },
            dismissButton = { TextButton(onClick = backup::dismiss) { Text(tr("Abbrechen", "Cancel")) } },
        )
        is AutoBackupUi.Message -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::dismiss,
            title = { Text(s.title) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = backup::dismiss) { Text("OK") } },
        )
        is AutoBackupUi.Restored -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::restartApp,
            title = { Text(tr("Wiederhergestellt", "Restored")) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = backup::restartApp) { Text(tr("Neu starten", "Restart")) } },
        )
        else -> Unit
    }
}

/** Web-App: Die Sicherung kommt aus einer einzelnen Datei, auch aus der Android- oder iOS-App. */
@Composable
internal fun RestoreFilePage(viewModel: SettingsViewModel = appViewModel()) {
    val state by viewModel.backupState.collectAsState()
    val pick = rememberOpenFile(listOf("*/*"), viewModel::restore)
    IconHeader(Icons.Outlined.CloudDownload, tr("Schon mal benutzt?", "Used it before?"))
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = tr("Aus einer Sicherung", "From a backup"),
        text = tr("Pläne, Trainings und Einstellungen aus einer Sicherungsdatei von Stickpump zurückholen, auch vom Android-Handy. Die übrigen Schritte entfallen dann.", "Bring back plans, workouts and settings from a Stickpump backup file, also from an Android phone. The remaining steps are then skipped."),
        action = tr("Datei auswählen", "Choose file"),
        onAction = { if (state !is BackupUi.Working) pick() },
    )
    Text(
        tr("Neu hier? Einfach auf „Weiter“ tippen.", "New here? Just tap “Continue”."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state is BackupUi.Working) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator()
        Text(tr("Sicherung wird eingelesen …", "Reading the backup …"), style = MaterialTheme.typography.bodyMedium)
    }
    when (val s = state) {
        is BackupUi.Failed -> MessageDialog(tr("Hat nicht geklappt", "That did not work"), s.message, viewModel::dismissBackupMessage)
        is BackupUi.Restored -> androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::restartApp,
            title = { Text(tr("Wiederhergestellt", "Restored")) },
            text = { Text(s.message) },
            confirmButton = { TextButton(onClick = viewModel::restartApp) { Text(tr("Neu starten", "Restart")) } },
        )
        else -> Unit
    }
}

/** Web-App: Erklärt, warum die Sicherung hier einen Handgriff braucht. */
@Composable
internal fun BackupByHandPage() {
    IconHeader(Icons.Outlined.CloudUpload, tr("Sicherung", "Backup"))
    Text(
        tr(
            "Deine Daten liegen nur auf diesem Gerät. Stickpump erinnert dich einmal pro Woche im Dashboard, eine Kopie zu speichern, zum Beispiel in iCloud Drive.",
            "Your data is only on this device. Once a week, Stickpump reminds you on the dashboard to save a copy, for example to iCloud Drive.",
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        tr("Wichtig: Löschst du das Symbol vom Home-Bildschirm, löscht iOS auch deine Daten.", "Important: if you delete the icon from the Home Screen, iOS deletes your data too."),
        style = MaterialTheme.typography.bodyMedium,
    )
}
