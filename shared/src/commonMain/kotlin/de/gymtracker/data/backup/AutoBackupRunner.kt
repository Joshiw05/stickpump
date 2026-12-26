package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr

import de.gymtracker.core.backup.AutoBackupPlanner
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

sealed interface AutoBackupResult {
    data object NoFolder : AutoBackupResult
    data object NotDue : AutoBackupResult
    data class Success(val fileName: String, val bytes: Long, val deleted: Int) : AutoBackupResult
    data class Failed(val message: String) : AutoBackupResult
}

/**
 * Führt die automatische Sicherung in den gewählten Ordner aus, räumt alte Sicherungen auf und stellt aus dem Ordner wieder her.
 * Die ZIP-Erzeugung und die strenge Prüfung beim Wiederherstellen liegen im [BackupService] der Plattform.
 */
class AutoBackupRunner(
    private val store: AutoBackupStore,
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val folderOf: (String) -> BackupFolder,
) {
    private val lock = Mutex()

    /** [force] ignoriert das Intervall (Jetzt sichern, nach dem Training). */
    suspend fun run(force: Boolean): AutoBackupResult = lock.withLock {
        val config = store.current
        val uri = config.folderUri ?: return AutoBackupResult.NoFolder
        val now = nowMs()
        if (!force && !AutoBackupPlanner.isDue(config.lastSuccessMs, now, config.interval)) return AutoBackupResult.NotDue
        var created: FolderEntry? = null
        val folder = folderOf(uri)
        try {
            val name = AutoBackupPlanner.fileName(Instant.fromEpochMilliseconds(now).toLocalDateTime(zone()))
            val entry = folder.create(name).also { created = it }
            val info = folder.export(entry)
            val deleted = rotate(folder, config.keep)
            store.recordSuccess(now)
            AutoBackupResult.Success(entry.name, info.bytes, deleted)
        } catch (e: Exception) {
            // Unvollständige Datei nicht liegen lassen, sonst könnte sie später als Sicherung erscheinen.
            created?.let { runCatching { folder.delete(it) } }
            val message = (e as? BackupException)?.message ?: tr("Automatische Sicherung fehlgeschlagen: ${e.message ?: e::class.simpleName}", "Automatic backup failed: ${e.message ?: e::class.simpleName}")
            store.recordError(message)
            AutoBackupResult.Failed(message)
        }
    }

    private suspend fun rotate(folder: BackupFolder, keep: Int): Int {
        val entries = folder.list()
        val doomed = AutoBackupPlanner.filesToDelete(entries.map { it.name }, keep).toSet()
        var deleted = 0
        // Löschen darf die frische Sicherung nicht gefährden; Fehler hier sind nicht fatal.
        entries.filter { it.name in doomed }.forEach { if (runCatching { folder.delete(it) }.isSuccess) deleted++ }
        return deleted
    }

    /** Vorhandene automatische Sicherungen im Ordner, neueste zuerst. */
    suspend fun listBackups(): List<FolderEntry> =
        listBackups(store.current.folderUri ?: throw BackupException(tr("Kein Sicherungsordner gewählt.", "No backup folder selected.")))

    /** Wie [listBackups], aber für ein Ziel, das (noch) nicht eingerichtet ist, z. B. beim Wiederherstellen im Onboarding. */
    suspend fun listBackups(uri: String, includeManual: Boolean = false): List<FolderEntry> {
        val byName = folderOf(uri).list().filter { AutoBackupPlanner.isAutoBackup(it.name) || (includeManual && AutoBackupPlanner.isManualBackup(it.name)) }.associateBy { it.name }
        val names = byName.keys.toList()
        return (if (includeManual) AutoBackupPlanner.restorableNewestFirst(names) else AutoBackupPlanner.newestFirst(names)).mapNotNull { byName[it] }
    }

    /** Stellt aus einer Sicherung im Ordner wieder her (strenge Prüfung und before-restore.zip im [BackupService]). */
    suspend fun restoreFrom(entry: FolderEntry): BackupInfo =
        restoreFrom(store.current.folderUri ?: throw BackupException(tr("Kein Sicherungsordner gewählt.", "No backup folder selected.")), entry)

    suspend fun restoreFrom(uri: String, entry: FolderEntry): BackupInfo = lock.withLock {
        folderOf(uri).restore(entry)
    }
}
