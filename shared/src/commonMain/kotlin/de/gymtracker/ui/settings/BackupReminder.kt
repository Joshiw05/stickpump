package de.gymtracker.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.core.backup.AutoBackupPlanner
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.today
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.theme.LocalAppColors
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/** Karte im Dashboard der Web-App, sobald die letzte Sicherung zu lange her ist. */
@Composable
fun BackupReminderCard(store: AutoBackupStore, viewModel: SettingsViewModel = appViewModel()) {
    val config by store.config.collectAsState()
    val backup by viewModel.backupState.collectAsState()
    val save = rememberSaveFile("application/zip", viewModel::export)
    if (AutoBackupPlanner.isDue(config.lastSuccessMs, Clock.System.now().toEpochMilliseconds(), config.interval)) {
        AppCard(Modifier.fillMaxWidth().border(BorderStroke(1.dp, LocalAppColors.current.coral), MaterialTheme.shapes.large)) {
            Text(tr("Sicherung", "Backup"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(lastBackupText(config.lastSuccessMs), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 4.dp))
            Text(
                tr("Deine Daten liegen nur auf diesem Gerät. Speichere eine Kopie, zum Beispiel in iCloud Drive.", "Your data is only on this device. Save a copy, for example to iCloud Drive."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { save("Stickpump-Sicherung-${today()}.zip") },
                enabled = backup !is BackupUi.Working,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(tr("Jetzt sichern", "Back up now")) }
        }
    }
    when (val b = backup) {
        is BackupUi.Done -> MessageDialog(b.title, b.message, viewModel::dismissBackupMessage)
        is BackupUi.Failed -> MessageDialog(tr("Hat nicht geklappt", "That did not work"), b.message, viewModel::dismissBackupMessage)
        else -> Unit
    }
}

/** Abschnitt unter "Daten und Sicherung" anstelle der automatischen Sicherung. */
@Composable
fun BackupReminderSection(store: AutoBackupStore) {
    val config by store.config.collectAsState()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr(
                "Eine Web-App darf auf dem iPhone nicht selbst in einen Ordner sichern. Stickpump erinnert dich deshalb im Dashboard. Löschst du das Symbol vom Home-Bildschirm, löscht iOS auch die Daten.",
                "A web app on the iPhone cannot back up to a folder by itself. Stickpump reminds you on the dashboard instead. If you delete the icon from the Home Screen, iOS deletes the data too.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackupInterval.entries.forEach { i ->
                StickFilterChip(selected = config.interval == i, onClick = { store.setInterval(i) }, label = { Text(i.label) })
            }
        }
        Text(lastBackupText(config.lastSuccessMs), style = MaterialTheme.typography.bodySmall)
    }
}

private fun lastBackupText(atMs: Long?): String =
    if (atMs == null) tr("Noch keine Sicherung erstellt", "No backup created yet")
    else tr("Letzte Sicherung: ", "Last backup: ") + Instant.fromEpochMilliseconds(atMs).toLocalDateTime(TimeZone.currentSystemDefault()).format(LocalizedDate.dateTime)
