package de.gymtracker.data.backup

import de.gymtracker.ui.common.PickedFile
import de.gymtracker.ui.common.uri
import android.content.Context
import android.database.sqlite.SQLiteDatabase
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
import org.json.JSONObject

/** Startet den Prozess neu, nachdem die Datenbank ersetzt wurde. In Tests ersetzbar. */
fun interface ProcessRestarter {
    fun restart()
}

/**
 * Sicherung und Wiederherstellung aller Nutzerdaten.
 *
 * Eine Sicherung ist eine ZIP-Datei mit `manifest.json`, `gymtracker.db` (Room-Datenbank nach WAL-Checkpoint)
 * und `preferences.json` (Einstellungen und Profil). Übungsbilder und -videos stammen aus den App-Assets oder
 * sind Links bzw. Content-URIs; die verlinkten Dateien selbst sind nicht Teil der Sicherung.
 */
class BackupManager(
    private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsStore,
    private val restarter: ProcessRestarter,
) : BackupService {
    override suspend fun export(target: PickedFile): BackupInfo =
        export(context.contentResolver.openOutputStream(target.uri, "wt") ?: throw BackupException("Zieldatei konnte nicht geöffnet werden."))

    override suspend fun restore(source: PickedFile): BackupInfo =
        restore(context.contentResolver.openInputStream(source.uri) ?: throw BackupException("Datei konnte nicht geöffnet werden."))

    suspend fun export(out: OutputStream): BackupInfo = withContext(Dispatchers.IO) {
        val stamp = Clock.System.now().toString()
        val dbFile = context.getDatabasePath(GymDatabase.NAME)
        // Alle Änderungen aus dem WAL in die Hauptdatei schreiben, damit die Kopie vollständig ist.
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val manifest = JSONObject()
            .put("format", FORMAT)
            .put("app", context.packageName)
            .put("appVersion", appVersion())
            .put("dbVersion", GymDatabase.VERSION)
            .put("identityHash", identityHash(db.openHelper.readableDatabase))
            .put("createdAt", stamp)
        val counting = CountingOutputStream(out)
        ZipOutputStream(counting).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY_MANIFEST)); zip.write(manifest.toString(2).toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry(ENTRY_DB)); dbFile.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            zip.putNextEntry(ZipEntry(ENTRY_PREFS)); zip.write(readPrefs().toString(2).toByteArray()); zip.closeEntry()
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
            verifyDatabase(archive.dbFile)
            migrateStaged(archive.dbFile)
            File(context.filesDir, SAFETY_COPY).outputStream().use { export(it) }

            val target = context.getDatabasePath(GymDatabase.NAME)
            val incoming = File(target.parentFile, target.name + ".incoming")
            archive.dbFile.copyTo(incoming, overwrite = true)
            db.close()
            listOf("-wal", "-shm", "-journal").forEach { File(target.path + it).delete() }
            if (!target.delete() && target.exists()) throw BackupException("Die bestehende Datenbank konnte nicht ersetzt werden.")
            if (!incoming.renameTo(target)) {
                incoming.copyTo(target, overwrite = true)
                incoming.delete()
            }
            writePrefs(archive.prefs)
            settings.reload()
            BackupInfo(archive.createdAt, archive.appVersion, archive.dbFile.length())
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Ältere Datenbankversion: Die Kopie wird vor dem Austausch mit Room und den echten Migrationen auf den
     * aktuellen Stand gebracht (Room prüft dabei das Schema). Schlägt das fehl, bleibt die bestehende Datenbank unberührt.
     */
    private fun migrateStaged(file: File) {
        val version = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            d.rawQuery("PRAGMA user_version", null).use { if (it.moveToFirst()) it.getInt(0) else -1 }
        }
        if (version == GymDatabase.VERSION) return
        val migrated = androidx.room.Room.databaseBuilder(context, GymDatabase::class.java, file.absolutePath)
            .addMigrations(*de.gymtracker.data.db.ALL_MIGRATIONS)
            .build()
        try {
            val sdb = migrated.openHelper.writableDatabase
            sdb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } catch (e: Exception) {
            throw BackupException("Die Sicherung (Datenbankversion $version) lässt sich nicht auf die aktuelle Version umstellen.", e)
        } finally {
            migrated.close()
            listOf("-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }
        }
    }

    override fun restartApp() = restarter.restart()

    // Lesen und Prüfen

    private class Archive(val dbFile: File, val prefs: Map<String, Map<String, Any>>, val createdAt: String, val appVersion: String)

    private fun readArchive(input: InputStream, staging: File): Archive {
        var manifest: JSONObject? = null
        var prefs: JSONObject? = null
        var dbFile: File? = null
        val seen = mutableSetOf<String>()
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (name !in ALLOWED_ENTRIES) throw BackupException("Unerwarteter Eintrag in der Sicherung: $name")
                    if (!seen.add(name)) throw BackupException("Eintrag doppelt in der Sicherung: $name")
                    when (name) {
                        ENTRY_DB -> {
                            val f = File(staging, "incoming.db")
                            f.outputStream().use { copyLimited(zip, it, MAX_DB_BYTES) }
                            dbFile = f
                        }
                        ENTRY_MANIFEST -> manifest = parseJson(readLimited(zip, MAX_JSON_BYTES), name)
                        ENTRY_PREFS -> prefs = parseJson(readLimited(zip, MAX_JSON_BYTES), name)
                    }
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: java.io.IOException) {
            throw BackupException("Die Datei ist keine gültige Sicherung (ZIP beschädigt).", e)
        }
        val m = manifest ?: throw BackupException("Die Datei ist keine Stickpump-Sicherung (manifest.json fehlt).")
        val db = dbFile ?: throw BackupException("In der Sicherung fehlt die Datenbank.")
        if (m.optInt("format", -1) != FORMAT || m.optString("app") != context.packageName) {
            throw BackupException("Die Datei stammt nicht aus dieser App oder hat ein unbekanntes Format.")
        }
        val dbVersion = m.optInt("dbVersion", -1)
        if (dbVersion > GymDatabase.VERSION) throw BackupException("Die Sicherung stammt aus einer neueren App-Version. Bitte zuerst die App aktualisieren.")
        if (dbVersion != GymDatabase.VERSION && dbVersion !in LEGACY_IDENTITY_HASHES) throw BackupException("Die Sicherung hat eine nicht unterstützte Datenbankversion ($dbVersion).")
        return Archive(db, validatePrefs(prefs), m.optString("createdAt"), m.optString("appVersion"))
    }

    private fun verifyDatabase(file: File) {
        val header = ByteArray(16)
        file.inputStream().use { if (it.read(header) != 16) throw BackupException("Die Datenbank in der Sicherung ist leer oder beschädigt.") }
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") throw BackupException("Die Datenbank in der Sicherung ist keine SQLite-Datei.")
        val own = db.openHelper.readableDatabase
        val expectedTables = tableNames(own)
        val expectedHash = identityHash(own)
        val opened = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException("Die Datenbank in der Sicherung lässt sich nicht öffnen.", e)
        }
        try {
            checkOpened(opened, expectedTables, expectedHash)
        } catch (e: android.database.SQLException) {
            throw BackupException("Die Datenbank in der Sicherung ist beschädigt.", e)
        } finally {
            opened.close()
        }
    }

    private fun checkOpened(d: SQLiteDatabase, expectedTables: Set<String>, expectedHash: String?) {
        run {
            val check = d.rawQuery("PRAGMA integrity_check", null).use { if (it.moveToFirst()) it.getString(0) else "leer" }
            if (check != "ok") throw BackupException("Die Datenbank in der Sicherung ist beschädigt ($check).")
            val version = d.rawQuery("PRAGMA user_version", null).use { if (it.moveToFirst()) it.getInt(0) else -1 }
            if (version != GymDatabase.VERSION && version !in LEGACY_IDENTITY_HASHES) {
                throw BackupException("Die Datenbankversion der Sicherung ($version) passt nicht zu dieser App (${GymDatabase.VERSION}).")
            }
            // Ältere Sicherungen: Tabellen, die erst später dazukamen, dürfen fehlen; das Schema muss exakt dem
            // bekannten Stand dieser Version entsprechen. Die Migration passiert danach auf der Kopie (migrateStaged).
            val older = version != GymDatabase.VERSION
            val allowedMissing = TABLE_ADDED_IN.filterValues { it > version }.keys
            val missing = expectedTables - allowedMissing - tableNames(d)
            if (missing.isNotEmpty()) throw BackupException("In der Sicherung fehlen Tabellen: ${missing.sorted().joinToString()}")
            val hashOk = if (older) identityHash(d) == LEGACY_IDENTITY_HASHES[version] else identityHash(d) == expectedHash
            if (!hashOk) throw BackupException("Das Datenbankschema der Sicherung passt nicht zu dieser App.")
        }
    }

    private fun tableNames(d: androidx.sqlite.db.SupportSQLiteDatabase): Set<String> =
        d.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { it.startsWith("sqlite_") || it.startsWith("android_") || it == "room_master_table" }.toSet()

    private fun tableNames(d: SQLiteDatabase): Set<String> =
        d.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { it.startsWith("sqlite_") || it.startsWith("android_") || it == "room_master_table" }.toSet()

    private fun identityHash(d: androidx.sqlite.db.SupportSQLiteDatabase): String? =
        d.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { if (it.moveToFirst()) it.getString(0) else null }

    private fun identityHash(d: SQLiteDatabase): String? = try {
        d.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42", null).use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) {
        null
    }

    // Einstellungen

    private fun readPrefs(): JSONObject {
        val root = JSONObject()
        PREF_SCHEMA.forEach { (file, keys) ->
            val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            val obj = JSONObject()
            keys.forEach { (key, type) ->
                if (prefs.contains(key)) when (type) {
                    PrefType.STRING -> obj.put(key, prefs.getString(key, null))
                    PrefType.INT -> obj.put(key, prefs.getInt(key, 0))
                    PrefType.FLOAT -> obj.put(key, prefs.getFloat(key, 0f).toDouble())
                }
            }
            root.put(file, obj)
        }
        return root
    }

    /** Übernimmt nur bekannte Schlüssel mit passendem Typ; alles andere wird ignoriert. */
    private fun validatePrefs(json: JSONObject?): Map<String, Map<String, Any>> {
        val result = mutableMapOf<String, Map<String, Any>>()
        PREF_SCHEMA.forEach { (file, keys) ->
            val obj = json?.optJSONObject(file) ?: return@forEach
            val values = mutableMapOf<String, Any>()
            keys.forEach { (key, type) ->
                if (!obj.has(key) || obj.isNull(key)) return@forEach
                when (type) {
                    PrefType.STRING -> (obj.get(key) as? String)?.takeIf { it.length <= MAX_PREF_STRING }?.let { values[key] = it }
                    PrefType.INT -> (obj.get(key) as? Int)?.let { values[key] = it }
                    PrefType.FLOAT -> (obj.get(key) as? Number)?.toFloat()?.takeIf { it.isFinite() }?.let { values[key] = it }
                }
            }
            result[file] = values
        }
        return result
    }

    private fun writePrefs(values: Map<String, Map<String, Any>>) {
        PREF_SCHEMA.keys.forEach { file ->
            val edit = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear()
            values[file].orEmpty().forEach { (k, v) ->
                when (v) {
                    is String -> edit.putString(k, v)
                    is Int -> edit.putInt(k, v)
                    is Float -> edit.putFloat(k, v)
                }
            }
            edit.commit()
        }
    }

    // Hilfen

    private fun appVersion(): String = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun parseJson(bytes: ByteArray, name: String): JSONObject =
        try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (e: Exception) { throw BackupException("$name in der Sicherung ist ungültig.", e) }

    private fun readLimited(zip: ZipInputStream, max: Long): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        copyLimited(zip, buf, max)
        return buf.toByteArray()
    }

    private fun copyLimited(from: InputStream, to: OutputStream, max: Long) {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = from.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw BackupException("Die Sicherung ist größer als erlaubt.")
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

    private enum class PrefType { STRING, INT, FLOAT }

    companion object {
        const val FORMAT = 1
        const val ENTRY_MANIFEST = "manifest.json"
        const val ENTRY_DB = "gymtracker.db"
        const val ENTRY_PREFS = "preferences.json"
        const val SAFETY_COPY = "before-restore.zip"
        private val ALLOWED_ENTRIES = setOf(ENTRY_MANIFEST, ENTRY_DB, ENTRY_PREFS)
        /** Room-Identity-Hash je älterer Datenbankversion (aus app/schemas/<version>.json), erlaubt ein Wiederherstellen mit Migration. */
        private val LEGACY_IDENTITY_HASHES = mapOf(
            1 to "87c882c9e63777385124da06027a61a4",
            2 to "023486d5d2f35868ac6b0311fc0684bc",
            3 to "8126577b1580d77ffe066b277050cf46",
            4 to "8126577b1580d77ffe066b277050cf46",
            5 to "d278f6468fca95607e3f8ef7c7a0c68d",
        )

        /** Tabellen mit der Version, in der sie hinzukamen. In älteren Sicherungen dürfen sie fehlen. */
        private val TABLE_ADDED_IN = mapOf("body_metric" to 2, "food_entry" to 6, "custom_food" to 6, "calorie_target" to 6)
        private const val MAX_DB_BYTES = 512L * 1024 * 1024
        private const val MAX_JSON_BYTES = 1L * 1024 * 1024
        private const val MAX_PREF_STRING = 8_192

        private val PREF_SCHEMA: Map<String, Map<String, PrefType>> = mapOf(
            SettingsStore.PREFS to mapOf(
                "unit" to PrefType.STRING,
                "restSeconds" to PrefType.INT,
                "warmupRestSeconds" to PrefType.INT,
                "secondaryWeight" to PrefType.FLOAT,
                "landmarks" to PrefType.STRING,
                "startArea" to PrefType.STRING,
            ),
            "profile" to mapOf(
                "bodyWeightKg" to PrefType.FLOAT,
                "sex" to PrefType.STRING,
                "heightCm" to PrefType.FLOAT,
                "birthYear" to PrefType.INT,
                "activity" to PrefType.STRING,
                "trainingsPerWeek" to PrefType.INT,
            ),
            de.gymtracker.data.body.BodyAnalysisStore.PREFS to mapOf(
                de.gymtracker.data.body.BodyAnalysisStore.KEY_PHASES to PrefType.STRING,
                de.gymtracker.data.body.BodyAnalysisStore.KEY_CENTER to PrefType.FLOAT,
                de.gymtracker.data.body.BodyAnalysisStore.KEY_TOLERANCE to PrefType.FLOAT,
            ),
        )
    }
}
