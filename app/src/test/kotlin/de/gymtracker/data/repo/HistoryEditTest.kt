package de.gymtracker.data.repo

import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import de.gymtracker.ui.training.SessionEditViewModel
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryEditTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private val now = Instant.parse("2026-12-19T12:00:00Z")
    private val berlin = TimeZone.of("Europe/Berlin")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun bench() = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(name = "Bank", externalId = "Barbell_Bench_Press_-_Medium_Grip", equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
        listOf(ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY)),
    )

    private suspend fun sets(se: Long) = db.sessionDao().setsOf(se)

    @Test
    fun backfilledSessionIsFinishedFlaggedAndValidated() = runTest {
        val start = now.minus(10.days)
        val id = repo.createBackfilled("  ", start, 75, now)
        val s = db.sessionDao().getSession(id)!!
        assertEquals(start.plus((75 * 60).seconds), s.endedAt)
        assertTrue(s.isBackfilled)
        assertEquals("Nachgetragenes Training", s.name)
        assertNull(db.sessionDao().getRunning(), "nachgetragene Trainings laufen nicht")

        assertFailsWith<IllegalArgumentException> { repo.createBackfilled("x", start, 0, now) }
        assertFailsWith<IllegalArgumentException> { repo.createBackfilled("x", start, 24 * 60 + 1, now) }
        assertFailsWith<IllegalArgumentException> { repo.createBackfilled("x", now.plus(2.hours), 30, now) }
        repo.createBackfilled("x", now.plus(30.seconds), 30, now) // Toleranz für Uhrabweichungen
    }

    @Test
    fun backfillCanCoexistWithRunningSession() = runTest {
        val running = repo.startSession("läuft", now)
        val past = repo.createBackfilled("alt", now.minus(3.days), 60, now)
        assertNotNull(db.sessionDao().getRunning()).let { assertEquals(running, it.id) }
        assertTrue(past != running)
    }

    @Test
    fun timesCanBeChangedButNotForRunningOrInvalid() = runTest {
        val id = repo.createBackfilled("t", now.minus(2.days), 60, now)
        val newStart = now.minus(3.days)
        repo.updateSessionTimes(id, newStart, newStart.plus(5400.seconds), now)
        assertEquals(newStart, db.sessionDao().getSession(id)!!.startedAt)
        assertEquals(newStart.plus(5400.seconds), db.sessionDao().getSession(id)!!.endedAt)

        assertFailsWith<IllegalArgumentException> { repo.updateSessionTimes(id, newStart, newStart, now) }
        assertFailsWith<IllegalArgumentException> { repo.updateSessionTimes(id, newStart, newStart.plus(25.hours), now) }
        assertFailsWith<IllegalArgumentException> { repo.updateSessionTimes(id, now.plus(1.days), now.plus(1.days).plus(60.seconds), now) }
        assertEquals(newStart, db.sessionDao().getSession(id)!!.startedAt, "ungültige Änderungen lassen alles unverändert")

        val running = repo.startSession("läuft", now)
        db.sessionDao().finish(id, now) // anderes Training beendet, damit nur "running" offen bleibt
        assertFailsWith<IllegalArgumentException> { repo.updateSessionTimes(running, now.minus(60.seconds), now, now) }
    }

    @Test
    fun editedSetsCountOnlyWithRepsAndTidyRemovesTheRest() = runTest {
        val ex = bench()
        val id = repo.createBackfilled("t", now.minus(2.days), 60, now)
        val se = repo.addEditableExercise(id, ex)
        val empty = sets(se).single()
        assertFalse(empty.isCompleted)

        repo.saveEditedSet(empty.copy(weightKg = 80.0, reps = 5, rir = 2), now.minus(2.days))
        assertTrue(sets(se).single().isCompleted)
        assertNotNull(sets(se).single().completedAt)

        repo.addEditableSet(se, now.minus(2.days))
        val copy = sets(se)[1]
        assertEquals(80.0, copy.weightKg); assertEquals(5, copy.reps); assertTrue(copy.isCompleted); assertEquals(1, copy.position)

        // Wiederholungen löschen: Satz zählt nicht mehr
        repo.saveEditedSet(copy.copy(reps = 0), now)
        assertFalse(sets(se)[1].isCompleted)

        // Übung ohne gültigen Satz
        val ex2 = repo.addEditableExercise(id, ex)
        assertTrue(repo.tidyEdited(id))
        assertEquals(1, sets(se).size, "leerer Satz entfällt")
        assertNull(db.sessionDao().getSessionExercise(ex2), "leere Übung entfällt")
    }

    @Test
    fun emptyEditedSessionIsDeleted() = runTest {
        val ex = bench()
        val id = repo.createBackfilled("t", now.minus(2.days), 60, now)
        repo.addEditableExercise(id, ex)
        assertFalse(repo.tidyEdited(id))
        assertNull(db.sessionDao().getSession(id))
        // Cardio rettet ein Training
        val id2 = repo.createBackfilled("lauf", now.minus(2.days), 30, now)
        repo.addCardio(id2, de.gymtracker.core.workout.CardioEntry("Laufen", 1800, 5000.0), now.minus(2.days))
        assertTrue(repo.tidyEdited(id2))
    }

    @Test
    fun editingHistoryChangesStatisticsAndProgressionBasis() = runTest {
        val ex = bench()
        val stats = StatsRepository(db, ProfileStore(ctx), SettingsStore(ctx), ctx)
        val start = Instant.parse("2026-12-15T10:00:00Z") // Dienstag dieser Woche
        val id = repo.createBackfilled("t", start, 60, now)
        val se = repo.addEditableExercise(id, ex)
        repo.saveEditedSet(sets(se).single().copy(weightKg = 100.0, reps = 5), start)
        assertTrue(repo.tidyEdited(id))

        assertEquals(500.0, stats.weekly(now, berlin, 1).single().tonnageKg)
        assertEquals(100.0, repo.lastPerformance(ex).single().weightKg, "nachgetragene Sätze füttern die Progression")

        // Nachträglich korrigieren: 105 kg × 5
        repo.saveEditedSet(sets(se).single().copy(weightKg = 105.0), start)
        assertEquals(525.0, stats.weekly(now, berlin, 1).single().tonnageKg)
        assertEquals(105.0, stats.levels().muscles.getValue(Muscle.CHEST).e1rmKg / (1 + 5 / 30.0), 1e-9)

        // Satz löschen → Statistik leer
        repo.deleteSet(sets(se).single())
        assertEquals(0.0, stats.weekly(now, berlin, 1).single().tonnageKg)
    }

    @Test
    fun viewModelReportsInvalidTimesAndKeepsTrainingOnFinish() = runTest {
        val ex = bench()
        val id = repo.createBackfilled("t", now.minus(2.days), 60, now)
        repo.addEditableExercise(id, ex)
        val vm = SessionEditViewModel(SavedStateHandle(mapOf("id" to id)), repo)

        vm.setTimes(Clock.System.now().plus(2.days), 30)
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (vm.error.value == null) delay(10) } }
        assertEquals("Der Start darf nicht in der Zukunft liegen.", vm.error.value)
        vm.consumeError()
        assertNull(vm.error.value)
        vm.setTimes(Clock.System.now().minus(3600.seconds), 0)
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (vm.error.value == null) delay(10) } }
        assertEquals("Die Dauer muss größer als 0 sein.", vm.error.value)

        var kept: Boolean? = null
        vm.finish { kept = it }
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (kept == null) delay(10) } }
        assertEquals(false, kept, "nur eine leere Übung: Training wird verworfen")
    }
}
