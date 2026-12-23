package de.gymtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val file: File get() = ctx.getDatabasePath("migration-test.db").also { it.parentFile?.mkdirs() }

    @After
    fun tearDown() { ctx.deleteDatabase("migration-test.db") }

    @Test
    fun migrationFrom1ToCurrentKeepsDataAddsBodyMetricAndEnglishName() {
        OldSchema(1).create(file, exerciseName = "Kniebeuge")
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            // Room validiert das Schema nach der Migration beim Öffnen; hier schlägt sonst IllegalStateException an.
            val names = db.openHelper.readableDatabase.query("SELECT name FROM exercise").use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            assertEquals(listOf("Kniebeuge"), names)
            // 2 -> 3: neue Spalte nameEn, für Altbestand leer (wird beim nächsten Seed-Lauf gefüllt).
            val nameEn = db.openHelper.readableDatabase.query("SELECT nameEn FROM exercise").use { c -> c.moveToFirst(); c.getString(0) }
            assertEquals("", nameEn)
            // 3 -> 4: bestehende Gyms bekommen die Hantelbank
            val gymEq = runBlocking { db.gymProfileDao().getDefault()!!.equipment }
            assertEquals(setOf(de.gymtracker.core.model.Equipment.BARBELL, de.gymtracker.core.model.Equipment.DUMBBELL, de.gymtracker.core.model.Equipment.BENCH), gymEq)
            val dao = db.bodyMetricDao()
            runBlocking {
                dao.upsertAll(listOf(BodyMetricEntity(timestampMs = 1, weightKg = 80.0, source = MetricSource.HEALTH_CONNECT, externalId = "w:1")))
                // gleiche externalId: ersetzt statt zu duplizieren
                dao.upsertAll(listOf(BodyMetricEntity(timestampMs = 1, weightKg = 81.0, source = MetricSource.HEALTH_CONNECT, externalId = "w:1")))
                assertEquals(1, dao.count())
                assertEquals(81.0, dao.latestWeight()?.weightKg)
                // manuelle Einträge ohne externalId kollidieren nicht untereinander
                dao.upsertAll(
                    listOf(
                        BodyMetricEntity(timestampMs = 2, weightKg = 79.0, source = MetricSource.MANUAL),
                        BodyMetricEntity(timestampMs = 3, weightKg = 78.5, source = MetricSource.MANUAL),
                    ),
                )
                assertEquals(3, dao.count())
            }
            // 5 -> 6: Ernährungstabellen sind da und benutzbar
            runBlocking {
                val food = db.nutritionDao()
                food.insertEntry(
                    de.gymtracker.data.db.entity.FoodEntryEntity(
                        day = 1, meal = de.gymtracker.core.nutrition.Meal.LUNCH, name = "Reis", amountG = 200.0,
                        per100 = de.gymtracker.core.nutrition.Nutrients(112.0, 2.0, 25.0, 0.2),
                    ),
                )
                assertEquals(224.0, food.kcalPerDay(0).single().kcal, 0.001)
                assertEquals(null, food.latestTarget())
            }
            // 6 -> 7: Puls je Training, verschwindet mit dem Training
            runBlocking {
                val sessions = db.sessionDao()
                val id = sessions.insertSession(de.gymtracker.data.db.entity.WorkoutSessionEntity(startedAt = kotlin.time.Instant.fromEpochMilliseconds(5)))
                val vitals = de.gymtracker.core.watch.WorkoutVitals(5, listOf(90, 0, 110), 42.0)
                sessions.upsertVitals(de.gymtracker.data.db.entity.SessionVitalsEntity.of(id, vitals))
                assertEquals(vitals, sessions.observeVitals(id).first()?.toVitals())
                sessions.deleteSessionById(id)
                assertEquals(null, sessions.observeVitals(id).first())
            }
            // 7 -> 8: Körperzusammensetzung in body_metric, Altzeilen haben dort null
            runBlocking {
                dao.upsertAll(listOf(BodyMetricEntity(timestampMs = 9, leanMassKg = 60.0, boneMassKg = 3.0, bodyWaterKg = 45.0, bmrKcal = 1900.0, source = MetricSource.HEALTH_CONNECT, externalId = "lm:9")))
                val rows = dao.observeAll().first()
                assertEquals(60.0, rows.single { it.externalId == "lm:9" }.leanMassKg)
                assertEquals(null, rows.first { it.externalId == "w:1" }.leanMassKg)
            }
            assertEquals(de.gymtracker.data.db.GymDatabase.VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }
}
