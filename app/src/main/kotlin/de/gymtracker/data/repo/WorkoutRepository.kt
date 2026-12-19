package de.gymtracker.data.repo

import androidx.room.withTransaction
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Ergebnis von [WorkoutRepository.finish]. */
enum class FinishResult { SAVED, DISCARDED_EMPTY }

@Singleton
class WorkoutRepository @Inject constructor(
    private val db: GymDatabase,
    private val dao: SessionDao,
) {
    /** ID der laufenden Session, direkt aus der Datenbank (unabhängig vom UI-Zustand). */
    suspend fun runningSessionId(): Long? = dao.getRunning()?.id

    fun observeRunning(): Flow<WorkoutSessionEntity?> = dao.observeRunning()
    fun observeFull(id: Long): Flow<SessionFull?> = dao.observeFull(id)
    fun observeHistory(): Flow<List<WorkoutSessionEntity>> = dao.observeHistory()
    suspend fun getFull(id: Long): SessionFull? = dao.getFull(id)

    /** Startet eine leere Session. Läuft bereits eine, wird deren ID zurückgegeben. */
    suspend fun startSession(name: String, now: Instant, gymProfileId: Long? = null): Long =
        db.withTransaction {
            dao.getRunning()?.id ?: dao.insertSession(
                WorkoutSessionEntity(name = name, startedAt = now, gymProfileId = gymProfileId),
            )
        }

    /** Fügt eine Übung hinzu, inklusive eines ersten, vorbefüllten und noch offenen Satzes. */
    suspend fun addExercise(sessionId: Long, exerciseId: Long): Long = db.withTransaction {
        val seId = dao.insertSessionExercise(
            SessionExerciseEntity(
                sessionId = sessionId,
                exerciseId = exerciseId,
                position = dao.maxExercisePosition(sessionId) + 1,
            ),
        )
        addSet(seId)
        seId
    }

    /**
     * Fügt einen offenen Satz an. Vorbefüllung: letzter Satz dieser Übung in der Session,
     * sonst der erste Arbeitssatz der letzten abgeschlossenen Session, sonst leer (0).
     */
    suspend fun addSet(sessionExerciseId: Long, type: SetType = SetType.WORKING): Long = db.withTransaction {
        val last = dao.lastSetOf(sessionExerciseId)
        val se = dao.getSessionExercise(sessionExerciseId)
        val seed = last?.let { Triple(it.weightKg, it.reps, it.rir) }
            ?: se?.let { lastPerformance(it.exerciseId).firstOrNull() }?.let { Triple(it.weightKg, it.reps, it.rir) }
        dao.insertSet(
            LoggedSetEntity(
                sessionExerciseId = sessionExerciseId,
                position = (last?.position ?: -1) + 1,
                setType = type,
                weightKg = seed?.first ?: 0.0,
                reps = seed?.second ?: 0,
                rir = seed?.third,
                isCompleted = false,
            ),
        )
    }

    suspend fun updateSet(set: LoggedSetEntity) = dao.updateSet(set)
    suspend fun deleteSet(set: LoggedSetEntity) = dao.deleteSet(set)
    suspend fun deleteSessionExercise(se: SessionExerciseEntity) = dao.deleteSessionExercise(se)
    suspend fun updateSessionExercise(se: SessionExerciseEntity) = dao.updateSessionExercise(se)
    suspend fun updateSession(session: WorkoutSessionEntity) = dao.updateSession(session)

    /**
     * Beendet die Session. Offene (nicht abgehakte) Sätze und leere Übungen werden entfernt.
     * Bleibt nichts übrig, wird die Session verworfen.
     */
    suspend fun finish(sessionId: Long, now: Instant): FinishResult = db.withTransaction {
        dao.deleteUncompletedSets(sessionId)
        dao.deleteEmptyExercises(sessionId)
        if (dao.exerciseCount(sessionId) == 0) {
            dao.deleteSessionById(sessionId)
            FinishResult.DISCARDED_EMPTY
        } else {
            dao.finish(sessionId, now)
            FinishResult.SAVED
        }
    }

    suspend fun discard(sessionId: Long) = dao.deleteSessionById(sessionId)

    /** Sätze der letzten abgeschlossenen Session für diese Übung (Arbeitssätze, in Reihenfolge). */
    suspend fun lastPerformance(exerciseId: Long): List<SetHistoryRow> {
        val rows = dao.workingSetHistory(exerciseId)
        val latest = rows.firstOrNull()?.sessionId ?: return emptyList()
        return rows.filter { it.sessionId == latest }
    }
}
