package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.PickedFile
import de.gymtracker.ui.common.uri
import de.gymtracker.ui.common.VideoFiles
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.settings.SettingsStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Startet den Prozess neu, nachdem die Datenbank ersetzt wurde. In Tests ersetzbar. */
fun interface ProcessRestarter {
    fun restart()
}

/**
 * Sicherung und Wiederherstellung aller Nutzerdaten.
 *
 * Aufbau und Prüfung stehen in [BackupFormat]. Übungsbilder kommen aus den App-Assets. Eigene Videos liegen als Kopie
 * im App-Speicher ([VideoFiles]) und sind als `videos/<Name>` Teil der Sicherung. Videos aus älteren Versionen, die nur als
 * Verweis auf eine Datei des Geräts vorliegen, werden beim Sichern in den App-Speicher kopiert.
 */
class BackupManager(
    private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsStore,
    private val restarter: ProcessRestarter,
) : BackupService {
    override suspend fun export(target: PickedFile): BackupInfo =
        export(context.contentResolver.openOutputStream(target.uri, "wt") ?: throw BackupException(tr("Zieldatei konnte nicht geöffnet werden.", "The target file could not be opened.")))

    override suspend fun restore(source: PickedFile): BackupInfo =
        restore(context.contentResolver.openInputStream(source.uri) ?: throw BackupException(tr("Datei konnte nicht geöffnet werden.", "The file could not be opened.")))

    suspend fun export(out: OutputStream): BackupInfo = withContext(Dispatchers.IO) {
        val stamp = Clock.System.now().toString()
        val dbFile = context.getDatabasePath(GymDatabase.NAME)
        // Alle Änderungen aus dem WAL in die Hauptdatei schreiben, damit die Kopie vollständig ist.
        adoptVideos()
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val manifest = BackupFormat.manifest(appVersion(), BackupFormat.identityHash(current()), stamp)
        val counting = CountingOutputStream(out)
        ZipOutputStream(counting).use { zip ->
            zip.putNextEntry(ZipEntry(BackupFormat.ENTRY_MANIFEST)); zip.write(manifest.toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupFormat.ENTRY_DB)); dbFile.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupFormat.ENTRY_PREFS)); zip.write(BackupFormat.preferences(context::keyValueStore).toByteArray()); zip.closeEntry()
            // Bereits komprimierte Videos nur ablegen (STORED wäre schneller, braucht aber Größe und CRC vorab).
            usedVideos().forEach { file ->
                zip.putNextEntry(ZipEntry(BackupFormat.VIDEO_PREFIX + file.name)); file.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
        BackupInfo(stamp, appVersion(), counting.count)
    }

    /**
     * Prüft die Sicherung vollständig und ersetzt danach Datenbank und Einstellungen.
     * Vorher wird der aktuelle Stand als `before-restore.zip` im App-Speicher abgelegt.
     * Nach Erfolg ist die Datenbank geschlossen; die App muss über [restartApp] neu starten.
     */
    suspend fun restore(input: InputStream): BackupInfo = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore-staging").apply { deleteRecursively(); mkdirs() }
        try {
            val archive = readArchive(input, staging)
            val stagedVideos = File(staging, VideoFiles.DIR)
            verifyDatabase(archive.dbFile)
            migrateStaged(archive.dbFile)
            File(context.filesDir, BackupFormat.SAFETY_COPY).outputStream().use { export(it) }

            val target = context.getDatabasePath(GymDatabase.NAME)
            val incoming = File(target.parentFile, target.name + ".incoming")
            archive.dbFile.copyTo(incoming, overwrite = true)
            db.close()
            listOf("-wal", "-shm", "-journal").forEach { File(target.path + it).delete() }
            if (!target.delete() && target.exists()) throw BackupException(tr("Die bestehende Datenbank konnte nicht ersetzt werden.", "The existing database could not be replaced."))
            if (!incoming.renameTo(target)) {
                incoming.copyTo(target, overwrite = true)
                incoming.delete()
            }
            restoreVideos(stagedVideos)
            writePrefs(archive.contents.prefs)
            settings.reload()
            BackupInfo(archive.contents.createdAt, archive.contents.appVersion, archive.dbFile.length())
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Ältere Datenbankversion: Die Kopie wird vor dem Austausch mit Room und den echten Migrationen auf den
     * aktuellen Stand gebracht (Room prüft dabei das Schema). Schlägt das fehl, bleibt die bestehende Datenbank unberührt.
     */
    private fun migrateStaged(file: File) {
        val version = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { BackupFormat.version(query(it)) }
        if (version == GymDatabase.VERSION) return
        val migrated = androidx.room.Room.databaseBuilder(context, GymDatabase::class.java, file.absolutePath)
            .addMigrations(*de.gymtracker.data.db.ALL_MIGRATIONS)
            .build()
        try {
            val sdb = migrated.openHelper.writableDatabase
            sdb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } catch (e: Exception) {
            throw BackupException(tr("Die Sicherung (Datenbankversion $version) lässt sich nicht auf die aktuelle Version umstellen.", "The backup (database version $version) cannot be converted to the current version."), e)
        } finally {
            migrated.close()
            listOf("-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }
        }
    }

    override fun restartApp() = restarter.restart()

    // Lesen und Prüfen

    private class Archive(val dbFile: File, val contents: BackupFormat.Contents)

    private fun readArchive(input: InputStream, staging: File): Archive {
        var manifest: String? = null
        var prefs: String? = null
        var dbFile: File? = null
        val seen = mutableSetOf<String>()
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    BackupFormat.checkEntry(entry.name, seen)
                    if (BackupFormat.isVideoEntry(entry.name)) {
                        val f = File(File(staging, VideoFiles.DIR).apply { mkdirs() }, BackupFormat.videoFileName(entry.name))
                        f.outputStream().use { copyLimited(zip, it, BackupFormat.MAX_VIDEO_BYTES) }
                        continue
                    }
                    when (entry.name) {
                        BackupFormat.ENTRY_DB -> {
                            val f = File(staging, "incoming.db")
                            f.outputStream().use { copyLimited(zip, it, BackupFormat.MAX_DB_BYTES) }
                            dbFile = f
                        }
                        BackupFormat.ENTRY_MANIFEST -> manifest = readLimited(zip)
                        BackupFormat.ENTRY_PREFS -> prefs = readLimited(zip)
                    }
                }
            }
        } catch (e: java.io.IOException) {
            throw BackupException(tr("Die Datei ist keine gültige Sicherung (ZIP beschädigt).", "The file is not a valid backup (ZIP damaged)."), e)
        }
        val contents = BackupFormat.read(manifest, prefs, hasDatabase = dbFile != null)
        return Archive(checkNotNull(dbFile), contents)
    }

    private fun verifyDatabase(file: File) {
        BackupFormat.checkHeader(file.inputStream().use { input -> ByteArray(16).let { it.copyOf(input.read(it).coerceAtLeast(0)) } })
        val opened = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException(tr("Die Datenbank in der Sicherung lässt sich nicht öffnen.", "The database in the backup cannot be opened."), e)
        }
        try {
            BackupFormat.checkDatabase(query(opened), current())
        } catch (e: android.database.SQLException) {
            throw BackupException(tr("Die Datenbank in der Sicherung ist beschädigt.", "The database in the backup is damaged."), e)
        } finally {
            opened.close()
        }
    }

    private fun current() = BackupFormat.Query { sql -> db.openHelper.readableDatabase.query(sql).use(::firstColumn) }
    private fun query(d: SQLiteDatabase) = BackupFormat.Query { sql -> d.rawQuery(sql, null).use(::firstColumn) }
    private fun firstColumn(c: Cursor): List<String?> = buildList { while (c.moveToNext()) add(c.getString(0)) }

    // Videos

    /**
     * Videos, die nur als Verweis auf eine Datei des Geräts vorliegen (Versionen bis 5.1.3), werden in den App-Speicher kopiert
     * und die Übung zeigt danach auf die Kopie. Ist die Datei nicht mehr lesbar, bleibt der Verweis, und die Sicherung enthält das Video nicht.
     */
    private suspend fun adoptVideos() {
        val dao = db.exerciseDao()
        dao.videoUris().distinct().filter { it.startsWith("content://") && VideoFiles.file(context, it) == null }.forEach { old ->
            val copy = VideoFiles.copyIn(context, android.net.Uri.parse(old)) ?: return@forEach
            dao.replaceVideoUri(old, copy)
        }
    }

    /** Dateien der Videos, die eine Übung nutzt und die es noch gibt. */
    private suspend fun usedVideos(): List<File> =
        db.exerciseDao().videoUris().distinct().mapNotNull { VideoFiles.file(context, it) }.filter { it.isFile }

    /** Legt die gesicherten Videos neben die vorhandenen. Namen sind UUIDs, es überschreibt also nichts Fremdes. */
    private fun restoreVideos(staged: File) {
        val files = staged.listFiles()?.filter { it.isFile } ?: return
        val dir = VideoFiles.dir(context).apply { mkdirs() }
        files.forEach { f -> f.copyTo(File(dir, f.name), overwrite = true) }
    }

    // Einstellungen

    private fun writePrefs(values: Map<String, Map<String, Any>>) {
        BackupFormat.writePreferences(values, context::keyValueStore)
        // Wartet, bis die Dateien geschrieben sind, weil der Prozess direkt danach endet.
        values.keys.forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().commit() }
    }

    // Hilfen

    private fun appVersion(): String = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun readLimited(zip: ZipInputStream): String =
        java.io.ByteArrayOutputStream().also { copyLimited(zip, it, BackupFormat.MAX_JSON_BYTES) }.toString("UTF-8")

    private fun copyLimited(from: InputStream, to: OutputStream, max: Long) {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = from.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw BackupException(tr("Die Sicherung ist größer als erlaubt.", "The backup is larger than allowed."))
            to.write(buf, 0, n)
        }
    }

    private class CountingOutputStream(private val inner: OutputStream) : OutputStream() {
        var count = 0L
        override fun write(b: Int) { inner.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { inner.write(b, off, len); count += len }
        override fun flush() = inner.flush()
        override fun close() = inner.close()
    }
}
