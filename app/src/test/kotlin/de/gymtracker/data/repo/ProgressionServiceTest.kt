package de.gymtracker.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.model.SetType
import de.gymtracker.core.program.SetScheme
import de.gymtracker.core.progression.ProgressionAction
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressionServiceTest {
    private lateinit var db: GymDatabase
    private lateinit var programs: ProgramRepository
    private lateinit var service: ProgressionService
    private lateinit var workouts: WorkoutRepository
    private lateinit var gyms: GymRepository
    private var clock = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        programs = ProgramRepository(db)
        service = ProgressionService(db)
        workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), service)
        gyms = GymRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun tick(): Instant { clock = clock.plus(86_400.seconds); return clock }

    /** Trainiert den Tag einmal: alle offenen Sätze mit Gewicht/Wdh./RIR abhaken. */
    private suspend fun train(dayId: Long, weight: Double, reps: Int, rir: Int = 2) {
        val s = workouts.startFromDay(dayId, tick())
        workouts.getFull(s)!!.exercises.flatMap { it.sets }.filter { it.setType == SetType.WORKING }
            .forEach { workouts.updateSet(it.copy(weightKg = weight, reps = reps, rir = rir, isCompleted = true)) }
        workouts.finish(s, clock.plus(3600.seconds))
    }

    private suspend fun plan(equipment: Equipment, scheme: SetScheme): Triple<Long, Long, Long> {
        val id = programs.createProgram("P", ProgramGoal.HYPERTROPHY, clock)
        val day = programs.getFull(id)!!.weeks.single().days.single().day.id
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Übung", equipment = equipment, mechanic = Mechanic.COMPOUND))
        val pe = programs.addExercise(day, ex, ProgramGoal.HYPERTROPHY)
        programs.updateScheme(pe, scheme, null, "")
        return Triple(id, day, pe)
    }

    @Test
    fun historyGroupsByFinishedSessionNewestFirst() = runTest {
        gyms.ensureDefault()
        val (_, day, pe) = plan(Equipment.BARBELL, SetScheme(2, 8, 12, 2, 120, ProgressionRule.DOUBLE_PROGRESSION))
        train(day, 60.0, 8)
        train(day, 60.0, 9)
        val ex = db.programDao().getPlannedExercise(pe)!!.exerciseId
        val h = service.history(ex)
        assertEquals(2, h.size)
        assertEquals(listOf(9, 9), h[0].sets.map { it.reps })
        assertEquals(listOf(8, 8), h[1].sets.map { it.reps })
    }

    @Test
    fun startFromDayFollowsDoubleProgressionAcrossSessions() = runTest {
        gyms.ensureDefault()
        val (_, day, _) = plan(Equipment.BARBELL, SetScheme(3, 8, 10, 2, 120, ProgressionRule.DOUBLE_PROGRESSION))
        train(day, 60.0, 10)
        val s = workouts.startFromDay(day, tick())
        val sets = workouts.getFull(s)!!.exercises.single().sets
        assertTrue(sets.all { it.weightKg == 62.5 && it.reps == 8 && it.rir == 2 && !it.isCompleted }, sets.toString())
    }

    @Test
    fun suggestionSnapsToMachineStackOfSessionGym() = runTest {
        val gym = gyms.ensureDefault().profile.id
        val (_, day, pe) = plan(Equipment.MACHINE, SetScheme(3, 8, 12, 2, 90, ProgressionRule.DOUBLE_PROGRESSION))
        val ex = db.programDao().getPlannedExercise(pe)!!.exerciseId
        gyms.saveStack(MachineStackEntity(gymProfileId = gym, exerciseId = ex, name = "M", minKg = 10.0, maxKg = 100.0, stepKg = 7.0))
        train(day, 52.0, 12)
        val sug = service.suggest(pe, gym)!!
        assertEquals(ProgressionAction.INCREASE_WEIGHT, sug.action)
        assertEquals(59.0, sug.weightKg) // Stapel 10, 17, …, 52, 59
    }

    @Test
    fun deloadWeekHalvesSetsAndKeepsWarmups() = runTest {
        gyms.ensureDefault()
        val (programId, day, pe) = plan(Equipment.BARBELL, SetScheme(4, 6, 10, 2, 120, ProgressionRule.DOUBLE_PROGRESSION))
        db.programDao().insertPlannedSets(listOf(PlannedSetEntity(plannedExerciseId = pe, position = -1, setType = SetType.WARMUP, repsMin = 10, repsMax = 10)))
        train(day, 100.0, 8)
        val week = programs.getFull(programId)!!.weeks.single().week
        programs.updateWeek(week.copy(isDeload = true))

        val s = workouts.startFromDay(day, tick())
        val sets = workouts.getFull(s)!!.exercises.single().sets.sortedBy { it.position }
        assertEquals(listOf(SetType.WARMUP, SetType.WORKING, SetType.WORKING), sets.map { it.setType })
        assertTrue(sets.drop(1).all { it.weightKg == 90.0 && it.rir == 4 }, sets.toString())
        assertEquals(ProgressionAction.DELOAD, service.suggest(pe, null)!!.action)
    }

    @Test
    fun fixedPlanWeightWinsAndMissingPlanGivesNull() = runTest {
        gyms.ensureDefault()
        val (_, day, pe) = plan(Equipment.BARBELL, SetScheme(1, 5, 5, 2, 120, ProgressionRule.LINEAR))
        val planned = db.programDao().getPlannedWithSets(pe)!!.sets.single()
        db.programDao().deletePlannedSets(pe)
        db.programDao().insertPlannedSets(listOf(planned.copy(id = 0, targetWeightKg = 70.0)))
        train(day, 100.0, 5)
        val s = workouts.startFromDay(day, tick())
        assertEquals(70.0, workouts.getFull(s)!!.exercises.single().sets.single().weightKg)
        assertNull(service.suggest(9_999, null))
    }

    @Test
    fun startHandsOverItsSuggestionsOnce() = runTest {
        gyms.ensureDefault()
        val (_, day, pe) = plan(Equipment.BARBELL, SetScheme(3, 8, 10, 2, 120, ProgressionRule.DOUBLE_PROGRESSION))
        train(day, 60.0, 10)
        val s = workouts.startFromDay(day, tick())
        val se = workouts.getFull(s)!!.exercises.single().sessionExercise
        val handed = workouts.takeProgress(s)
        assertEquals(service.suggest(pe, null), handed.getValue(se.id).base)
        assertEquals(emptyMap(), workouts.takeProgress(s))
    }
}
