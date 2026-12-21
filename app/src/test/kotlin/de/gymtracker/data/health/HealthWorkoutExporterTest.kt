package de.gymtracker.data.health

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class WritingGateway(var granted: Set<String> = setOf("W", "EX")) : HealthConnectGateway {
    val written = mutableListOf<WorkoutRecord>()
    override fun availability() = HcAvailability.AVAILABLE
    override val permissions = setOf("W")
    override suspend fun grantedPermissions() = granted
    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> = emptyList()
    override val workoutWritePermission = "EX"
    override suspend fun writeWorkouts(records: List<WorkoutRecord>) { written += records }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HealthWorkoutExporterTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GymDatabase
    private lateinit var gateway: WritingGateway
    private lateinit var settings: HealthSettings
    private lateinit var exporter: HealthWorkoutExporter
    private val now = Instant.parse("2026-12-19T12:00:00Z")

    @Before
    fun setUp() {
        ctx.getSharedPreferences("health", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        gateway = WritingGateway()
        settings = HealthSettings(ctx)
        exporter = HealthWorkoutExporter(gateway, db.sessionDao(), settings)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun session(name: String, daysAgo: Long, minutes: Long = 60, ended: Boolean = true, backfilled: Boolean = false): Long {
        val start = now.minus(daysAgo.days)
        return db.sessionDao().insertSession(
            WorkoutSessionEntity(name = name, startedAt = start, endedAt = if (ended) start.plus(minutes.minutes) else null, isBackfilled = backfilled),
        )
    }

    @Test
    fun disabledByDefaultAndNeedsPermission() = runBlocking {
        session("Push", 1)
        assertIs<WorkoutExportResult.Disabled>(exporter.exportPending(now))
        settings.setWriteWorkouts(true)
        gateway.granted = setOf("W")
        assertIs<WorkoutExportResult.NoPermission>(exporter.exportPending(now))
        assertTrue(gateway.written.isEmpty())
        assertNull(settings.lastWorkoutExportMs)
    }

    @Test
    fun writesRecentFinishedWorkoutsWithStableIds() = runBlocking {
        settings.setWriteWorkouts(true)
        val push = session("Push", 1)
        val old = session("Alt", 40)
        session("Läuft", 0, ended = false)
        val manual = session("", 2, backfilled = true)
        session("Kaputt", 3, minutes = 0)

        val r = assertIs<WorkoutExportResult.Written>(exporter.exportPending(now))
        assertEquals(2, r.count)
        val byId = gateway.written.associateBy { it.clientRecordId }
        assertEquals(setOf("stickpump-workout-$push", "stickpump-workout-$manual"), byId.keys)
        assertTrue("stickpump-workout-$old" !in byId)
        assertEquals("Push", byId.getValue("stickpump-workout-$push").title)
        assertEquals("Krafttraining", byId.getValue("stickpump-workout-$manual").title)
        assertTrue(byId.getValue("stickpump-workout-$manual").manualEntry)
        assertEquals(now.toEpochMilliseconds(), settings.lastWorkoutExportMs)

        // Nächster Lauf: nur, was seit dem letzten Schreiben beendet wurde.
        gateway.written.clear()
        val later = now.plus(3.hours)
        val next = db.sessionDao().insertSession(
            WorkoutSessionEntity(name = "Pull", startedAt = now.plus(1.hours), endedAt = now.plus(2.hours)),
        )
        exporter.exportPending(later)
        assertEquals(listOf("stickpump-workout-$next"), gateway.written.map { it.clientRecordId })
    }
}
