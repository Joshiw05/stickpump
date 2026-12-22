package de.gymtracker.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFocusEntity
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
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
class DatabaseTest {

    private lateinit var db: GymDatabase
    private val t0: Instant = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GymDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun benchPress(): Long = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(externalId = "Barbell_Bench_Press", name = "Bankdrücken", equipment = Equipment.BARBELL),
        listOf(
            ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY),
            ExerciseMuscleEntity(0, Muscle.TRICEPS, MuscleRole.SECONDARY),
            ExerciseMuscleEntity(0, Muscle.FRONT_DELTS, MuscleRole.SECONDARY),
        ),
    )

    @Test
    fun exerciseWithMusclesRoundtrip() = runTest {
        val id = benchPress()
        val ex = assertNotNull(db.exerciseDao().getWithMuscles(id))
        assertEquals(listOf(Muscle.CHEST), ex.primary)
        assertEquals(setOf(Muscle.TRICEPS, Muscle.FRONT_DELTS), ex.secondary.toSet())
        assertEquals(id, db.exerciseDao().getByExternalId("Barbell_Bench_Press")?.id)
    }

    @Test
    fun externalIdIsUnique() = runTest {
        benchPress()
        assertFailsWith<Exception> { benchPress() }
    }

    @Test
    fun searchFiltersByNameAndEquipment() = runTest {
        benchPress()
        db.exerciseDao().insert(ExerciseEntity(name = "Kurzhantel-Bankdrücken", equipment = Equipment.DUMBBELL))
        db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))

        assertEquals(2, db.exerciseDao().search("bankdr", emptyList()).first().size)
        val dbOnly = db.exerciseDao().search("bankdr", listOf(Equipment.DUMBBELL)).first()
        assertEquals(listOf("Kurzhantel-Bankdrücken"), dbOnly.map { it.exercise.name })
    }

    @Test
    fun primaryForRespectsEquipment() = runTest {
        benchPress()
        assertEquals(1, db.exerciseDao().primaryFor(Muscle.CHEST, listOf(Equipment.BARBELL)).size)
        assertTrue(db.exerciseDao().primaryFor(Muscle.CHEST, listOf(Equipment.MACHINE)).isEmpty())
        assertTrue(db.exerciseDao().primaryFor(Muscle.TRICEPS, listOf(Equipment.BARBELL)).isEmpty())
    }

    @Test
    fun gymProfileWithStacksAndDefault() = runTest {
        val dao = db.gymProfileDao()
        val ex = benchPress()
        val a = dao.insert(GymProfileEntity(name = "Studio", equipment = Equipment.entries.toSet(), isDefault = true))
        val b = dao.insert(GymProfileEntity(name = "Home", equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)))
        dao.insertStack(MachineStackEntity(gymProfileId = a, exerciseId = ex, name = "Brustpresse", minKg = 5.0, maxKg = 100.0, stepKg = 5.0, addOnWeightsKg = listOf(1.25, 2.5)))

        val home = assertNotNull(dao.get(b))
        assertEquals(setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT), home.profile.equipment)

        dao.setDefault(b)
        assertEquals(b, dao.getDefault()?.id)
        assertEquals(listOf(1.25, 2.5), dao.stackFor(a, ex)?.addOnWeightsKg)

        dao.delete(assertNotNull(dao.get(a)).profile)
        assertNull(dao.stackFor(a, ex))
    }

    private suspend fun createProgram(exerciseId: Long): Long {
        val dao = db.programDao()
        val p = dao.insertProgram(ProgramEntity(name = "PPL", goal = ProgramGoal.HYPERTROPHY, createdAt = t0))
        dao.insertFocus(listOf(ProgramFocusEntity(p, Muscle.CHEST)))
        repeat(2) { w ->
            val week = dao.insertWeek(ProgramWeekEntity(programId = p, weekIndex = w, isDeload = w == 1))
            val day = dao.insertDay(ProgramDayEntity(weekId = week, dayIndex = 0, name = "Push"))
            val pe = dao.insertPlannedExercise(PlannedExerciseEntity(dayId = day, exerciseId = exerciseId, position = 0))
            dao.insertPlannedSets((0 until 3).map { PlannedSetEntity(plannedExerciseId = pe, position = it, repsMin = 6, repsMax = 10, targetRir = 2) })
        }
        return p
    }

    @Test
    fun programHierarchyAndDuplicate() = runTest {
        val ex = benchPress()
        val p = createProgram(ex)
        val full = assertNotNull(db.programDao().getFull(p))
        assertEquals(2, full.weeks.size)
        assertEquals(3, full.weeks.first().days.single().exercises.single().sets.size)
        assertEquals("Bankdrücken", full.weeks.first().days.single().exercises.single().exercise.name)

        val copyId = db.programDao().duplicate(p, "PPL Kopie", t0.plus(60.seconds))
        assertNotEquals(p, copyId)
        val copy = assertNotNull(db.programDao().getFull(copyId))
        assertEquals("PPL Kopie", copy.program.name)
        assertEquals(listOf(Muscle.CHEST), copy.focus.map { it.muscle })
        assertEquals(full.weeks.map { it.week.isDeload }, copy.weeks.map { it.week.isDeload })
        assertEquals(6, copy.weeks.sumOf { w -> w.days.sumOf { d -> d.exercises.sumOf { it.sets.size } } })
    }

    @Test
    fun archiveDeactivatesAndActiveIsExclusive() = runTest {
        val ex = benchPress()
        val a = createProgram(ex)
        val b = createProgram(ex)
        db.programDao().setActive(a)
        assertEquals(a, db.programDao().observeActive().first()?.id)
        db.programDao().setActive(b)
        assertEquals(b, db.programDao().observeActive().first()?.id)
        db.programDao().setArchived(b, true)
        assertNull(db.programDao().observeActive().first())
        assertEquals(listOf(a), db.programDao().observePrograms().first().map { it.id })
        assertEquals(listOf(b), db.programDao().observePrograms(archived = true).first().map { it.id })
    }

    @Test
    fun deletingProgramCascades() = runTest {
        val ex = benchPress()
        val p = createProgram(ex)
        db.programDao().deleteProgram(p)
        assertNull(db.programDao().getFull(p))
        // Übung bleibt erhalten
        assertNotNull(db.exerciseDao().getWithMuscles(ex))
    }

    @Test
    fun sessionLoggingHistoryAndVolume() = runTest {
        val ex = benchPress()
        val dao = db.sessionDao()

        val running = dao.insertSession(WorkoutSessionEntity(startedAt = t0))
        assertEquals(running, dao.observeRunning().first()?.id)

        val se = dao.insertSessionExercise(SessionExerciseEntity(sessionId = running, exerciseId = ex, position = 0))
        dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 10))
        val top = dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 1, weightKg = 80.0, reps = 8, rir = 2))
        dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 2, weightKg = 80.0, reps = 7, rir = 1, partialReps = 2))
        dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 3, setType = SetType.DROP, weightKg = 60.0, reps = 8, parentSetId = top))
        dao.insertCardio(CardioLogEntity(sessionId = running, activity = "Rad", durationSeconds = 600, distanceMeters = 4000.0, performedAt = t0))

        // Laufende Session zählt noch nicht zur Historie
        assertTrue(dao.workingSetHistory(ex).isEmpty())

        dao.finish(running, t0.plus(70.minutes))
        assertNull(dao.observeRunning().first())

        val history = dao.workingSetHistory(ex)
        assertEquals(listOf(8, 7), history.map { it.reps })
        assertEquals(listOf(2, 1), history.map { it.rir })

        val full = assertNotNull(dao.getFull(running))
        assertEquals(4, full.exercises.single().sets.size)
        assertEquals(2, full.exercises.single().sets.single { it.position == 2 }.partialReps)
        assertEquals(1, full.cardio.size)

        val volume = dao.volumeByMuscle(t0.minus(1.seconds), t0.plus(7.days)).associate { it.muscle to it.sets }
        assertEquals(2.0, volume[Muscle.CHEST])
        assertEquals(1.0, volume[Muscle.TRICEPS])
        assertEquals(1.0, volume[Muscle.FRONT_DELTS])
    }

    @Test
    fun deletingParentSetRemovesDropSets() = runTest {
        val ex = benchPress()
        val dao = db.sessionDao()
        val s = dao.insertSession(WorkoutSessionEntity(startedAt = t0))
        val se = dao.insertSessionExercise(SessionExerciseEntity(sessionId = s, exerciseId = ex, position = 0))
        val top = dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 0, weightKg = 80.0, reps = 8))
        dao.insertSet(LoggedSetEntity(sessionExerciseId = se, position = 1, setType = SetType.DROP, weightKg = 60.0, reps = 8, parentSetId = top))
        val full = assertNotNull(dao.getFull(s))
        dao.deleteSet(full.exercises.single().sets.single { it.id == top })
        assertTrue(assertNotNull(dao.getFull(s)).exercises.single().sets.isEmpty())
    }

    @Test
    fun exerciseInUseCannotBeDeleted() = runTest {
        val ex = benchPress()
        createProgram(ex)
        assertFailsWith<Exception> {
            db.openHelper.writableDatabase.execSQL("DELETE FROM exercise WHERE id = $ex")
        }
    }
}
