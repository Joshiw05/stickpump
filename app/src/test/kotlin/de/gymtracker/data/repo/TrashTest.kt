package de.gymtracker.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.TrashKind
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TrashTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), GymDatabase::class.java)
        .allowMainThreadQueries().build()
    private val now = Clock.System.now()

    @After
    fun tearDown() = db.close()

    private suspend fun planAndSession(): Triple<Long, Long, Long> {
        val exercise = db.exerciseDao().insertWithMuscles(ExerciseEntity(name = "Bank", equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND), emptyList())
        val program = db.programDao().insertProgram(ProgramEntity(name = "Plan", goal = de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, isActive = true, createdAt = now))
        val week = db.programDao().insertWeek(ProgramWeekEntity(programId = program, weekIndex = 0))
        val day = db.programDao().insertDay(ProgramDayEntity(weekId = week, dayIndex = 0, name = "A"))
        db.programDao().insertPlannedExercise(PlannedExerciseEntity(dayId = day, exerciseId = exercise, position = 0))
        val session = db.sessionDao().insertSession(WorkoutSessionEntity(programDayId = day, name = "Training", startedAt = now, endedAt = now))
        val se = db.sessionDao().insertSessionExercise(SessionExerciseEntity(sessionId = session, exerciseId = exercise, position = 0))
        val top = db.sessionDao().insertSet(LoggedSetEntity(sessionExerciseId = se, position = 0, weightKg = 100.0, reps = 5, completedAt = now))
        db.sessionDao().insertSet(LoggedSetEntity(sessionExerciseId = se, position = 1, weightKg = 80.0, reps = 8, parentSetId = top))
        return Triple(program, day, session)
    }

    @Test
    fun deletedWorkoutComesBackWithItsSets() = runBlocking {
        val (_, day, session) = planAndSession()
        val before = db.sessionDao().getFull(session)
        db.trashSession(session, now)
        assertNull(db.sessionDao().getFull(session))
        val entry = db.trashDao().observe().first().single()
        assertEquals(TrashKind.SESSION, entry.kind)
        db.restoreFromTrash(entry.id)
        assertEquals(before, db.sessionDao().getFull(session))
        assertEquals(day, db.sessionDao().getFull(session)!!.session.programDayId)
        assertEquals(emptyList(), db.trashDao().observe().first())
    }

    @Test
    fun deletedPlanComesBackInactiveAndReconnectsWorkouts() = runBlocking {
        val (program, day, session) = planAndSession()
        db.trashProgram(program, now)
        assertNull(db.programDao().getFull(program))
        assertNull(db.sessionDao().getFull(session)!!.session.programDayId)
        db.restoreFromTrash(db.trashDao().observe().first().single().id)
        val full = db.programDao().getFull(program)!!
        assertEquals(false, full.program.isActive)
        assertEquals(1, full.weeks.single().days.single().exercises.size)
        assertEquals(day, db.sessionDao().getFull(session)!!.session.programDayId)
    }

    @Test
    fun entriesExpireAfterSevenDays() = runBlocking {
        val (program, _, _) = planAndSession()
        db.trashProgram(program, now - 8.days)
        db.purgeTrash(now - 2.days)
        assertEquals(1, db.trashDao().observe().first().size)
        db.purgeTrash(now)
        assertEquals(0, db.trashDao().observe().first().size)
    }
}
