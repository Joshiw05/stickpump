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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.backup.BackupNag
import de.gymtracker.core.backup.BackupNagLevel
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

/** Ob der Browser die Daten dauerhaft schützt (Web). Null, solange die Antwort fehlt oder die Plattform die Frage nicht kennt. */
@Composable
private fun rememberStorageProtected(): Boolean? {
    val platform = LocalAppGraph.current.platform
    val protected by produceState<Boolean?>(null, platform) { value = platform.storageProtected() }
    return protected
}

/** Stufe der Erinnerung für Dashboard und Menü-Punkt. [workouts] ist die Zahl der gespeicherten Trainings. */
@Composable
fun rememberBackupNagLevel(store: AutoBackupStore?, workouts: Int): BackupNagLevel {
    if (store == null) return BackupNagLevel.NONE
    val config by store.config.collectAsState()
    val protected = rememberStorageProtected()
    return BackupNag.level(config.lastSuccessMs, Clock.System.now().toEpochMilliseconds(), config.interval, workouts, protected, config.snoozedUntilMs)
}

/**
 * Karte im Dashboard der Web-App in drei Stufen (fällig, lange her, Browser schützt die Daten nicht). Nur in einer Stufe
 * darf man sie bis morgen zurückstellen, sonst nur durch eine Sicherung loswerden.
 */
@Composable
fun BackupReminderCard(store: AutoBackupStore, workouts: Int, viewModel: SettingsViewModel = appViewModel()) {
    val config by store.config.collectAsState()
    val backup by viewModel.backupState.collectAsState()
    val save = rememberSaveFile("application/zip", viewModel::export)
    val level = rememberBackupNagLevel(store, workouts)
    if (level != BackupNagLevel.NONE) {
        val now = Clock.System.now().toEpochMilliseconds()
        val days = BackupNag.daysSince(config.lastSuccessMs, now)
        val serious = level != BackupNagLevel.DUE
        val coral = LocalAppColors.current.coral
        AppCard(Modifier.fillMaxWidth().border(BorderStroke(if (serious) 2.dp else 1.dp, if (level == BackupNagLevel.UNPROTECTED) MaterialTheme.colorScheme.error else coral), MaterialTheme.shapes.large)) {
            Text(tr("Sicherung", "Backup"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when (level) {
                    BackupNagLevel.UNPROTECTED -> tr("Deine Daten sind nicht geschützt", "Your data is not protected")
                    BackupNagLevel.URGENT -> if (days == null) tr("Noch nie gesichert", "Never backed up") else tr("Seit $days Tagen nicht gesichert", "Not backed up for $days days")
                    else -> lastBackupText(config.lastSuccessMs)
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 4.dp).semantics { heading() },
            )
            Text(
                when (level) {
                    BackupNagLevel.UNPROTECTED -> tr(
                        "Der Browser darf sie löschen. Eine Sicherung ist deine einzige Kopie.",
                        "The browser may delete them. A backup is your only copy.",
                    )
                    BackupNagLevel.URGENT -> tr(
                        "Löschst du das Symbol vom Home-Bildschirm oder räumt iOS den Speicher, sind alle Trainings weg.",
                        "If you delete the Home Screen icon or iOS clears the storage, all your workouts are gone.",
                    )
                    else -> tr(
                        "Deine Daten liegen nur auf diesem Gerät. Speichere eine Kopie, zum Beispiel in iCloud Drive.",
                        "Your data is only on this device. Save a copy, for example to iCloud Drive.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { save("Stickpump-Sicherung-${today()}.zip") },
                enabled = backup !is BackupUi.Working,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(tr("Jetzt sichern", "Back up now")) }
            if (level != BackupNagLevel.URGENT) {
                TextButton(onClick = { store.snooze(now + BackupNag.SNOOZE_MS) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Erinnere mich morgen", "Remind me tomorrow"))
                }
            }
        }
    }
    BackupResultDialog(backup, viewModel)
}

@Composable
private fun BackupResultDialog(backup: BackupUi, viewModel: SettingsViewModel) {
    when (val b = backup) {
        is BackupUi.Done -> MessageDialog(b.title, b.message, viewModel::dismissBackupMessage)
        is BackupUi.Failed -> MessageDialog(tr("Hat nicht geklappt", "That did not work"), b.message, viewModel::dismissBackupMessage)
        else -> Unit
    }
}

/**
 * Im Dialog nach dem Training (nur Web): einmalig die Erklärung, danach nur bei fälliger Sicherung ein Knopf. Die Datei wird
 * schon beim Erscheinen gebaut, damit der Tipp sofort das Teilen-Blatt öffnet. Ruhige Stelle, nie während des Trainings.
 */
@Composable
fun BackupAfterWorkout(store: AutoBackupStore, viewModel: SettingsViewModel = appViewModel()) {
    val config by store.config.collectAsState()
    val backup by viewModel.backupState.collectAsState()
    val graph = LocalAppGraph.current
    val save = rememberSaveFile("application/zip", viewModel::export)
    val intro = remember { !store.current.introSeen }
    val now = Clock.System.now().toEpochMilliseconds()
    val due = AutoBackupPlanner.isDue(config.lastSuccessMs, now, config.interval)
    LaunchedEffect(Unit) { if (intro) store.markIntroSeen() }
    LaunchedEffect(due) { if (due) runCatching { graph.backup.prepare() } }
    if (intro || due) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Sicherung", "Backup"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (intro) tr(
                    "Stickpump speichert alles nur auf diesem Gerät. Sichere regelmäßig, sonst gehen die Daten beim Löschen der App verloren.",
                    "Stickpump stores everything only on this device. Back up regularly, or your data is lost when the app is deleted.",
                ) else tr(
                    "Dein neues Training ist noch nicht gesichert (${lastBackupText(config.lastSuccessMs).lowercase()}).",
                    "Your new workout is not backed up yet (${lastBackupText(config.lastSuccessMs).lowercase()}).",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            if (due) Button(
                onClick = { save("Stickpump-Sicherung-${today()}.zip") },
                enabled = backup !is BackupUi.Working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Jetzt sichern", "Back up now")) }
        }
    }
    BackupResultDialog(backup, viewModel)
}

/** Abschnitt unter "Daten und Sicherung" anstelle der automatischen Sicherung. */
@Composable
fun BackupReminderSection(store: AutoBackupStore) {
    val config by store.config.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
