package de.gymtracker.data.program

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.seed.ExerciseSeeder
import kotlin.test.assertTrue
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
class GeneratedProgramTest {
    private lateinit var db: GymDatabase

    @Before
    fun setUp() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        ExerciseSeeder(ctx, db, de.gymtracker.data.machines.MachineCatalog(ctx)).seedIfNeeded()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun generatesSavesActivatesAndCanBeTrained() = runTest {
        val gyms = GymRepository(db)
        val gym = gyms.ensureDefault().profile
        gyms.update(gym.copy(equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)))
        val programs = ProgramRepository(db)
        val now = Instant.parse("2026-12-19T10:00:00Z")

        val (id, plan) = programs.generate(
            GeneratorInput(ProgramGoal.HYPERTROPHY, 3, 60, 4, deload = true, focus = setOf(Muscle.BICEPS)),
            gymProfileId = null, activate = true, now = now,
        )
        val full = programs.getFull(id)!!
        assertEquals(ProgramSource.GENERATED, full.program.source)
        assertTrue(full.program.isActive)
        assertEquals(gym.id, full.program.gymProfileId)
        assertEquals(listOf(Muscle.BICEPS), full.focus.map { it.muscle })
        assertTrue(full.program.notes.startsWith("• Split: Ganzkörper"), full.program.notes)
        val weeks = full.weeks.sortedBy { it.week.weekIndex }
        assertEquals(listOf(false, false, false, true), weeks.map { it.week.isDeload })
        val exercises = weeks.flatMap { w -> w.days.flatMap { it.exercises } }
        assertTrue(exercises.all { it.exercise.equipment in setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT) })
        // Gespeicherte Satzzahl entspricht dem Generator
        val firstDay = weeks.first().days.minBy { it.day.dayIndex }
        assertEquals(
            plan.weeks.first().days.first().exercises.map { it.sets },
            firstDay.exercises.sortedBy { it.plannedExercise.position }.map { it.sets.size },
        )

        // Aus dem aktiven Plan trainieren
        assertEquals(firstDay.day.id, programs.nextDay()!!.dayId)
        val workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        val s = workouts.startFromDay(firstDay.day.id, now)
        assertEquals(firstDay.exercises.size, workouts.getFull(s)!!.exercises.size)

        // Export/Import funktioniert auch für generierte Pläne
        val json = ProgramJson.toJson(programs.export(id))
        val copy = programs.import(ProgramJson.fromJson(json), now)
        assertEquals(exercises.size, programs.getFull(copy)!!.weeks.sumOf { w -> w.days.sumOf { it.exercises.size } })
    }
}
