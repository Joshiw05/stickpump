package de.gymtracker.ui.settings

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.Identity
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.data.backup.AutoBackupConfig
import de.gymtracker.data.backup.AutoBackupResult
import de.gymtracker.data.backup.AutoBackupRunner
import de.gymtracker.data.backup.AutoBackupScheduler
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.data.backup.BackupException
import de.gymtracker.data.backup.BackupManager
import de.gymtracker.data.backup.DriveAuth
import de.gymtracker.data.backup.DriveBackupFolder
import de.gymtracker.data.backup.FolderEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AutoBackupUi {
    data object Idle : AutoBackupUi
    data object Working : AutoBackupUi
    data class Message(val title: String, val text: String) : AutoBackupUi
    data class Choose(val entries: List<FolderEntry>) : AutoBackupUi
    data class Restored(val text: String) : AutoBackupUi
}

@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    private val store: AutoBackupStore,
    private val runner: AutoBackupRunner,
    private val scheduler: AutoBackupScheduler,
    private val backup: BackupManager,
    private val drive: DriveAuth,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val config: StateFlow<AutoBackupConfig> = store.config
    val ui = MutableStateFlow<AutoBackupUi>(AutoBackupUi.Idle)

    /** Zustimmungsdialog von Google, den die Oberfläche startet. */
    val driveConsent = MutableStateFlow<IntentSender?>(null)

    /** Optional: verbindet die App direkt mit Google Drive (versteckter App-Ordner). Ohne Aufruf bleibt die App komplett offline. */
    fun connectDrive() {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            try {
                val result = drive.authorize()
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    ui.value = AutoBackupUi.Idle
                    driveConsent.value = pending.intentSender
                } else {
                    finishDriveSetup()
                }
            } catch (e: Exception) {
                ui.value = AutoBackupUi.Message("Hat nicht geklappt", e.message ?: "Anmeldung bei Google fehlgeschlagen.")
            }
        }
    }

    fun onDriveConsentLaunched() { driveConsent.value = null }

    fun onDriveConsentResult(data: Intent?) {
        try {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            if (result.accessToken == null) throw BackupException("Zugriff auf Google Drive wurde nicht erteilt.")
            finishDriveSetup()
        } catch (e: Exception) {
            ui.value = AutoBackupUi.Message("Hat nicht geklappt", e.message ?: "Zugriff auf Google Drive wurde nicht erteilt.")
        }
    }

    private fun finishDriveSetup() {
        releaseCurrent(except = DriveBackupFolder.STORE_ID)
        store.setFolder(DriveBackupFolder.STORE_ID, DriveBackupFolder.LABEL)
        scheduler.sync()
        backupNow()
    }

    /** Ordner gewählt: dauerhafte Berechtigung sichern und Planung aktualisieren. */
    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            ui.value = AutoBackupUi.Message("Hat nicht geklappt", "Für diesen Ordner kann keine dauerhafte Berechtigung vergeben werden. Bitte einen anderen Ordner wählen.")
            return
        }
        releaseCurrent(except = uri.toString())
        store.setFolder(uri.toString(), label(uri))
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
                is AutoBackupResult.Success -> AutoBackupUi.Message("Sicherung", "Gesichert als ${r.fileName} (${r.bytes / 1024} KB)." + if (r.deleted > 0) " ${r.deleted} alte Sicherung(en) entfernt." else "")
                is AutoBackupResult.Failed -> AutoBackupUi.Message("Hat nicht geklappt", r.message)
                AutoBackupResult.NoFolder -> AutoBackupUi.Message("Kein Ordner", "Bitte zuerst einen Sicherungsordner wählen.")
                AutoBackupResult.NotDue -> AutoBackupUi.Idle
            }
        }
    }

    fun loadBackups() {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val entries = runner.listBackups()
                if (entries.isEmpty()) AutoBackupUi.Message("Keine Sicherungen", "Im Ordner liegen noch keine automatischen Sicherungen (gymtracker-auto-…).") else AutoBackupUi.Choose(entries)
            } catch (e: BackupException) {
                AutoBackupUi.Message("Hat nicht geklappt", e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message("Hat nicht geklappt", "Der Ordner ist nicht erreichbar: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun restore(entry: FolderEntry) {
        ui.value = AutoBackupUi.Working
        viewModelScope.launch {
            ui.value = try {
                val info = runner.restoreFrom(entry)
                AutoBackupUi.Restored(
                    "Daten wiederhergestellt" + info.createdAt.takeIf { it.isNotBlank() }?.let { " (Sicherung vom ${it.take(10)})" }.orEmpty() +
                        ". Der vorherige Stand liegt als before-restore.zip im App-Speicher. Die App startet jetzt neu.",
                )
            } catch (e: BackupException) {
                AutoBackupUi.Message("Hat nicht geklappt", e.message.orEmpty())
            } catch (e: Exception) {
                AutoBackupUi.Message("Hat nicht geklappt", "Wiederherstellung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun dismiss() {
        if (ui.value !is AutoBackupUi.Restored && ui.value !is AutoBackupUi.Working) ui.value = AutoBackupUi.Idle
    }

    fun restartApp() = backup.restartApp()

    private fun releaseCurrent(except: String?) {
        val old = store.current.folderUri ?: return
        if (old == except || old == DriveBackupFolder.STORE_ID) return
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    /** Lesbarer Ordnername, z. B. "Backups" oder "primary:Documents/GymTracker". */
    private fun label(uri: Uri): String =
        runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()?.substringAfter(':')?.ifBlank { null } ?: uri.lastPathSegment.orEmpty()
}
