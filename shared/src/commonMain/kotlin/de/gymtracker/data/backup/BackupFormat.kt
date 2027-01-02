package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr

import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.body.BodyAnalysisStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.intOrNull
import de.gymtracker.data.parseJson
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.data.nutrition.PackageSplitStore
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stringOrNull
import de.gymtracker.data.toPrettyString
import kotlinx.datetime.DayOfWeek
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Aufbau und Prüfung einer Sicherung, gleich für Android und iOS, damit sich Sicherungen übertragen lassen.
 *
 * Eine Sicherung ist eine ZIP-Datei mit `manifest.json`, `gymtracker.db` (Room-Datenbank ohne offenes WAL)
 * und `preferences.json` (Einstellungen und Profil).
 */
object BackupFormat {
    const val APP_ID = "de.stickpump.app"

    /** Kennung in Sicherungen bis 4.x (vor der Umbenennung der App-ID): wird weiter gelesen, aber nicht mehr geschrieben. */
    const val LEGACY_APP_ID = "de.gymtracker"
    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_DB = "gymtracker.db"
    const val ENTRY_PREFS = "preferences.json"
    const val SAFETY_COPY = "before-restore.zip"
    const val MAX_DB_BYTES = 512L * 1024 * 1024
    const val MAX_JSON_BYTES = 1L * 1024 * 1024

    /** Eigene Übungsvideos liegen unter `videos/<Name>`. Der Name steht auch in der Adresse der Übung. */
    const val VIDEO_PREFIX = "videos/"
    const val MAX_VIDEO_BYTES = 1024L * 1024 * 1024
    const val MAX_VIDEOS = 200
    private val VIDEO_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
    private const val FORMAT = 1
    private const val MAX_PREF_STRING = 8_192
    private val ENTRIES = setOf(ENTRY_MANIFEST, ENTRY_DB, ENTRY_PREFS)

    /** Room-Identity-Hash je älterer Datenbankversion (aus app/schemas/<version>.json), erlaubt ein Wiederherstellen mit Migration. */
    private val LEGACY_IDENTITY_HASHES = mapOf(
        1 to "87c882c9e63777385124da06027a61a4",
        2 to "023486d5d2f35868ac6b0311fc0684bc",
        3 to "8126577b1580d77ffe066b277050cf46",
        4 to "8126577b1580d77ffe066b277050cf46",
        5 to "d278f6468fca95607e3f8ef7c7a0c68d",
        6 to "50277e5286b991c78d8300bc9bf36589",
        7 to "0b7f0f67d0d3b4cffb703e1074c9367e",
        8 to "6f30c32fe6be359cdec6bc2037aa9f1a",
        9 to "8a1c6ce0db152d38069f6e3a6c922133",
        10 to "a7ad4d73e79967aad5e71f2ce7cc3fa1",
        11 to "315376c8b90c20c5227a8ea53247b7d4",
        12 to "eabafc63591475d13d1095a57bbc5696",
    )

    /** Tabellen mit der Version, in der sie hinzukamen. In älteren Sicherungen dürfen sie fehlen. */
    private val TABLE_ADDED_IN = mapOf("body_metric" to 2, "food_entry" to 6, "custom_food" to 6, "calorie_target" to 6, "session_vitals" to 7, "meal_template" to 10, "meal_template_item" to 10, "trash" to 11)

    private enum class PrefType { STRING, INT, FLOAT, BOOL }

    private val PREF_SCHEMA: Map<String, Map<String, PrefType>> = mapOf(
        SettingsStore.PREFS to mapOf(
            "unit" to PrefType.STRING,
            "restSeconds" to PrefType.INT,
            "warmupRestSeconds" to PrefType.INT,
            "secondaryWeight" to PrefType.FLOAT,
            "landmarks" to PrefType.STRING,
            "startArea" to PrefType.STRING,
            "language" to PrefType.STRING,
            "showRir" to PrefType.BOOL,
            "showRestTimes" to PrefType.BOOL,
            "askLocker" to PrefType.BOOL,
            "autoUpdateCheck" to PrefType.BOOL,
        ),
        ProfileStore.PREFS to mapOf(
            "bodyWeightKg" to PrefType.FLOAT,
            "sex" to PrefType.STRING,
            "heightCm" to PrefType.FLOAT,
            "birthYear" to PrefType.INT,
            "activity" to PrefType.STRING,
            "trainingsPerWeek" to PrefType.INT,
        ),
        BodyAnalysisStore.PREFS to mapOf(
            BodyAnalysisStore.KEY_PHASES to PrefType.STRING,
            BodyAnalysisStore.KEY_CENTER to PrefType.FLOAT,
            BodyAnalysisStore.KEY_TOLERANCE to PrefType.FLOAT,
        ),
    )

    /** Fehlen in Sicherungen bis 6.2.2 ("askLocker" bis 6.3.6). Ohne Wert in der Sicherung bleibt deshalb die Einstellung des Geräts. */
    private val KEEP_IF_MISSING = setOf("language", "showRir", "showRestTimes", "autoUpdateCheck", "askLocker")

    /** Wochentage der Plantage: ein Schlüssel je Plan und Tag, siehe [WeekdayStore]. */
    private val WEEKDAY_KEY = Regex("p\\d{1,18}_d\\d{1,3}")
    private val WEEKDAYS = DayOfWeek.entries.map { it.name }.toSet()

    fun manifest(appVersion: String, identityHash: String?, createdAt: String): String = buildJsonObject {
        put("format", FORMAT)
        put("app", APP_ID)
        put("appVersion", appVersion)
        put("dbVersion", GymDatabase.VERSION)
        put("identityHash", identityHash)
        put("createdAt", createdAt)
    }.toPrettyString()

    fun preferences(open: (name: String) -> KeyValueStore): String = buildJsonObject {
        PREF_SCHEMA.forEach { (file, keys) ->
            val prefs = open(file)
            putJsonObject(file) {
                keys.forEach { (key, type) ->
                    if (prefs.contains(key)) when (type) {
                        PrefType.STRING -> put(key, prefs.getString(key, null))
                        PrefType.INT -> put(key, prefs.getInt(key, 0))
                        PrefType.FLOAT -> put(key, prefs.getFloat(key, 0f))
                        PrefType.BOOL -> put(key, prefs.getBoolean(key, false))
                    }
                }
            }
        }
        val weekdays = open(WeekdayStore.PREFS)
        putJsonObject(WeekdayStore.PREFS) {
            weekdays.keys.filter(WEEKDAY_KEY::matches).forEach { put(it, weekdays.getString(it, null)) }
        }
        val splits = open(PackageSplitStore.PREFS)
        putJsonObject(PackageSplitStore.PREFS) {
            splits.keys.filter(PackageSplitStore.KEY::matches).forEach { put(it, splits.getString(it, null)) }
        }
    }.toPrettyString()

    /** Merkt sich die gelesenen Einträge und lehnt fremde und doppelte ab. */
    fun checkEntry(name: String, seen: MutableSet<String>) {
        if (isVideoEntry(name)) {
            if (!seen.add(name)) throw BackupException(tr("Eintrag doppelt in der Sicherung: $name", "Duplicate entry in the backup: $name"))
            if (seen.count { isVideoEntry(it) } > MAX_VIDEOS) throw BackupException(tr("Die Sicherung enthält zu viele Videos.", "The backup contains too many videos."))
            return
        }
        if (name !in ENTRIES) throw BackupException(tr("Unerwarteter Eintrag in der Sicherung: $name", "Unexpected entry in the backup: $name"))
        if (!seen.add(name)) throw BackupException(tr("Eintrag doppelt in der Sicherung: $name", "Duplicate entry in the backup: $name"))
    }

    /** Ein Video der Sicherung. Der Name darf nur aus Buchstaben, Ziffern, Punkt und Strich bestehen, damit er nie aus dem Ordner hinausführt. */
    fun isVideoEntry(name: String) = name.startsWith(VIDEO_PREFIX) && name.removePrefix(VIDEO_PREFIX).let { it.matches(VIDEO_NAME) && ".." !in it }

    fun videoFileName(entry: String) = entry.removePrefix(VIDEO_PREFIX)

    class Contents(val createdAt: String, val appVersion: String, val prefs: Map<String, Map<String, Any>>)

    /** Prüft die JSON-Teile. Aus den Einstellungen kommen nur bekannte Schlüssel mit passendem Typ, alles andere wird ignoriert. */
    fun read(manifest: String?, preferences: String?, hasDatabase: Boolean): Contents {
        val m = json(manifest ?: throw BackupException(tr("Die Datei ist keine Stickpump-Sicherung (manifest.json fehlt).", "The file is not a Stickpump backup (manifest.json is missing).")), ENTRY_MANIFEST)
        if (!hasDatabase) throw BackupException(tr("In der Sicherung fehlt die Datenbank.", "The backup contains no database."))
        if (m.intOrNull("format") != FORMAT || m.stringOrNull("app") !in setOf(APP_ID, LEGACY_APP_ID)) {
            throw BackupException(tr("Die Datei stammt nicht aus dieser App oder hat ein unbekanntes Format.", "The file does not come from this app or has an unknown format."))
        }
        val dbVersion = m.intOrNull("dbVersion") ?: -1
        if (dbVersion > GymDatabase.VERSION) throw BackupException(tr("Die Sicherung stammt aus einer neueren App-Version. Bitte zuerst die App aktualisieren.", "The backup comes from a newer app version. Please update the app first."))
        if (!isKnown(dbVersion)) throw BackupException(tr("Die Sicherung hat eine nicht unterstützte Datenbankversion ($dbVersion).", "The backup has an unsupported database version ($dbVersion)."))
        val p = preferences?.let { json(it, ENTRY_PREFS) }
        val prefs = PREF_SCHEMA.mapValues { (file, keys) ->
            val values = p?.get(file) as? JsonObject
            buildMap<String, Any> {
                keys.forEach { (key, type) ->
                    val v = values?.get(key) as? JsonPrimitive ?: return@forEach
                    when (type) {
                        PrefType.STRING -> v.content.takeIf { v.isString && it.length <= MAX_PREF_STRING }
                        PrefType.INT -> if (v.isString) null else v.intOrNull
                        PrefType.FLOAT -> if (v.isString) null else v.floatOrNull?.takeIf { it.isFinite() }
                        PrefType.BOOL -> if (v.isString) null else v.booleanOrNull
                    }?.let { put(key, it) }
                }
            }
        }
        val weekdays = (p?.get(WeekdayStore.PREFS) as? JsonObject)?.let { o ->
            val days = o.filterKeys(WEEKDAY_KEY::matches).mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.filterValues { v -> v.split(',').all { it in WEEKDAYS } }
            mapOf(WeekdayStore.PREFS to days)
        }.orEmpty()
        val splits = (p?.get(PackageSplitStore.PREFS) as? JsonObject)?.let { o ->
            mapOf(PackageSplitStore.PREFS to o.filterKeys(PackageSplitStore.KEY::matches).mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.filterValues { PackageSplitStore.decode(it) != null })
        }.orEmpty()
        return Contents(m.stringOrNull("createdAt").orEmpty(), m.stringOrNull("appVersion").orEmpty(), prefs + weekdays + splits)
    }

    private fun json(text: String, name: String): JsonObject = try {
        parseJson(text) as JsonObject
    } catch (e: Exception) {
        throw BackupException(tr("$name in der Sicherung ist ungültig.", "$name in the backup is invalid."), e)
    }

    /** Ersetzt die gesicherten Einstellungen. Was ältere Sicherungen noch nicht enthalten, bleibt wie auf dem Gerät. */
    fun writePreferences(values: Map<String, Map<String, Any>>, open: (name: String) -> KeyValueStore) = (PREF_SCHEMA.keys + values.keys).forEach { file ->
        val prefs = open(file)
        prefs.edit {
            prefs.keys.filterNot { file == SettingsStore.PREFS && it in KEEP_IF_MISSING }.forEach { remove(it) }
            values[file].orEmpty().forEach { (k, v) ->
                when (v) {
                    is String -> putString(k, v)
                    is Int -> putInt(k, v)
                    is Float -> putFloat(k, v)
                    is Boolean -> putBoolean(k, v)
                }
            }
        }
    }

    /** Führt eine Abfrage aus und liefert die erste Spalte jeder Zeile. */
    fun interface Query { operator fun invoke(sql: String): List<String?> }

    fun version(query: Query): Int = query(VERSION).firstOrNull()?.toIntOrNull() ?: -1

    /** Null, wenn die Datei keine Room-Datenbank ist. */
    fun identityHash(query: Query): String? =
        if ("room_master_table" in query(TABLES)) query(IDENTITY).firstOrNull() else null

    private fun tables(query: Query): Set<String> =
        query(TABLES).filterNotNull().filterNot { it.startsWith("sqlite_") || it.startsWith("android_") || it == "room_master_table" }.toSet()

    fun checkHeader(header: ByteArray) {
        if (header.size < 16) throw BackupException(tr("Die Datenbank in der Sicherung ist leer oder beschädigt.", "The database in the backup is empty or damaged."))
        if (header.decodeToString(0, 16) != "SQLite format 3\u0000") throw BackupException(tr("Die Datenbank in der Sicherung ist keine SQLite-Datei.", "The database in the backup is not an SQLite file."))
    }

    /** Vergleicht die Datenbank aus der Sicherung mit der [current] geöffneten. */
    fun checkDatabase(backup: Query, current: Query) {
        val check = backup(INTEGRITY).firstOrNull() ?: "leer"
        if (check != "ok") throw BackupException(tr("Die Datenbank in der Sicherung ist beschädigt ($check).", "The database in the backup is damaged ($check)."))
        val version = version(backup)
        if (!isKnown(version)) throw BackupException(tr("Die Datenbankversion der Sicherung ($version) passt nicht zu dieser App (${GymDatabase.VERSION}).", "The database version of the backup ($version) does not match this app (${GymDatabase.VERSION})."))
        // Ältere Sicherungen: Tabellen, die erst später dazukamen, dürfen fehlen; das Schema muss exakt dem
        // bekannten Stand dieser Version entsprechen. Die Migration passiert danach auf der Kopie.
        val missing = tables(current) - TABLE_ADDED_IN.filterValues { it > version }.keys - tables(backup)
        if (missing.isNotEmpty()) throw BackupException(tr("In der Sicherung fehlen Tabellen: ${missing.sorted().joinToString()}", "Tables missing in the backup: ${missing.sorted().joinToString()}"))
        val expected = if (version == GymDatabase.VERSION) identityHash(current) else LEGACY_IDENTITY_HASHES[version]
        if (identityHash(backup) != expected) throw BackupException(tr("Das Datenbankschema der Sicherung passt nicht zu dieser App.", "The database schema of the backup does not match this app."))
    }

    private fun isKnown(version: Int) = version == GymDatabase.VERSION || version in LEGACY_IDENTITY_HASHES
    private const val TABLES = "SELECT name FROM sqlite_master WHERE type = 'table'"
    private const val VERSION = "PRAGMA user_version"
    private const val INTEGRITY = "PRAGMA integrity_check"
    private const val IDENTITY = "SELECT identity_hash FROM room_master_table WHERE id = 42"

    /** Alle Abfragen dieser Klasse. Im Browser antwortet die Datenbank nicht sofort, dort werden sie vorab ausgeführt. */
    val QUERIES = listOf(TABLES, VERSION, INTEGRITY, IDENTITY)
}
