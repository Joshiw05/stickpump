package de.gymtracker.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private val t0 = Instant.parse("2026-12-19T10:00:00Z")

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun exercise(name: String = "Bankdrücken") =
        db.exerciseDao().insert(ExerciseEntity(name = name, equipment = Equipment.BARBELL))

    @Test
    fun startSessionIsIdempotentWhileRunning() = runTest {
        val a = repo.startSession("Training", t0)
        val b = repo.startSession("Anderes", t0.plus(5.seconds))
        assertEquals(a, b)
        assertEquals(a, repo.observeRunning().first()?.id)
    }

    @Test
    fun loadsManySessionsAtOnceNewestFirst() = runTest {
        val ex = exercise()
        val ids = (0..2).map { i ->
            repo.startSession("T$i", t0.plus((i * 100).seconds)).also {
                repo.addExercise(it, ex)
                repo.updateSet(assertNotNull(repo.getFull(it)).exercises.single().sets.single().copy(weightKg = 50.0, reps = 5, isCompleted = true))
                repo.finish(it, t0.plus((i * 100 + 50).seconds))
            }
        }
        val all = repo.getFull(ids)
        assertEquals(ids.reversed(), all.map { it.session.id })
        assertEquals(ids.reversed().map { repo.getFull(it) }, all)
        assertEquals(emptyList(), repo.getFull(emptyList<Long>()))
    }

    @Test
    fun addExerciseCreatesOpenPrefilledSet() = runTest {
        val ex = exercise()
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, ex)
        val full = assertNotNull(repo.getFull(s))
        val set = full.exercises.single().sets.single()
        assertEquals(se, full.exercises.single().sessionExercise.id)
        assertFalse(set.isCompleted)
        assertEquals(0.0, set.weightKg)
        assertEquals(0, set.position)
    }

    @Test
    fun newSetCopiesPreviousSetInSession() = runTest {
        val ex = exercise()
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, ex)
        val first = assertNotNull(repo.getFull(s)).exercises.single().sets.single()
        repo.updateSet(first.copy(weightKg = 80.0, reps = 8, rir = 2, isCompleted = true))
        repo.addSet(se)
        val sets = assertNotNull(repo.getFull(s)).exercises.single().sets.sortedBy { it.position }
        assertEquals(2, sets.size)
        assertEquals(80.0, sets[1].weightKg)
        assertEquals(8, sets[1].reps)
        assertEquals(2, sets[1].rir)
        assertFalse(sets[1].isCompleted)
        assertEquals(1, sets[1].position)
    }

    @Test
    fun newSessionPrefillsFromLastPerformance() = runTest {
        val ex = exercise()
        val s1 = repo.startSession("T1", t0)
        repo.addExercise(s1, ex)
        val set = assertNotNull(repo.getFull(s1)).exercises.single().sets.single()
        repo.updateSet(set.copy(weightKg = 82.5, reps = 6, rir = 1, isCompleted = true))
        assertEquals(FinishResult.SAVED, repo.finish(s1, t0.plus(3600.seconds)))

        val s2 = repo.startSession("T2", t0.plus(86_400.seconds))
        repo.addExercise(s2, ex)
        val prefilled = assertNotNull(repo.getFull(s2)).exercises.single().sets.single()
        assertEquals(82.5, prefilled.weightKg)
        assertEquals(6, prefilled.reps)
        assertEquals(1, prefilled.rir)
        assertEquals(listOf(6), repo.lastPerformance(ex).map { it.reps })
    }

    @Test
    fun finishRemovesOpenSetsAndEmptyExercises() = runTest {
        val bench = exercise()
        val squat = exercise("Kniebeuge")
        val s = repo.startSession("T", t0)
        repo.addExercise(s, bench)
        repo.addExercise(s, squat)
        val bs = assertNotNull(repo.getFull(s)).exercises.first { it.exercise.id == bench }.sets.single()
        repo.updateSet(bs.copy(weightKg = 60.0, reps = 10, isCompleted = true))
        repo.addSet(assertNotNull(repo.getFull(s)).exercises.first { it.exercise.id == bench }.sessionExercise.id)

        assertEquals(FinishResult.SAVED, repo.finish(s, t0.plus(1800.seconds)))
        val full = assertNotNull(repo.getFull(s))
        assertEquals(1, full.exercises.size)
        assertEquals(1, full.exercises.single().sets.size)
        assertNull(repo.observeRunning().first())
        assertEquals(listOf(s), repo.observeHistory().first().map { it.id })
    }

    @Test
    fun finishWithoutCompletedSetsDiscardsSession() = runTest {
        val ex = exercise()
        val s = repo.startSession("T", t0)
        repo.addExercise(s, ex)
        assertEquals(FinishResult.DISCARDED_EMPTY, repo.finish(s, t0.plus(60.seconds)))
        assertNull(repo.getFull(s))
        assertTrue(repo.observeHistory().first().isEmpty())
    }

    @Test
    fun setTypeAndPartialRepsPersist() = runTest {
        val ex = exercise()
        val s = repo.startSession("T", t0)
        repo.addExercise(s, ex)
        val set = assertNotNull(repo.getFull(s)).exercises.single().sets.single()
        repo.updateSet(set.copy(setType = SetType.DROP, partialReps = 3, repType = de.gymtracker.core.model.RepType.PARTIAL, isCompleted = true))
        val back = assertNotNull(repo.getFull(s)).exercises.single().sets.single()
        assertEquals(SetType.DROP, back.setType)
        assertEquals(3, back.partialReps)
    }

    @Test
    fun discardRemovesEverything() = runTest {
        val ex = exercise()
        val s = repo.startSession("T", t0)
        repo.addExercise(s, ex)
        repo.discard(s)
        assertNull(repo.getFull(s))
        assertNull(repo.observeRunning().first())
    }
}
