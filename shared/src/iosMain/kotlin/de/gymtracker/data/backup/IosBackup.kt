@file:OptIn(ExperimentalForeignApi::class)

package de.gymtracker.data.backup

import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.gymDatabasePath
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.ui.common.ExportFile
import de.gymtracker.ui.common.ImportFile
import de.gymtracker.ui.common.PickedFile
import kotlin.time.Clock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** Sicherung und Wiederherstellung unter iOS. Aufbau und Prüfung wie unter Android, siehe [BackupFormat]. */
internal class IosBackup(
    private val db: GymDatabase,
    private val settings: SettingsStore,
    private val prefs: (name: String) -> KeyValueStore,
    private val appVersion: String,
    private val dbPath: String = gymDatabasePath(),
    private val onRestart: () -> Unit,
) : BackupService {
    private val driver = BundledSQLiteDriver()
    private val files = NSFileManager.defaultManager

    override suspend fun export(target: PickedFile): BackupInfo? {
        var info: BackupInfo? = null
        val saved = (target as ExportFile).save { info = exportTo(it) }
        return info.takeIf { saved }
    }

    override suspend fun restore(source: PickedFile): BackupInfo =
        restoreFrom((source as ImportFile).url.path ?: throw BackupException("Datei konnte nicht geöffnet werden."))

    override fun restartApp() = onRestart()

    override val restartsProcess: Boolean get() = false

    suspend fun exportTo(path: String): BackupInfo = withContext(Dispatchers.IO) {
        val stamp = Clock.System.now().toString()
        withTempFile { copy ->
            // Schreibt den vollständigen Stand samt WAL in eine einzelne neue Datei.
            val hash = open(dbPath) { it.execSQL("VACUUM INTO '$copy'"); BackupFormat.identityHash(query(it)) }
            val zip = zip(
                listOf(
                    BackupFormat.ENTRY_MANIFEST to BackupFormat.manifest(appVersion, hash, stamp).encodeToByteArray(),
                    BackupFormat.ENTRY_DB to read(copy),
                    BackupFormat.ENTRY_PREFS to BackupFormat.preferences(prefs).encodeToByteArray(),
                ),
            )
            write(path, zip)
            BackupInfo(stamp, appVersion, zip.size.toLong())
        }
    }

    /**
     * Prüft die Sicherung vollständig und ersetzt danach Datenbank und Einstellungen. Vorher landet der aktuelle Stand
     * als `before-restore.zip` neben der Datenbank. Danach ist die Datenbank geschlossen, [restartApp] öffnet sie neu.
     */
    suspend fun restoreFrom(path: String): BackupInfo = withContext(Dispatchers.IO) {
        val seen = mutableSetOf<String>()
        val entries = unzip(read(path)) { name ->
            BackupFormat.checkEntry(name, seen)
            if (name == BackupFormat.ENTRY_DB) BackupFormat.MAX_DB_BYTES else BackupFormat.MAX_JSON_BYTES
        }
        val contents = BackupFormat.read(
            entries[BackupFormat.ENTRY_MANIFEST]?.decodeToString(), entries[BackupFormat.ENTRY_PREFS]?.decodeToString(),
            hasDatabase = BackupFormat.ENTRY_DB in entries,
        )
        val incoming = entries.getValue(BackupFormat.ENTRY_DB)
        BackupFormat.checkHeader(incoming)
        withTempFile { staged ->
            write(staged, incoming)
            try {
                open(dbPath) { own -> open(staged) { BackupFormat.checkDatabase(query(it), query(own)) } }
            } catch (e: SQLiteException) {
                throw BackupException("Die Datenbank in der Sicherung ist beschädigt.", e)
            }
            migrate(staged)
            exportTo(dbPath.substringBeforeLast('/') + "/" + BackupFormat.SAFETY_COPY)

            db.close()
            SIDE_FILES.forEach { files.removeItemAtPath(dbPath + it, null) }
            // Schreibt erst eine Hilfsdatei und tauscht sie dann aus, ein Abbruch lässt die alte Datenbank stehen.
            write(dbPath, read(staged))
        }
        BackupFormat.writePreferences(contents.prefs, prefs)
        settings.reload()
        BackupInfo(contents.createdAt, contents.appVersion, incoming.size.toLong())
    }

    /** Bringt die Kopie mit Room und den echten Migrationen auf den aktuellen Stand und führt ihr WAL zusammen. */
    private suspend fun migrate(path: String) {
        val version = open(path) { BackupFormat.version(query(it)) }
        val copy = openGymDatabase(path)
        try {
            copy.useWriterConnection { c -> c.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() } }
        } catch (e: Exception) {
            throw BackupException("Die Sicherung (Datenbankversion $version) lässt sich nicht auf die aktuelle Version umstellen.", e)
        } finally {
            copy.close()
        }
    }

    private inline fun <R> open(path: String, block: (SQLiteConnection) -> R): R {
        val connection = driver.open(path)
        try { return block(connection) } finally { connection.close() }
    }

    private fun query(c: SQLiteConnection) = BackupFormat.Query { sql ->
        c.prepare(sql).use { s -> buildList { while (s.step()) add(if (s.isNull(0)) null else s.getText(0)) } }
    }

    private inline fun <R> withTempFile(block: (path: String) -> R): R {
        val path = NSTemporaryDirectory() + NSUUID().UUIDString + ".db"
        try { return block(path) } finally { (SIDE_FILES + "").forEach { files.removeItemAtPath(path + it, null) } }
    }

    private fun read(path: String): ByteArray {
        val data = NSData.dataWithContentsOfFile(path) ?: throw BackupException("Datei konnte nicht geöffnet werden.")
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return bytes
    }

    private fun write(path: String, bytes: ByteArray) {
        val ok = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()).writeToFile(path, atomically = true) }
        if (!ok) throw BackupException("Datei konnte nicht geschrieben werden.")
    }

    private companion object { val SIDE_FILES = listOf("-wal", "-shm", "-journal") }
}
