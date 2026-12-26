@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker.data.backup

import de.gymtracker.JsBackup
import de.gymtracker.JsBytes
import de.gymtracker.JsFile
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.STAGED_DB
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.stickpump
import de.gymtracker.ui.common.ExportFile
import de.gymtracker.ui.common.ImportFile
import de.gymtracker.ui.common.PickedFile
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.time.Clock
import kotlinx.coroutines.await
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Sicherung und Wiederherstellung im Browser. Aufbau und Prüfung wie unter Android und iOS, siehe [BackupFormat]. */
internal class WebBackup(
    private val db: GymDatabase,
    private val settings: SettingsStore,
    private val prefs: (name: String) -> KeyValueStore,
    private val appVersion: String,
    private val onSaved: () -> Unit,
) : BackupService {

    /** Vorab gebaute Datei samt Zeitstempel und Zeitpunkt, siehe [prepare]. */
    private class Prepared(val stamp: String, val zip: JsBytes, val atMs: Long)
    private var prepared: Prepared? = null

    override suspend fun prepare() {
        val stamp = Clock.System.now()
        prepared = Prepared(stamp.toString(), zip(stamp.toString()), stamp.toEpochMilliseconds())
    }

    override suspend fun export(target: PickedFile): BackupInfo? {
        val now = Clock.System.now()
        val ready = prepared?.takeIf { now.toEpochMilliseconds() - it.atMs < PREPARED_MS }
        prepared = null // jede Datei nur einmal: Der Speicher soll frei werden, und ein zweiter Versuch bekommt den neuen Stand
        val stamp = ready?.stamp ?: now.toString()
        val zip = ready?.zip ?: zip(stamp)
        // Erst nach erfolgreichem Teilen gilt die Sicherung als gemacht. Bei Abbruch bleibt die Erinnerung stehen.
        if (!stickpump.saveBackup((target as ExportFile).name, zip).await<JsBoolean>().toBoolean()) return null
        onSaved()
        return BackupInfo(stamp, appVersion, stickpump.size(zip).toLong())
    }

    private companion object { const val PREPARED_MS = 5 * 60_000L }

    private suspend fun zip(stamp: String): JsBytes {
        db.programDao().programCount() // öffnet die Datenbank, falls das noch niemand getan hat
        val hash = BackupFormat.identityHash(answers(GymDatabase.NAME))
        return stickpump.exportBackup(BackupFormat.manifest(appVersion, hash, stamp), BackupFormat.preferences(prefs)).await()
    }

    /**
     * Prüft die Sicherung vollständig und legt sie bereit. Vorher landet der aktuelle Stand als `before-restore.zip` im
     * Browser-Speicher. Die Datenbank tauscht der Worker beim Neuladen aus ([restartApp]).
     */
    override suspend fun restore(source: PickedFile): BackupInfo {
        val seen = mutableSetOf<String>()
        var rejected: BackupException? = null
        val zip = (source as ImportFile).readBytes()
        val backup = try {
            stickpump.openBackup(zip) { name, size ->
                try {
                    BackupFormat.checkEntry(name, seen)
                    val max = when {
                        name == BackupFormat.ENTRY_DB -> BackupFormat.MAX_DB_BYTES
                        BackupFormat.isVideoEntry(name) -> BackupFormat.MAX_VIDEO_BYTES
                        else -> BackupFormat.MAX_JSON_BYTES
                    }
                    if (size > max) {
                        throw BackupException(tr("Der Eintrag $name in der Sicherung ist zu groß.", "The entry $name in the backup is too large."))
                    }
                } catch (e: BackupException) {
                    rejected = e // JavaScript reicht nur eine Fehlermeldung durch, nicht die Ausnahme
                    throw e
                }
            }.await<JsBackup>()
        } catch (e: Throwable) {
            throw rejected ?: BackupException(tr("Die Datei ist keine lesbare ZIP-Datei.", "The file is not a readable ZIP file."), e)
        }
        val contents = BackupFormat.read(backup.text(BackupFormat.ENTRY_MANIFEST), backup.text(BackupFormat.ENTRY_PREFS), backup.header(BackupFormat.ENTRY_DB) != null)
        val header = backup.header(BackupFormat.ENTRY_DB).orEmpty()
        BackupFormat.checkHeader(ByteArray(header.length) { header[it].code.toByte() })
        try {
            backup.stage(BackupFormat.ENTRY_DB).await<JsAny?>()
            BackupFormat.checkDatabase(answers(STAGED_DB), answers(GymDatabase.NAME))
            migrate()
            stickpump.keepSafetyCopy(BackupFormat.SAFETY_COPY, zip(Clock.System.now().toString())).await<JsAny?>()
        } catch (e: Throwable) {
            stickpump.unstage().await<JsAny?>()
            throw e as? BackupException ?: BackupException(
                tr("Die Sicherung ließ sich nicht im Browser ablegen, deine Daten sind unverändert. Ist genug Speicher frei?", "The backup could not be stored in the browser, your data is unchanged. Is there enough free space?") + "\n${e.message}",
                e,
            )
        }
        stickpump.commitRestore().await<JsAny?>()
        BackupFormat.writePreferences(contents.prefs, prefs)
        settings.reload()
        return BackupInfo(contents.createdAt, contents.appVersion, backup.size(BackupFormat.ENTRY_DB).toLong())
    }

    override fun restartApp() = stickpump.reload()

    /** Bringt die Kopie mit Room und den echten Migrationen auf den aktuellen Stand. */
    private suspend fun migrate() {
        val copy = openGymDatabase(STAGED_DB)
        try {
            copy.programDao().programCount()
        } catch (e: Exception) {
            throw BackupException(tr("Die Sicherung lässt sich nicht auf die aktuelle Version umstellen.", "The backup cannot be converted to the current version."), e)
        } finally {
            copy.close()
        }
    }

    /** [BackupFormat] fragt ohne zu warten, der Worker antwortet aber nur später. Deshalb werden die Antworten vorab geholt. */
    private suspend fun answers(fileName: String): BackupFormat.Query {
        val json = stickpump.inspect(fileName, BackupFormat.QUERIES.joinToString("\n")).await<JsString>().toString()
        val rows = Json.parseToJsonElement(json).jsonArray.map { list -> (list as JsonArray).map { it.jsonPrimitive.contentOrNull } }
        return BackupFormat.Query { sql -> rows[BackupFormat.QUERIES.indexOf(sql)] }
    }
}

/** Ordner kann der Browser auf dem iPhone nicht dauerhaft öffnen. An ihre Stelle tritt die Erinnerung ([de.gymtracker.AppGraph.backupReminder]). */
internal object NoBackupFolder : BackupFolder {
    private fun missing(): Nothing = throw BackupException(tr("Im Browser gibt es keinen Sicherungsordner.", "There is no backup folder in the browser."))
    override suspend fun list() = missing()
    override suspend fun create(name: String) = missing()
    override suspend fun export(entry: FolderEntry) = missing()
    override suspend fun restore(entry: FolderEntry) = missing()
    override suspend fun delete(entry: FolderEntry) = missing()
}

internal object NoBackupScheduler : BackupScheduler {
    override fun sync() = Unit
    override fun backupAfterWorkout() = Unit
}
