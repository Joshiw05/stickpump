package de.gymtracker.ui.training

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutBannerTest {
    private val start = Instant.parse("2026-12-20T10:00:00Z")

    private fun ex(seId: Long, name: String, position: Int, vararg sets: LoggedSetEntity) = SessionExerciseWithSets(
        SessionExerciseEntity(id = seId, sessionId = 1, exerciseId = seId, position = position),
        ExerciseEntity(id = seId, name = name, equipment = Equipment.BARBELL),
        sets.toList(),
    )

    private fun set(id: Long, se: Long, pos: Int, kg: Double, reps: Int, done: Boolean, type: SetType = SetType.WORKING) =
        LoggedSetEntity(id = id, sessionExerciseId = se, position = pos, setType = type, weightKg = kg, reps = reps, isCompleted = done)

    private fun session(vararg ex: SessionExerciseWithSets) =
        SessionFull(WorkoutSessionEntity(id = 1, name = "Push", startedAt = start), ex.toList(), emptyList())

    @Test
    fun showsCurrentExerciseAndNextWorkingSet() {
        val full = session(
            ex(10, "Kniebeuge", 0, set(1, 10, 0, 100.0, 5, true), set(2, 10, 1, 100.0, 5, true)),
            ex(
                20, "Bankdrücken", 1,
                set(3, 20, 0, 40.0, 8, true, SetType.WARMUP),
                set(4, 20, 1, 80.0, 8, true), set(5, 20, 2, 80.0, 8, true),
                set(6, 20, 3, 80.0, 8, false), set(7, 20, 4, 80.0, 8, false),
            ),
        )
        val b = WorkoutBanners.build(full, null, null, start.toEpochMilliseconds(), WeightUnit.KG)
        assertEquals("Bankdrücken", b.title)
        assertEquals("Satz 3/4 · 80 kg × 8", b.text)
        assertEquals(start.toEpochMilliseconds(), b.startedAtMs)
        assertNull(b.restEndAtMs)
    }

    @Test
    fun runningRestGivesCountdownEndFinishedRestDoesNot() {
        val full = session(ex(10, "Kniebeuge", 0, set(1, 10, 0, 100.0, 5, true), set(2, 10, 1, 0.0, 0, false)))
        val now = start.toEpochMilliseconds() + 60_000
        val rest = RestTimerState.start(90, now)
        val b = WorkoutBanners.build(full, 10, rest, now, WeightUnit.KG)
        assertEquals(rest.endAtMs, b.restEndAtMs)
        assertEquals("Satz 2/2", b.text)
        assertNull(WorkoutBanners.build(full, 10, rest, rest.endAtMs + 1, WeightUnit.KG).restEndAtMs)
    }

    @Test
    fun emptyAndFinishedStates() {
        assertEquals("Noch keine Übung", WorkoutBanners.build(session(), null, null, 0, WeightUnit.KG).text)
        val done = session(ex(10, "Kniebeuge", 0, set(1, 10, 0, 100.0, 5, true)))
        assertEquals("Alle Sätze erledigt", WorkoutBanners.build(done, null, null, 0, WeightUnit.KG).text)
    }
}
