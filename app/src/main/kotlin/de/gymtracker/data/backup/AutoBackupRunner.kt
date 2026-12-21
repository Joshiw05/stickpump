package de.gymtracker.data.backup

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.backup.AutoBackupPlanner
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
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
 * Die ZIP-Erzeugung und die strenge Prüfung beim Wiederherstellen liegen unverändert im [BackupManager].
 */
@Singleton
class AutoBackupRunner internal constructor(
    private val store: AutoBackupStore,
    private val folderOf: (String) -> BackupFolder,
    private val exporter: suspend (OutputStream) -> BackupInfo,
    private val restorer: suspend (InputStream) -> BackupInfo,
    private val nowMs: () -> Long,
    private val zone: () -> TimeZone,
) {
    @Inject
    constructor(store: AutoBackupStore, backup: BackupManager, drive: DriveAuth, @ApplicationContext context: Context) : this(
        store = store,
        folderOf = {
            if (it == DriveBackupFolder.STORE_ID) DriveBackupFolder(drive, cacheDir = context.cacheDir) else SafBackupFolder(context, Uri.parse(it))
        },
        exporter = { backup.export(it) },
        restorer = { backup.restore(it) },
        nowMs = { System.currentTimeMillis() },
        zone = { TimeZone.currentSystemDefault() },
    )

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
            val info = folder.openForWrite(entry).use { exporter(it) }
            val deleted = rotate(folder, config.keep)
            store.recordSuccess(now)
            AutoBackupResult.Success(entry.name, info.bytes, deleted)
        } catch (e: Exception) {
            // Unvollständige Datei nicht liegen lassen, sonst könnte sie später als Sicherung erscheinen.
            created?.let { runCatching { folder.delete(it) } }
            val message = (e as? BackupException)?.message ?: "Automatische Sicherung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}"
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
        listBackups(store.current.folderUri ?: throw BackupException("Kein Sicherungsordner gewählt."))

    /** Wie [listBackups], aber für ein Ziel, das (noch) nicht eingerichtet ist, z. B. beim Wiederherstellen im Onboarding. */
    suspend fun listBackups(uri: String): List<FolderEntry> {
        val byName = folderOf(uri).list().filter { AutoBackupPlanner.isAutoBackup(it.name) }.associateBy { it.name }
        return AutoBackupPlanner.newestFirst(byName.keys.toList()).mapNotNull { byName[it] }
    }

    /** Stellt aus einer Sicherung im Ordner wieder her (strenge Prüfung und before-restore.zip im [BackupManager]). */
    suspend fun restoreFrom(entry: FolderEntry): BackupInfo =
        restoreFrom(store.current.folderUri ?: throw BackupException("Kein Sicherungsordner gewählt."), entry)

    suspend fun restoreFrom(uri: String, entry: FolderEntry): BackupInfo = lock.withLock {
        folderOf(uri).openForRead(entry).use { restorer(it) }
    }
}
