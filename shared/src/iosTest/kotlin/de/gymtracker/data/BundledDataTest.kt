package de.gymtracker.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.stats.Sex
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.withTransaction
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.nutrition.BarcodeResult
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.openFoodDatabase
import de.gymtracker.data.seed.ExerciseSeeder
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Läuft im iOS-Simulator mit den echten Dateien der App (`ASSETS` setzt der Build). */
class BundledDataTest {
    private val folder = NSProcessInfo.processInfo.environment["ASSETS"] as String
    private val assets = AssetSource { readText("$folder/$it") }
    private val db = Room.inMemoryDatabaseBuilder<GymDatabase>().setDriver(BundledSQLiteDriver()).build()
    private fun store() = keyValueStore("test-" + NSUUID().UUIDString)

    @AfterTest fun close() = db.close()

    @Test fun seedsAllExercisesOnce() = runBlocking {
        val machines = MachineCatalog(assets)
        val seeder = ExerciseSeeder(assets, store(), db, machines)
        assertEquals(668 + machines.seeds.size, seeder.seedIfNeeded())
        assertEquals(0, seeder.seedIfNeeded())
        assertEquals(0, seeder.seed())
    }

    @Test fun failedTransactionLeavesNothingBehind() = runBlocking {
        val plan = ProgramEntity(name = "Plan", goal = ProgramGoal.STRENGTH, createdAt = Instant.parse("2026-12-22T08:00:00Z"))
        assertFailsWith<IllegalStateException> {
            db.withTransaction {
                db.programDao().insertProgram(plan)
                db.withTransaction { db.programDao().insertProgram(plan) }
                error("Abbruch")
            }
        }
        assertTrue(db.programDao().observePrograms(archived = false).first().isEmpty())
    }

    @Test fun settingsSurviveReopening() {
        val prefs = store()
        val settings = SettingsStore(prefs)
        assertEquals(false, settings.current.showRir)
        settings.setShowRir(true)
        settings.setRestSeconds(95)
        settings.setSecondaryWeight(0.25)
        settings.setRestEnabled(42, true)
        assertEquals(settings.current, SettingsStore(prefs).current)
        assertEquals(42L, SettingsStore(prefs).current.restEnabledSessionId)

        WeekdayStore(prefs).set(7, 1, setOf(DayOfWeek.FRIDAY))
        assertEquals(mapOf(1 to setOf(DayOfWeek.FRIDAY)), WeekdayStore(prefs).overrides(7))
        WeekdayStore(prefs).set(7, 1, emptySet())
        assertTrue(WeekdayStore(prefs).overrides(7).isEmpty())
    }

    @Test fun readsStandardsAndBodyMaps() {
        val profile = ProfileStore(store())
        val stats = StatsRepository(db, profile, SettingsStore(store()), assets)
        assertTrue(stats.standards.standards.isNotEmpty())
        val male = stats.bodyMap
        profile.sex = Sex.FEMALE
        assertTrue(male.front.parts.isNotEmpty() && stats.bodyMap.back.parts.isNotEmpty() && stats.bodyMap !== male)
    }

    @Test fun findsFoodsInTheBundledDatabase() = runBlocking {
        val foods = openFoodDatabase("$folder/foods.db", NSTemporaryDirectory())
        val repo = FoodRepository(foods, db.nutritionDao())
        assertTrue(repo.search("haferflocken").isNotEmpty())
        assertIs<BarcodeResult.Invalid>(repo.byBarcode("123"))
        foods.close()
    }
}
