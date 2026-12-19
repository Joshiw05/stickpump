package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface SessionDao {

    @Insert suspend fun insertSession(session: WorkoutSessionEntity): Long
    @Update suspend fun updateSession(session: WorkoutSessionEntity)
    @Delete suspend fun deleteSession(session: WorkoutSessionEntity)

    @Insert suspend fun insertSessionExercise(exercise: SessionExerciseEntity): Long
    @Update suspend fun updateSessionExercise(exercise: SessionExerciseEntity)
    @Delete suspend fun deleteSessionExercise(exercise: SessionExerciseEntity)

    @Insert suspend fun insertSet(set: LoggedSetEntity): Long
    @Update suspend fun updateSet(set: LoggedSetEntity)
    @Delete suspend fun deleteSet(set: LoggedSetEntity)

    @Insert suspend fun insertCardio(log: CardioLogEntity): Long
    @Update suspend fun updateCardio(log: CardioLogEntity)
    @Delete suspend fun deleteCardio(log: CardioLogEntity)

    @Query("SELECT * FROM logged_set WHERE sessionExerciseId = :sessionExerciseId ORDER BY position DESC LIMIT 1")
    suspend fun lastSetOf(sessionExerciseId: Long): LoggedSetEntity?

    @Query("SELECT * FROM session_exercise WHERE id = :id")
    suspend fun getSessionExercise(id: Long): SessionExerciseEntity?

    @Query("SELECT * FROM workout_session WHERE id = :id")
    suspend fun getSession(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM session_exercise WHERE sessionId = :sessionId ORDER BY position")
    suspend fun exercisesOf(sessionId: Long): List<SessionExerciseEntity>

    @Query("SELECT * FROM logged_set WHERE sessionExerciseId = :sessionExerciseId ORDER BY position")
    suspend fun setsOf(sessionExerciseId: Long): List<LoggedSetEntity>

    /** Schiebt Sätze hinter `after` um `by` Plätze nach hinten, um Platz für neue Sätze zu schaffen. */
    @Query("UPDATE logged_set SET position = position + :by WHERE sessionExerciseId = :sessionExerciseId AND position > :after")
    suspend fun shiftSets(sessionExerciseId: Long, after: Int, by: Int)

    @Query("UPDATE session_exercise SET position = position + 1 WHERE sessionId = :sessionId AND position > :after")
    suspend fun shiftExercises(sessionId: Long, after: Int)

    @Query("UPDATE logged_set SET sessionExerciseId = :to WHERE id IN (:setIds)")
    suspend fun moveSets(setIds: List<Long>, to: Long)

    @Query("SELECT COUNT(*) FROM cardio_log WHERE sessionId = :sessionId")
    suspend fun cardioCount(sessionId: Long): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM session_exercise WHERE sessionId = :sessionId")
    suspend fun maxExercisePosition(sessionId: Long): Int

    @Query("SELECT COUNT(*) FROM session_exercise WHERE sessionId = :sessionId")
    suspend fun exerciseCount(sessionId: Long): Int

    @Query(
        """
        DELETE FROM logged_set WHERE isCompleted = 0 AND sessionExerciseId IN
        (SELECT id FROM session_exercise WHERE sessionId = :sessionId)
        """,
    )
    suspend fun deleteUncompletedSets(sessionId: Long)

    @Query(
        """
        DELETE FROM session_exercise WHERE sessionId = :sessionId
        AND id NOT IN (SELECT sessionExerciseId FROM logged_set)
        """,
    )
    suspend fun deleteEmptyExercises(sessionId: Long)

    @Query("DELETE FROM workout_session WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    @Query("SELECT * FROM workout_session WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getRunning(): WorkoutSessionEntity?

    /** Laufende Session (endedAt ist null), höchstens eine. */
    @Query("SELECT * FROM workout_session WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeRunning(): Flow<WorkoutSessionEntity?>

    @Transaction
    @Query("SELECT * FROM workout_session WHERE id = :id")
    fun observeFull(id: Long): Flow<SessionFull?>

    @Transaction
    @Query("SELECT * FROM workout_session WHERE id = :id")
    suspend fun getFull(id: Long): SessionFull?

    @Query("SELECT * FROM workout_session WHERE endedAt IS NOT NULL ORDER BY startedAt DESC")
    fun observeHistory(): Flow<List<WorkoutSessionEntity>>

    @Query("UPDATE workout_session SET endedAt = :endedAt WHERE id = :id")
    suspend fun finish(id: Long, endedAt: Instant)

    /** Arbeitssätze einer Übung, neueste zuerst. Grundlage für Progression und Charts. */
    @Query(
        """
        SELECT s.id AS sessionId, s.startedAt AS startedAt, l.weightKg AS weightKg,
               l.reps AS reps, l.rir AS rir, l.setType AS setType
        FROM logged_set l
        JOIN session_exercise se ON se.id = l.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        WHERE se.exerciseId = :exerciseId AND l.setType = 'WORKING' AND l.isCompleted = 1
          AND s.endedAt IS NOT NULL
        ORDER BY s.startedAt DESC, l.position ASC
        LIMIT :limit
        """,
    )
    suspend fun workingSetHistory(exerciseId: Long, limit: Int = 200): List<SetHistoryRow>

    /**
     * Gewichtetes Wochenvolumen je Muskel im Zeitraum [from, to).
     * Primär zählt 1.0, sekundär [secondaryWeight]. Nur abgeschlossene Arbeitssätze.
     */
    @Query(
        """
        SELECT m.muscle AS muscle,
               SUM(CASE WHEN m.role = 'PRIMARY' THEN 1.0 ELSE :secondaryWeight END) AS sets
        FROM logged_set l
        JOIN session_exercise se ON se.id = l.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        JOIN exercise_muscle m ON m.exerciseId = se.exerciseId
        WHERE l.setType = 'WORKING' AND l.isCompleted = 1
          AND s.startedAt >= :from AND s.startedAt < :to
        GROUP BY m.muscle
        """,
    )
    suspend fun volumeByMuscle(from: Instant, to: Instant, secondaryWeight: Double = 0.5): List<MuscleVolumeRow>
    /** Alle abgeschlossenen Arbeitssätze von Übungen mit Seed-ID, für Stärke-Levels. */
    @Query(
        """
        SELECT e.externalId AS externalId, s.startedAt AS startedAt, l.weightKg AS weightKg, l.reps AS reps, l.rir AS rir
        FROM logged_set l
        JOIN session_exercise se ON se.id = l.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        JOIN exercise e ON e.id = se.exerciseId
        WHERE l.setType = 'WORKING' AND l.isCompleted = 1 AND l.weightKg > 0
          AND s.endedAt IS NOT NULL AND e.externalId IS NOT NULL
        """,
    )
    suspend fun strengthSets(): List<StrengthSetRow>

    /** Beendete Trainings ab [from] mit Satzzahl und Tonnage (Warm-ups zählen nicht). */
    @Query(
        """
        SELECT s.startedAt AS startedAt, s.endedAt AS endedAt,
               COALESCE(SUM(CASE WHEN l.setType = 'WORKING' AND l.isCompleted = 1 THEN 1 ELSE 0 END), 0) AS workingSets,
               COALESCE(SUM(CASE WHEN l.setType != 'WARMUP' AND l.isCompleted = 1 THEN l.weightKg * l.reps ELSE 0 END), 0.0) AS tonnageKg
        FROM workout_session s
        LEFT JOIN session_exercise se ON se.sessionId = s.id
        LEFT JOIN logged_set l ON l.sessionExerciseId = se.id
        WHERE s.endedAt IS NOT NULL AND s.startedAt >= :from
        GROUP BY s.id
        ORDER BY s.startedAt
        """,
    )
    suspend fun sessionStats(from: Instant): List<SessionStatRow>

    /** Übungen mit abgeschlossenen Arbeitssätzen, zuletzt trainierte zuerst. */
    @Query(
        """
        SELECT e.id AS exerciseId, e.name AS name, MAX(s.startedAt) AS lastAt, COUNT(DISTINCT s.id) AS sessions
        FROM logged_set l
        JOIN session_exercise se ON se.id = l.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        JOIN exercise e ON e.id = se.exerciseId
        WHERE l.setType = 'WORKING' AND l.isCompleted = 1 AND s.endedAt IS NOT NULL
        GROUP BY e.id
        ORDER BY lastAt DESC
        """,
    )
    suspend fun trainedExercises(): List<TrainedExerciseRow>
}

data class StrengthSetRow(val externalId: String, val startedAt: Instant, val weightKg: Double, val reps: Int, val rir: Int?)

data class SessionStatRow(val startedAt: Instant, val endedAt: Instant?, val workingSets: Int, val tonnageKg: Double)

data class TrainedExerciseRow(val exerciseId: Long, val name: String, val lastAt: Instant, val sessions: Int)


data class MuscleVolumeRow(
    val muscle: Muscle,
    val sets: Double,
)
