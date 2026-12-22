package de.gymtracker.data.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.ProgramEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

/** Läuft im iOS-Simulator und prüft, dass Room dort mit dem echten Schema arbeitet. */
class GymDatabaseTest {
    private val db = Room.inMemoryDatabaseBuilder<GymDatabase>().setDriver(BundledSQLiteDriver()).build()

    @AfterTest fun close() = db.close()

    @Test fun exerciseWithMusclesRoundTrip() = runBlocking {
        val id = db.exerciseDao().insertWithMuscles(
            ExerciseEntity(name = "Bankdrücken", nameEn = "Bench Press", equipment = Equipment.BARBELL),
            listOf(ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY), ExerciseMuscleEntity(0, Muscle.TRICEPS, MuscleRole.SECONDARY)),
        )
        val loaded = checkNotNull(db.exerciseDao().getWithMuscles(id))
        assertEquals("Bankdrücken", loaded.exercise.name)
        assertEquals(setOf(Muscle.CHEST, Muscle.TRICEPS), loaded.muscles.map { it.muscle }.toSet())
        assertEquals(id, db.exerciseDao().findByName("bench press")?.id)
    }

    @Test fun duplicateRunsInOneTransaction() = runBlocking {
        val created = Instant.parse("2026-12-22T08:00:00Z")
        val id = db.programDao().insertProgram(ProgramEntity(name = "Plan", goal = ProgramGoal.STRENGTH, isActive = true, createdAt = created))
        val copy = db.programDao().duplicate(id, "Kopie", created)
        val program = checkNotNull(db.programDao().getFull(copy)).program
        assertEquals("Kopie", program.name)
        assertEquals(created, program.createdAt)
        assertFalse(program.isActive)
        assertEquals(id, db.programDao().observeActive().first()?.id)
    }
}
