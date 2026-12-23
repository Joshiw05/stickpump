package de.gymtracker.ui.onboarding

import androidx.compose.foundation.layout.Box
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
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.LocalAppGraph
import de.gymtracker.data.backup.DRIVE_TARGET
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
        "Mit $name übernimmt Stickpump dein Körpergewicht und deinen Körperfettanteil aus anderen Apps (z. B. Waage) " +
            "und trägt deine Trainings als Krafttraining ein.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        "Du entscheidest im nächsten Dialog, was erlaubt ist. Die Daten bleiben auf deinem Gerät.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when {
        result == null -> Button(onClick = setup, modifier = Modifier.fillMaxWidth()) { Text("Mit $name verbinden") }
        result?.available == false -> Text(
            "$name ist auf diesem Gerät nicht verfügbar. ${platform.healthMissingHint}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        else -> {
            val r = result!!
            if (!r.readGranted && !r.writeGranted) {
                Text("Keine Berechtigung erteilt. Du kannst das später in den Einstellungen nachholen.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = setup) { Text("Erneut fragen") }
            } else {
                if (r.readGranted) Done("Körperdaten werden übernommen.")
                if (r.writeGranted) Done("Trainings werden in $name eingetragen.")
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
    IconHeader(Icons.Outlined.CloudUpload, "Sicherung")
    Text(
        "Damit beim Handywechsel oder Verlust nichts verloren geht, sichert Stickpump deine Daten automatisch (täglich und nach jedem Training). " +
            if (connectDrive == null) "" else "Wähle einen der beiden Wege.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (connectDrive != null) OptionCard(
        icon = Icons.Outlined.CloudUpload,
        title = "Google Drive",
        text = "Direkt in einen versteckten App-Bereich deines Google Drive, den nur Stickpump lesen kann. Auf einem neuen Handy holst du die letzte " +
            "Sicherung im Onboarding mit einem Tipp zurück. Optional, die App funktioniert auch ohne.",
        action = if (onDrive) "Erneut verbinden" else "Mit Google Drive verbinden",
        onAction = { connectDrive(false) },
        done = if (onDrive) "Sicherung täglich nach Google Drive." else null,
    )
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = "Eigener Speicherort",
        text = "Regelmäßige Sicherungsdatei in einem Ordner deiner Wahl, z. B. ${platform.folderExamples}. " +
            "Welche Anbieter erscheinen, hängt von den installierten Apps ab.",
        action = if (config.folderUri == null || onDrive) "Ordner wählen" else "Anderen Ordner wählen",
        onAction = pickFolder,
        done = config.folderLabel?.takeIf { !onDrive }?.let { "Sicherung täglich nach „$it“." },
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
    IconHeader(Icons.Outlined.CloudDownload, "Schon mal benutzt?")
    Text(
        "Hast du Stickpump vorher gesichert, holst du hier deine letzte Sicherung zurück: Pläne, Trainings und Einstellungen. " +
            "Die übrigen Schritte entfallen dann.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (connectDrive != null) OptionCard(
        icon = Icons.Outlined.CloudDownload,
        title = "Aus Google Drive",
        text = "Mit deinem Google-Konto verbinden und die neueste Sicherung laden.",
        action = "Letzte Sicherung laden",
        onAction = { if (!busy) connectDrive(true) },
    )
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = "Aus einem Ordner",
        text = "Den Ordner wählen, in den Stickpump bisher automatisch gesichert hat.",
        action = "Ordner wählen",
        onAction = { if (!busy) pickFolder() },
    )
    Text(
        "Neu hier? Einfach auf „Weiter“ tippen.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (busy) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    when (val s = ui) {
        is AutoBackupUi.LatestFound -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::dismiss,
            title = { Text("Sicherung gefunden") },
            text = {
                val time = de.gymtracker.core.backup.AutoBackupPlanner.parseTimestamp(s.entry.name)?.let {
                    it.format(LocalizedDate.dateTime)
                } ?: s.entry.name
                Text("Neueste Sicherung in „${s.label}“ vom $time (${s.entry.size / 1024} KB). Jetzt wiederherstellen? Die App startet danach neu.")
            },
            confirmButton = { TextButton(onClick = { backup.restoreLatest(s) }) { Text("Wiederherstellen") } },
            dismissButton = { TextButton(onClick = backup::dismiss) { Text("Abbrechen") } },
        )
        is AutoBackupUi.Message -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::dismiss,
            title = { Text(s.title) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = backup::dismiss) { Text("OK") } },
        )
        is AutoBackupUi.Restored -> androidx.compose.material3.AlertDialog(
            onDismissRequest = backup::restartApp,
            title = { Text("Wiederhergestellt") },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = backup::restartApp) { Text("Neu starten") } },
        )
        else -> Unit
    }
}
