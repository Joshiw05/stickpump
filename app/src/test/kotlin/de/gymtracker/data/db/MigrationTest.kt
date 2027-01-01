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

    /** 8 -> 9: Eigene Lebensmittel aus 5.0.0 bleiben erhalten, Hersteller und Teilen-Status sind zunächst leer. */
    @Test
    fun customFoodsFromVersion8GetEmptyBrandAndShareStatus() {
        OldSchema(8).create(file, exerciseName = "Kniebeuge")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO custom_food (name, portionG, barcode, kcal, proteinG, carbsG, fatG) VALUES ('Alt', 50.0, '4006381333931', 371.0, 74.0, 6.6, 6.2)")
        }
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            runBlocking {
                val dao = db.nutritionDao()
                val old = dao.customFoods().single()
                assertEquals("Alt", old.name)
                assertEquals("4006381333931", old.barcode)
                assertEquals(null, old.brand)
                assertEquals(null, old.shareStatus)
                assertEquals(null, old.sharedDay)
                dao.updateCustomFood(old.copy(brand = "Rühl", shareStatus = de.gymtracker.data.db.entity.ShareStatus.CREATED, sharedDay = 20_000))
                val now = dao.customFoods().single()
                assertEquals("Rühl", now.brand)
                assertEquals(de.gymtracker.data.db.entity.ShareStatus.CREATED, now.shareStatus)
                assertEquals(20_000L, now.sharedDay)
            }
        } finally {
            db.close()
        }
    }

    /** 9 -> 10: Vorlagen für Mahlzeiten. Bestehende Tagebuch-Einträge bleiben, die neuen Tabellen sind benutzbar. */
    @Test
    fun version9GetsMealTemplateTablesAndKeepsDiary() {
        OldSchema(9).create(file, exerciseName = "Kniebeuge")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO food_entry (day, meal, name, amountG, kcal, proteinG, carbsG, fatG) VALUES (20000, 'LUNCH', 'Reis', 200.0, 112.0, 2.0, 25.0, 0.2)")
        }
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            runBlocking {
                val dao = db.nutritionDao()
                assertEquals("Reis", dao.entriesOn(20000).single().name)
                val id = dao.insertTemplate(de.gymtracker.data.db.entity.MealTemplateEntity(name = "Reis-Teller"))
                dao.insertTemplateItems(
                    listOf(de.gymtracker.data.db.entity.MealTemplateItemEntity(templateId = id, name = "Reis", amountG = 150.0, per100 = de.gymtracker.core.nutrition.Nutrients(112.0, 2.0, 25.0, 0.2))),
                )
                assertEquals(1, dao.template(id)!!.items.size)
                dao.deleteTemplate(id)
                assertEquals(null, dao.template(id), "Zutaten verschwinden mit der Vorlage (Fremdschlüssel)")
            }
            assertEquals(GymDatabase.VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /** 10 -> 11: Papierkorb. Room prüft beim Öffnen, ob die neue Tabelle zum Schema passt. */
    @Test
    fun version10GetsTrashTable() {
        OldSchema(10).create(file, exerciseName = "Kniebeuge")
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            runBlocking { assertEquals(emptyList(), db.trashDao().observe().first()) }
        } finally {
            db.close()
        }
    }

    /** 11 -> 12: Cardio mit Steigung, Kalorien und Zieldauer. Vorhandene Einträge bleiben. */
    @Test
    fun version11KeepsCardioLogsAndGetsNewColumns() {
        OldSchema(11).create(file, exerciseName = "Kniebeuge")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO workout_session (id, name, startedAt, endedAt, notes, isBackfilled) VALUES (900, 'Lauf', 1000, 2000, '', 0)")
            it.execSQL("INSERT INTO cardio_log (sessionId, activity, durationSeconds, distanceMeters, performedAt, notes) VALUES (900, 'Laufen', 1800, 5000.0, 1000, '')")
        }
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            runBlocking {
                val log = db.sessionDao().getFull(900)!!.cardio.single()
                assertEquals(1800, log.durationSeconds)
                assertEquals(null, log.inclinePercent)
                assertEquals(null, log.kcal)
            }
            assertEquals(GymDatabase.VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /** 12 -> 13: Geräte je Gym. Vorhandene Profile behalten alle Geräte. */
    @Test
    fun version12KeepsGymsWithAllMachines() {
        OldSchema(12).create(file, exerciseName = "Kniebeuge")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO gym_profile (id, name, equipment, isDefault, barWeightKg, ezBarWeightKg, platesKg, dumbbellMinKg, dumbbellMaxKg, dumbbellStepKg, cableStepKg) VALUES (900, 'Alt', 'MACHINE', 0, 20, 10, '20.0', 2, 50, 2, 2.5)")
        }
        val db = Room.databaseBuilder(ctx, GymDatabase::class.java, "migration-test.db")
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            runBlocking {
                val gym = db.gymProfileDao().get(900)!!.profile
                assertEquals("Alt", gym.name)
                assertEquals(null, gym.machines)
            }
            assertEquals(GymDatabase.VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }
}
