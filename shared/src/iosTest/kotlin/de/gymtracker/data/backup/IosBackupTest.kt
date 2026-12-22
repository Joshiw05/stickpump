@file:OptIn(ExperimentalForeignApi::class)

package de.gymtracker.data.backup

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.stats.ProfileStore
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class IosBackupTest {
    private val run = NSUUID().UUIDString
    private val dbPath = NSTemporaryDirectory() + "$run/gymtracker.db"
    private val environment = NSProcessInfo.processInfo.environment
    private fun prefs(name: String) = keyValueStore("$run-$name")
    private var db: GymDatabase

    init {
        NSFileManager.defaultManager.createDirectoryAtPath(NSTemporaryDirectory() + run, true, null, null)
        db = openGymDatabase(dbPath)
    }

    private val settings = SettingsStore(prefs(SettingsStore.PREFS))
    private var restarts = 0
    private fun backup() = IosBackup(db, settings, ::prefs, "1.2.3", dbPath) { restarts++ }

    @AfterTest fun close() = db.close()

    private suspend fun add(name: String) = db.exerciseDao().insert(ExerciseEntity(name = name, equipment = Equipment.BARBELL, isCustom = true))
    private suspend fun names() = db.exerciseDao().activeStrength().map { it.exercise.name }.sorted()

    @Test fun backupThenRestoreBringsBackOldState() = runBlocking {
        // Der Build prüft diese Datei zusätzlich mit einem fremden ZIP-Programm.
        val file = environment["BACKUP_OUT"] as String
        add("Alt")
        settings.setUnit(WeightUnit.LB)
        settings.setRestSeconds(90)
        ProfileStore(prefs(ProfileStore.PREFS)).bodyWeightKg = 72.5
        backup().exportTo(file)

        add("Neu")
        settings.setUnit(WeightUnit.KG)
        ProfileStore(prefs(ProfileStore.PREFS)).bodyWeightKg = 99.0

        val info = backup().restoreFrom(file)
        assertEquals("1.2.3", info.appVersion)
        db = openGymDatabase(dbPath)
        assertEquals(listOf("Alt"), names())
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertEquals(90, settings.current.restSeconds)
        assertEquals(72.5, ProfileStore(prefs(ProfileStore.PREFS)).bodyWeightKg, 0.001)

        // Der Stand vor der Wiederherstellung lässt sich ebenfalls zurückholen.
        backup().restoreFrom(NSTemporaryDirectory() + "$run/" + BackupFormat.SAFETY_COPY)
        db = openGymDatabase(dbPath)
        assertEquals(listOf("Alt", "Neu"), names())
    }

    @Test fun androidBackupOfOlderVersionIsMigrated() = runBlocking {
        add("Aktuell")
        backup().restoreFrom(environment["FIXTURES"] as String + "/android-backup-v5.zip")
        db = openGymDatabase(dbPath)
        assertEquals(listOf("Aus Version 5"), names())
        assertEquals(WeightUnit.LB, settings.current.unit)
        assertEquals(1990, ProfileStore(prefs(ProfileStore.PREFS)).birthYear)
    }

    @Test fun foreignFileChangesNothing() = runBlocking {
        add("Bleibt")
        val e = assertFailsWith<BackupException> { backup().restoreFrom(environment["ASSETS"] as String + "/foods.db") }
        assertTrue("keine Stickpump-Sicherung" in e.message!!, e.message)
        assertEquals(listOf("Bleibt"), names())
    }

    @Test fun zipKeepsContentAndDetectsDamage() {
        val content = ByteArray(300_000) { (it * it % 251).toByte() }
        val packed = zip(listOf("a" to content, "leer" to ByteArray(0)))
        val back = unzip(packed) { 1_000_000 }
        assertContentEquals(content, back["a"])
        assertEquals(0, back.getValue("leer").size)
        assertFailsWith<BackupException> { unzip(packed) { 1000 } }
        packed[200] = (packed[200] + 1).toByte()
        assertFailsWith<BackupException> { unzip(packed) { 1_000_000 } }
    }
}
