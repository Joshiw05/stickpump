package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.data.backup.AutoBackupConfig
import de.gymtracker.data.backup.AutoBackupResult
import de.gymtracker.data.backup.AutoBackupRunner
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.data.backup.BackupException
import de.gymtracker.data.backup.BackupScheduler
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.backup.DRIVE_LABEL
import de.gymtracker.data.backup.DRIVE_TARGET
import de.gymtracker.data.backup.FolderEntry
import de.gymtracker.data.settings.InstallStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface AutoBackupUi {
    data object Idle : AutoBackupUi
    data object Working : AutoBackupUi
    data class Message(val title: String, val text: String) : AutoBackupUi
    data class Choose(val entries: List<FolderEntry>) : AutoBackupUi
    data class Restored(val text: String) : AutoBackupUi
    /** Neueste Sicherung an einem noch nicht eingerichteten Ziel gefunden (Onboarding), wartet auf Bestätigung. */
    data class LatestFound(val target: String, val label: String, val entry: FolderEntry) : AutoBackupUi
}

class AutoBackupViewModel(
    private val store: AutoBackupStore,
    private val runner: AutoBackupRunner,
    private val scheduler: BackupScheduler,
    private val backup: BackupService,
    private val install: InstallStore,
    /** Gibt die dauerhafte Erlaubnis für einen nicht mehr genutzten Ordner zurück. */
    private val releaseFolder: (uri: String) -> Unit,
) : ViewModel() {

    val config: StateFlow<AutoBackupConfig> = store.config
    val ui = MutableStateFlow<AutoBackupUi>(AutoBackupUi.Idle)

    /** Die Anmeldung bei Google läuft ([busy]) oder wartet auf den Nutzer. */
    fun driveWorking(busy: Boolean) { ui.value = if (busy) AutoBackupUi.Working else AutoBackupUi.Idle }

    fun driveFailed(message: String) { ui.value = AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), message) }

    /** Google Drive ist verbunden: als Ziel einrichten oder im Onboarding nach der letzten Sicherung suchen. */
    fun driveConnected(forRestore: Boolean) {
        if (forRestore) findLatest(DRIVE_TARGET, DRIVE_LABEL) else setFolder(DRIVE_TARGET, DRIVE_LABEL)
    }

    /** Onboarding: Ordner mit vorhandenen Sicherungen gewählt. Er wird erst nach erfolgreicher Wiederherstellung als Ziel gespeichert. */
    fun restoreFromFolder(uri: String, label: String) = findLatest(uri, label)

    fun folderDenied() {
        ui.value = AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), tr("Auf diesen Ordner kann nicht dauerhaft zugegriffen werden. Bitte einen anderen Ordner wählen.", "This folder cannot be accessed permanently. Please choose another folder."))
    }

    /** Sucht die neueste automatische Sicherung am Ziel, ohne dort zu sichern (sonst wäre die leere Neuinstallation die neueste). */
    private fun findLatest(target: String, label: String) {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val newest = runner.listBackups(target).firstOrNull()
                if (newest == null) {
                    AutoBackupUi.Message(tr("Keine Sicherung gefunden", "No backup found"), tr("In „$label“ liegt keine automatische Sicherung von Stickpump. Du kannst die Einrichtung normal fortsetzen.", "“$label” contains no automatic Stickpump backup. You can continue the setup as usual."))
                } else {
                    AutoBackupUi.LatestFound(target, label, newest)
                }
            } catch (e: BackupException) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), tr("Die Sicherungen sind nicht erreichbar: ${e.message ?: e::class.simpleName}", "The backups cannot be reached: ${e.message ?: e::class.simpleName}"))
            }
        }
    }

    /** Stellt die gefundene Sicherung wieder her und behält das Ziel für künftige automatische Sicherungen. */
    fun restoreLatest(found: AutoBackupUi.LatestFound) {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val info = runner.restoreFrom(found.target, found.entry)
                releaseCurrent(except = found.target)
                store.setFolder(found.target, found.label)
                install.setHealthConsentPending(true)
                AutoBackupUi.Restored(
                    tr("Daten aus „${found.label}“ wiederhergestellt", "Data restored from “${found.label}”") + info.createdAt.takeIf { it.isNotBlank() }?.let { tr(" (Sicherung vom ${it.take(10)})", " (backup from ${it.take(10)})") }.orEmpty() +
                        tr(". Die automatische Sicherung läuft dorthin weiter. Die App startet jetzt neu.", ". Automatic backup continues there. The app restarts now."),
                )
            } catch (e: BackupException) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), tr("Wiederherstellung fehlgeschlagen: ${e.message ?: e::class.simpleName}", "Restore failed: ${e.message ?: e::class.simpleName}"))
            }
        }
    }

    fun setFolder(uri: String, label: String) {
        releaseCurrent(except = uri)
        store.setFolder(uri, label)
        scheduler.sync()
        backupNow()
    }

    fun removeFolder() {
        releaseCurrent(except = null)
        store.setFolder(null, null)
        scheduler.sync()
    }

    fun setInterval(interval: BackupInterval) {
        store.setInterval(interval)
        scheduler.sync()
    }

    fun setKeep(keep: Int) = store.setKeep(keep)

    fun backupNow() {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = when (val r = runner.run(force = true)) {
                is AutoBackupResult.Success -> AutoBackupUi.Message(tr("Sicherung", "Backup"), tr("Gesichert als ${r.fileName} (${r.bytes / 1024} KB).", "Saved as ${r.fileName} (${r.bytes / 1024} KB).") + if (r.deleted > 0) tr(" ${r.deleted} alte Sicherung(en) entfernt.", " ${r.deleted} old backup(s) removed.") else "")
                is AutoBackupResult.Failed -> AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), r.message)
                AutoBackupResult.NoFolder -> AutoBackupUi.Message(tr("Kein Ordner", "No folder"), tr("Bitte zuerst einen Sicherungsordner wählen.", "Please choose a backup folder first."))
                AutoBackupResult.NotDue -> AutoBackupUi.Idle
            }
        }
    }

    fun loadBackups() {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val entries = runner.listBackups()
                if (entries.isEmpty()) AutoBackupUi.Message(tr("Keine Sicherungen", "No backups"), tr("Im Ordner liegen noch keine automatischen Sicherungen (gymtracker-auto-…).", "The folder contains no automatic backups yet (gymtracker-auto-…).")) else AutoBackupUi.Choose(entries)
            } catch (e: BackupException) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), tr("Der Ordner ist nicht erreichbar: ${e.message ?: e::class.simpleName}", "The folder cannot be reached: ${e.message ?: e::class.simpleName}"))
            }
        }
    }

    fun restore(entry: FolderEntry) {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val info = runner.restoreFrom(entry)
                AutoBackupUi.Restored(
                    tr("Daten wiederhergestellt", "Data restored") + info.createdAt.takeIf { it.isNotBlank() }?.let { tr(" (Sicherung vom ${it.take(10)})", " (backup from ${it.take(10)})") }.orEmpty() +
                        tr(". Der vorherige Stand liegt als before-restore.zip im App-Speicher. Die App startet jetzt neu.", ". The previous state is saved as before-restore.zip in the app storage. The app restarts now."),
                )
            } catch (e: BackupException) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message(tr("Hat nicht geklappt", "That did not work"), tr("Wiederherstellung fehlgeschlagen: ${e.message ?: e::class.simpleName}", "Restore failed: ${e.message ?: e::class.simpleName}"))
            }
        }
    }

    fun dismiss() {
        if (ui.value !is AutoBackupUi.Restored && ui.value !is AutoBackupUi.Working) ui.value = AutoBackupUi.Idle
    }

    fun restartApp() = backup.restartApp()

    private fun releaseCurrent(except: String?) {
        val old = store.current.folderUri ?: return
        if (old != except && old != DRIVE_TARGET) releaseFolder(old)
    }
}
