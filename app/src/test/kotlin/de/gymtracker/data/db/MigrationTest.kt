package de.gymtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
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
        V1Schema.create(file, exerciseName = "Kniebeuge")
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
            assertEquals(de.gymtracker.data.db.GymDatabase.VERSION, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }
}
