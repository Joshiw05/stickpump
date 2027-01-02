package de.gymtracker.data.backup

import de.gymtracker.data.keyValueStore
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.SavedSplit
import de.gymtracker.data.nutrition.PackageSplitStore
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.stats.ProfileStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
// Eigene Application ohne Hilt, damit kein Seeding parallel in dieselbe Datenbankdatei schreibt.
@Config(sdk = [34], application = android.app.Application::class)
class BackupManagerTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GymDatabase
    private lateinit var settings: SettingsStore
    private lateinit var manager: BackupManager
    private var restarts = 0

    @Before
    fun setUp() {
        db = openDb()
        settings = SettingsStore(ctx)
        manager = BackupManager(ctx, db, settings) { restarts++ }
    }

    @After
    fun tearDown() {
        runCatching { db.close() }
        ctx.deleteDatabase(GymDatabase.NAME)
    }

    private fun openDb() = Room.databaseBuilder(ctx, GymDatabase::class.java, GymDatabase.NAME)
        .addMigrations(*de.gymtracker.data.db.ALL_MIGRATIONS).allowMainThreadQueries().build()

    private fun addExercise(name: String) = runBlocking {
        db.exerciseDao().insert(ExerciseEntity(name = name, equipment = Equipment.BARBELL, isCustom = true))
    }

    private fun names(d: GymDatabase): List<String> =
        d.openHelper.readableDatabase.query("SELECT name FROM exercise").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.sorted()

    private fun exportBytes(): ByteArray = ByteArrayOutputStream().also { out -> runBlocking { manager.export(out) } }.toByteArray()

    private fun entries(zip: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            while (true) put((z.nextEntry ?: break).name, z.readBytes())
        }
    }

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()

    private fun restore(bytes: ByteArray) = runBlocking { manager.restore(ByteArrayInputStream(bytes)) }

    @Test
    fun backupThenRestoreBringsBackOldState() {
        addExercise("Alt")
        settings.setUnit(WeightUnit.LB)
        settings.setRestSeconds(90)
        settings.setLandmarks(Muscle.CHEST, VolumeLandmarks(4.0, 8.0, 12.0, 18.0))
        ProfileStore(ctx).apply { bodyWeightKg = 72.5; heightCm = 181.0; birthYear = 1990; activity = de.gymtracker.core.nutrition.ActivityLevel.HIGH; trainingsPerWeek = 5 }
        val backup = exportBytes()

        addExercise("Neu")
        settings.setUnit(WeightUnit.KG)
        settings.setRestSeconds(200)
        settings.resetLandmarks()
        ProfileStore(ctx).apply { bodyWeightKg = 99.0; heightCm = 150.0; birthYear = 2000; activity = de.gymtracker.core.nutrition.ActivityLevel.LOW; trainingsPerWeek = 1 }
        assertEquals(listOf("Alt", "Neu"), names(db))

        restore(backup)
        manager.restartApp()

        db = openDb() // wie nach dem Neustart
        assertEquals(listOf("Alt"), names(db))
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertEquals(90, settings.current.restSeconds)
        assertEquals(VolumeLandmarks(4.0, 8.0, 12.0, 18.0), settings.current.landmarks(Muscle.CHEST))
        assertEquals(72.5, ProfileStore(ctx).bodyWeightKg, 0.001)
        assertEquals(181.0, ProfileStore(ctx).heightCm)
        assertEquals(1990, ProfileStore(ctx).birthYear)
        assertEquals(de.gymtracker.core.nutrition.ActivityLevel.HIGH, ProfileStore(ctx).activity)
        assertEquals(5, ProfileStore(ctx).trainingsPerWeek)
        assertEquals(1, restarts)

        // Vorheriger Stand liegt als Sicherheitskopie bereit.
        val safety = File(ctx.filesDir, BackupFormat.SAFETY_COPY)
        assertTrue(safety.exists())
        assertTrue(entries(safety.readBytes()).keys.containsAll(setOf("manifest.json", "gymtracker.db", "preferences.json")))
    }

    @Test
    fun exportContainsAllPartsAndCurrentData() {
        addExercise("Kniebeuge")
        val parts = entries(exportBytes())
        assertEquals(setOf("manifest.json", "gymtracker.db", "preferences.json"), parts.keys)
        val tmp = File(ctx.cacheDir, "check.db").apply { writeBytes(parts.getValue("gymtracker.db")) }
        SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            val n = d.rawQuery("SELECT COUNT(*) FROM exercise WHERE name = 'Kniebeuge'", null).use { it.moveToFirst(); it.getInt(0) }
            assertEquals(1, n, "Der letzte Stand muss in der Datei sein, nicht nur im WAL")
        }
    }

    private fun assertRejected(bytes: ByteArray, contains: String): BackupException {
        addExercise("Bleibt")
        val e = assertFailsWith<BackupException> { restore(bytes) }
        assertTrue(e.message!!.contains(contains), "Meldung war: ${e.message}")
        assertTrue("Bleibt" in names(db), "Fehlgeschlagene Wiederherstellung darf nichts ändern")
        return e
    }

    @Test
    fun garbageIsRejected() {
        assertRejected(ByteArray(2_000) { (it * 31).toByte() }, "keine Stickpump-Sicherung")
    }

    @Test
    fun emptyZipIsRejected() {
        assertRejected(zipOf(emptyMap()), "manifest.json fehlt")
    }

    @Test
    fun unexpectedEntriesAreRejected() {
        val good = entries(exportBytes())
        assertRejected(zipOf(good + ("../evil.txt" to byteArrayOf(1))), "Unerwarteter Eintrag")
    }

    @Test
    fun missingDatabaseIsRejected() {
        val good = entries(exportBytes())
        assertRejected(zipOf(good - "gymtracker.db"), "Datenbank")
    }

    @Test
    fun foreignAppOrNewerVersionIsRejected() {
        val good = entries(exportBytes())
        val manifest = org.json.JSONObject(String(good.getValue("manifest.json")))
        assertRejected(zipOf(good + ("manifest.json" to manifest.put("app", "other.app").toString().toByteArray())), "nicht aus dieser App")
        assertRejected(zipOf(good + ("manifest.json" to manifest.put("app", ctx.packageName).put("dbVersion", 99).toString().toByteArray())), "neueren App-Version")
    }

    /** Eine Sicherung im Format von 4.7.2 (App-Kennung de.gymtracker, erzeugte Testdaten) wird vollständig eingelesen. */
    @Test
    fun backupFromOldAppIdIsRestoredCompletelyAndNewBackupsUseNewId() {
        addExercise("Alt")
        settings.setUnit(WeightUnit.LB)
        settings.setRestSeconds(90)
        ProfileStore(ctx).apply { bodyWeightKg = 72.5; heightCm = 181.0; birthYear = 1990; trainingsPerWeek = 5 }
        val good = entries(exportBytes())
        assertEquals(setOf("manifest.json", "gymtracker.db", "preferences.json"), good.keys)
        val manifest = org.json.JSONObject(String(good.getValue("manifest.json")))
        assertEquals("de.stickpump.app", manifest.getString("app"))
        val legacy = zipOf(good + ("manifest.json" to manifest.put("app", "de.gymtracker").put("appVersion", "4.7.2-beta").toString().toByteArray()))

        addExercise("Neu")
        settings.setUnit(WeightUnit.KG)
        settings.setRestSeconds(200)
        ProfileStore(ctx).apply { bodyWeightKg = 99.0; heightCm = 150.0; birthYear = 2000; trainingsPerWeek = 1 }

        restore(legacy)
        db = openDb()
        assertEquals(listOf("Alt"), names(db))
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertEquals(90, settings.current.restSeconds)
        assertEquals(72.5, ProfileStore(ctx).bodyWeightKg, 0.001)
        assertEquals(181.0, ProfileStore(ctx).heightCm)
        assertEquals(1990, ProfileStore(ctx).birthYear)
        assertEquals(5, ProfileStore(ctx).trainingsPerWeek)
    }

    @Test
    fun wrongUserVersionIsRejected() {
        val good = entries(exportBytes())
        val tmp = File(ctx.cacheDir, "v.db").apply { writeBytes(good.getValue("gymtracker.db")) }
        SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("PRAGMA user_version = 99") }
        // Nach dem Schließen im WAL-Modus kann die Hauptdatei veraltet sein; bei Bedarf mit -wal sichern, hier reicht die Datei selbst.
        assertRejected(zipOf(good + ("gymtracker.db" to tmp.readBytes())), "Datenbankversion")
    }

    @Test
    fun foreignSchemaIsRejected() {
        val good = entries(exportBytes())
        val tmp = File(ctx.cacheDir, "s.db")
        tmp.delete()
        SQLiteDatabase.openOrCreateDatabase(tmp, null).use { d ->
            d.execSQL("CREATE TABLE fremd (id INTEGER)")
            d.execSQL("PRAGMA user_version = ${GymDatabase.VERSION}")
        }
        assertRejected(zipOf(good + ("gymtracker.db" to tmp.readBytes())), "fehlen Tabellen")
    }

    @Test
    fun truncatedDatabaseIsRejected() {
        val good = entries(exportBytes())
        val cut = good.getValue("gymtracker.db").copyOf(300)
        val e = assertFailsWith<BackupException> { addExercise("Bleibt"); restore(zipOf(good + ("gymtracker.db" to cut))) }
        assertTrue(e.message!!.contains("Datenbank"), e.message)
        assertTrue("Bleibt" in names(db))
    }

    @Test
    fun invalidPreferencesAreIgnoredNotApplied() {
        val good = entries(exportBytes())
        val prefs = """{"settings":{"unit":"LB","restSeconds":"abc","secondaryWeight":0.75,"evil":1,"landmarks":"CHEST=1,2,3,4"},"profile":{"bodyWeightKg":"x"},"other":{"a":1}}"""
        restore(zipOf(good + ("preferences.json" to prefs.toByteArray())))
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertEquals(120, settings.current.restSeconds, "falscher Typ bleibt beim Standard")
        assertEquals(0.75, settings.current.secondaryWeight, 1e-6)
        assertEquals(VolumeLandmarks(1.0, 2.0, 3.0, 4.0), settings.current.landmarks(Muscle.CHEST))
        assertEquals(ProfileStore.DEFAULT_WEIGHT, ProfileStore(ctx).bodyWeightKg, 0.001)
        assertTrue(ctx.getSharedPreferences("other", Context.MODE_PRIVATE).all.isEmpty())
    }

    @Test
    fun displaySettingsLanguageAndWeekdaysSurviveRestore() {
        val days = de.gymtracker.data.settings.WeekdayStore(ctx)
        days.set(7, 1, setOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.FRIDAY))
        settings.setShowRir(true); settings.setAskLocker(false); settings.setAutoUpdateCheck(false); settings.setLanguage(de.gymtracker.core.i18n.AppLanguage.EN)
        val backup = exportBytes()
        days.set(7, 1, emptySet()); days.set(9, 0, setOf(kotlinx.datetime.DayOfWeek.MONDAY))
        settings.setShowRir(false); settings.setAskLocker(true); settings.setAutoUpdateCheck(true); settings.setLanguage(de.gymtracker.core.i18n.AppLanguage.DE)
        restore(backup)
        assertTrue(settings.current.showRir)
        assertEquals(false, settings.current.autoUpdateCheck)
        assertEquals(false, settings.current.askLocker)
        assertEquals(de.gymtracker.core.i18n.AppLanguage.EN, settings.chosenLanguage)
        assertEquals(mapOf(1 to setOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.FRIDAY)), days.overrides(7))
        assertTrue(days.overrides(9).isEmpty())
    }

    @Test
    fun packageSplitsSurviveRestoreAndOldBackupsKeepThem() {
        val store = PackageSplitStore(ctx.keyValueStore(PackageSplitStore.PREFS))
        val cheese = FoodItem("Käse", "", Nutrients(300.0, 20.0, 1.0, 25.0), null, foodId = 4001L)
        val own = cheese.copy(foodId = null, customFoodId = 7L)
        store.set(cheese, SavedSplit(750.0, 20))
        store.copyToCustom(4001L, 7L)
        val backup = exportBytes()
        store.set(cheese, null); store.set(own, SavedSplit(100.0, 2))
        restore(backup)
        assertEquals(SavedSplit(750.0, 20), store.get(cheese))
        assertEquals(SavedSplit(750.0, 20), store.get(own))
        // Je Test ist nur eine echte Wiederherstellung möglich, der Rest läuft über das Format.
        fun apply(json: String) = BackupFormat.writePreferences(BackupFormat.read(entries(backup).getValue("manifest.json").decodeToString(), json, true).prefs, ctx::keyValueStore)
        apply("""{"settings":{"unit":"KG"}}""")
        assertEquals(SavedSplit(750.0, 20), store.get(cheese))
        apply("""{"package_split":{"4001":"750/0","x":"1/1"}}""")
        assertEquals(null, store.get(cheese))
    }

    @Test
    fun oldBackupWithoutNewSettingsKeepsThoseOfTheDevice() {
        val good = entries(exportBytes())
        val days = de.gymtracker.data.settings.WeekdayStore(ctx)
        days.set(7, 1, setOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.FRIDAY))
        settings.setShowRir(true)
        settings.setAskLocker(false)
        restore(zipOf(good + ("preferences.json" to """{"settings":{"unit":"LB"}}""".toByteArray())))
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertTrue(settings.current.showRir)
        assertEquals(false, settings.current.askLocker)
        assertEquals(mapOf(1 to setOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.FRIDAY)), days.overrides(7))
        days.set(7, 1, emptySet())
    }

    // Sicherungen älterer Datenbankversionen bleiben wiederherstellbar (Migration auf der Kopie vor dem Austausch).
    private fun oldBackup(version: Int, hash: String? = null): ByteArray {
        val good = entries(exportBytes())
        val tmp = File(ctx.cacheDir, "old.db")
        de.gymtracker.data.db.OldSchema(version).create(tmp, exerciseName = "Aus Version $version")
        if (hash != null) SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE room_master_table SET identity_hash = '$hash' WHERE id = 42")
        }
        val manifest = org.json.JSONObject(String(good.getValue("manifest.json")))
            .put("dbVersion", version).put("identityHash", hash ?: de.gymtracker.data.db.OldSchema(version).identityHash)
        return zipOf(good + ("gymtracker.db" to tmp.readBytes()) + ("manifest.json" to manifest.toString().toByteArray()))
    }

    @Test
    fun backupsOfAllOlderVersionsAreRestoredAndMigrated() {
        addExercise("Aktuell")
        // Schlägt fehl, wenn nach einer Schemaänderung der Hash der Vorversion in BackupFormat fehlt.
        for (version in 1 until GymDatabase.VERSION) {
            restore(oldBackup(version))
            db = openDb() // Room migriert beim Öffnen nicht mehr, die Kopie wurde schon migriert
            manager = BackupManager(ctx, db, settings) { restarts++ }
            assertEquals(listOf("Aus Version $version"), names(db))
            assertEquals(GymDatabase.VERSION, db.openHelper.readableDatabase.version)
            assertEquals(0, runBlocking { db.bodyMetricDao().count() })
            assertEquals(null, runBlocking { db.nutritionDao().latestTarget() })
        }
    }

    @Test
    fun version1BackupWithForeignSchemaIsRejected() {
        assertRejected(oldBackup(1, hash = "00000000000000000000000000000000"), "Datenbankschema")
    }

    // Eigene Videos

    private fun videoFile(name: String, content: ByteArray): File = File(de.gymtracker.ui.common.VideoFiles.dir(ctx).apply { mkdirs() }, name).apply { writeBytes(content) }

    private fun addExerciseWithVideo(name: String, uri: String) = runBlocking {
        db.exerciseDao().insert(ExerciseEntity(name = name, equipment = Equipment.BARBELL, isCustom = true, videoUri = uri))
    }

    private fun videoUriOf(name: String): String? =
        db.openHelper.readableDatabase.query("SELECT videoUri FROM exercise WHERE name = ?", arrayOf(name)).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    @After
    fun cleanVideos() { de.gymtracker.ui.common.VideoFiles.dir(ctx).deleteRecursively() }

    @Test
    fun ownVideosAreInTheBackupAndComeBackAfterRestore() {
        val bytes = ByteArray(5_000) { (it % 251).toByte() }
        val file = videoFile("11111111-aaaa.mp4", bytes)
        addExerciseWithVideo("Mit Video", de.gymtracker.ui.common.VideoFiles.uri(ctx, file))
        val backup = exportBytes()
        assertEquals(bytes.toList(), entries(backup).getValue("videos/11111111-aaaa.mp4").toList())

        file.delete()
        restore(backup)
        assertEquals(bytes.toList(), File(de.gymtracker.ui.common.VideoFiles.dir(ctx), "11111111-aaaa.mp4").readBytes().toList())
    }

    @Test
    fun unusedVideoFilesAreNotBackedUp() {
        videoFile("22222222-bbbb.mp4", ByteArray(10))
        assertTrue(entries(exportBytes()).keys.none { it.startsWith("videos/") })
    }

    @Test
    fun linksToVideosOnTheWebStayLinksAndAreNotCopied() {
        addExerciseWithVideo("Mit Link", "https://example.org/demo.mp4")
        assertTrue(entries(exportBytes()).keys.none { it.startsWith("videos/") })
        assertEquals("https://example.org/demo.mp4", videoUriOf("Mit Link"))
    }

    @Test
    fun oldDeviceFileLinksAreCopiedIntoTheAppWhenBackingUp() {
        val source = android.net.Uri.parse("content://media/external/video/42")
        val bytes = ByteArray(777) { 7 }
        org.robolectric.Shadows.shadowOf(ctx.contentResolver).registerInputStream(source, ByteArrayInputStream(bytes))
        addExerciseWithVideo("Altes Video", source.toString())

        val backup = exportBytes()

        val now = videoUriOf("Altes Video")!!
        val file = de.gymtracker.ui.common.VideoFiles.file(ctx, now)
        assertTrue(file != null && file.isFile, "Die Übung zeigt jetzt auf die Kopie im App-Speicher: $now")
        assertEquals(bytes.toList(), entries(backup).getValue("videos/" + file.name).toList())
    }

    @Test
    fun videoEntriesWithPathsOrOddNamesAreRejected() {
        val good = entries(exportBytes())
        for (name in listOf("videos/../evil.mp4", "videos/a/b.mp4", "videos/.hidden", "video/x.mp4", "../videos/x.mp4")) {
            assertRejected(zipOf(good + (name to ByteArray(3))), "Unerwarteter Eintrag")
        }
    }

    @Test
    fun deleteUnusedKeepsOnlyReferencedVideos() {
        val keep = videoFile("33333333-cccc.mp4", ByteArray(3))
        val drop = videoFile("44444444-dddd.mp4", ByteArray(3))
        de.gymtracker.ui.common.VideoFiles.deleteUnused(ctx, listOf(de.gymtracker.ui.common.VideoFiles.uri(ctx, keep), "https://example.org/x.mp4"))
        assertTrue(keep.exists())
        assertTrue(!drop.exists())
    }
}
