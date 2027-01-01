package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedExerciseWithSets
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramDayWithExercises
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFocusEntity
import de.gymtracker.data.db.entity.ProgramFull
import de.gymtracker.data.db.entity.ProgramWeekEntity
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgramDao {
    @Query("SELECT COUNT(*) FROM program") suspend fun programCount(): Int


    @Insert suspend fun insertProgram(program: ProgramEntity): Long
    @Update suspend fun updateProgram(program: ProgramEntity)
    @Insert suspend fun insertFocus(focus: List<ProgramFocusEntity>)
    @Insert suspend fun insertWeek(week: ProgramWeekEntity): Long
    @Insert suspend fun insertDay(day: ProgramDayEntity): Long
    @Insert suspend fun insertPlannedExercise(exercise: PlannedExerciseEntity): Long
    @Insert suspend fun insertPlannedSets(sets: List<PlannedSetEntity>)

    @Update suspend fun updateWeek(week: ProgramWeekEntity)
    @Update suspend fun updateDay(day: ProgramDayEntity)
    @Update suspend fun updatePlannedExercise(exercise: PlannedExerciseEntity)

    @Query("DELETE FROM program_week WHERE id = :id") suspend fun deleteWeek(id: Long)
    @Query("DELETE FROM program_day WHERE id = :id") suspend fun deleteDay(id: Long)
    @Query("DELETE FROM planned_exercise WHERE id = :id") suspend fun deletePlannedExercise(id: Long)
    @Query("DELETE FROM planned_set WHERE plannedExerciseId = :id") suspend fun deletePlannedSets(id: Long)

    @Query("DELETE FROM program_focus WHERE programId = :programId") suspend fun deleteFocus(programId: Long)
    @Query("SELECT * FROM program WHERE isActive = 1 LIMIT 1") suspend fun getActive(): ProgramEntity?
    @Query("SELECT * FROM program_week WHERE programId = :programId ORDER BY weekIndex") suspend fun weeks(programId: Long): List<ProgramWeekEntity>
    @Query("SELECT * FROM program_day WHERE weekId = :weekId ORDER BY dayIndex") suspend fun days(weekId: Long): List<ProgramDayEntity>
    @Query("SELECT * FROM planned_exercise WHERE dayId = :dayId ORDER BY position") suspend fun exercisesOf(dayId: Long): List<PlannedExerciseEntity>
    @Transaction
    @Query("SELECT * FROM planned_exercise WHERE id = :id") suspend fun getPlannedWithSets(id: Long): PlannedExerciseWithSets?
    @Query(
        """
        SELECT w.isDeload FROM program_week w
        JOIN program_day d ON d.weekId = w.id
        JOIN planned_exercise p ON p.dayId = d.id
        WHERE p.id = :plannedExerciseId
        """,
    )
    suspend fun isDeloadWeek(plannedExerciseId: Long): Boolean?
    @Query("SELECT * FROM planned_exercise WHERE id = :id") suspend fun getPlannedExercise(id: Long): PlannedExerciseEntity?
    @Query("SELECT COALESCE(MAX(weekIndex), -1) FROM program_week WHERE programId = :programId") suspend fun maxWeekIndex(programId: Long): Int
    @Query("SELECT COALESCE(MAX(dayIndex), -1) FROM program_day WHERE weekId = :weekId") suspend fun maxDayIndex(weekId: Long): Int
    @Query("SELECT COALESCE(MAX(position), -1) FROM planned_exercise WHERE dayId = :dayId") suspend fun maxExercisePosition(dayId: Long): Int

    /** Zuletzt beendetes Training eines Plans. */
    @Query(
        """
        SELECT s.* FROM workout_session s
        JOIN program_day d ON d.id = s.programDayId
        JOIN program_week w ON w.id = d.weekId
        WHERE w.programId = :programId AND s.endedAt IS NOT NULL
        ORDER BY s.startedAt DESC LIMIT 1
        """,
    )
    suspend fun lastDone(programId: Long): WorkoutSessionEntity?

    @Query("DELETE FROM program WHERE id = :id")
    suspend fun deleteProgram(id: Long)

    @Query("SELECT * FROM program WHERE isArchived = :archived ORDER BY isActive DESC, createdAt DESC")
    fun observePrograms(archived: Boolean = false): Flow<List<ProgramEntity>>

    @Transaction
    @Query("SELECT * FROM program WHERE id = :id")
    suspend fun getFull(id: Long): ProgramFull?

    @Transaction
    @Query("SELECT * FROM program WHERE id = :id")
    fun observeFull(id: Long): Flow<ProgramFull?>

    @Transaction
    @Query("SELECT * FROM program_day WHERE id = :dayId")
    suspend fun getDay(dayId: Long): ProgramDayWithExercises?

    @Query("UPDATE program SET isArchived = :archived, isActive = CASE WHEN :archived THEN 0 ELSE isActive END WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE program SET isActive = (id = :id)")
    suspend fun setActive(id: Long)

    @Query("SELECT * FROM program WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<ProgramEntity?>

    /**
     * Kopiert einen kompletten Plan (Duplizieren). Gibt die ID der Kopie zurück.
     * Die Kopie ist nicht aktiv und nicht archiviert.
     */
    @Transaction
    suspend fun duplicate(programId: Long, newName: String, now: Instant): Long {
        val full = getFull(programId) ?: error("Program $programId not found")
        val newId = insertProgram(
            full.program.copy(id = 0, name = newName, isActive = false, isArchived = false, createdAt = now),
        )
        insertFocus(full.focus.map { it.copy(programId = newId) })
        for (week in full.weeks) {
            val weekId = insertWeek(week.week.copy(id = 0, programId = newId))
            for (day in week.days) {
                val dayId = insertDay(day.day.copy(id = 0, weekId = weekId))
                for (pe in day.exercises) {
                    val peId = insertPlannedExercise(pe.plannedExercise.copy(id = 0, dayId = dayId))
                    insertPlannedSets(pe.sets.map { it.copy(id = 0, plannedExerciseId = peId) })
                }
            }
        }
        return newId
    }

    @Query("SELECT COUNT(*) > 0 FROM program_day WHERE id = :id")
    suspend fun dayExists(id: Long): Boolean

    @Query("SELECT COUNT(*) > 0 FROM planned_exercise WHERE id = :id")
    suspend fun plannedExerciseExists(id: Long): Boolean
}
