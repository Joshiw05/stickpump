package de.gymtracker.data.repo

import androidx.room.withTransaction
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.dao.ProgramDao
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
    private val programDao: ProgramDao,
    private val progression: ProgressionService,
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
                WorkoutSessionEntity(name = name, startedAt = now, gymProfileId = gymProfileId ?: db.gymProfileDao().getDefault()?.id),
            )
        }

    /**
     * Startet eine Session aus einem Plantag. Übungen und Sätze kommen aus dem Plan, Gewicht und
     * Wiederholungen der Arbeitssätze aus der Progressionsengine (Deload-Woche halbiert die Sätze).
     * Ein festes Zielgewicht im Plan hat Vorrang. Alle Sätze sind offen (nicht abgehakt).
     * Läuft bereits eine Session, wird deren ID zurückgegeben.
     */
    suspend fun startFromDay(dayId: Long, now: Instant, gymProfileId: Long? = null): Long = db.withTransaction {
        dao.getRunning()?.let { return@withTransaction it.id }
        val day = programDao.getDay(dayId) ?: error("Plan day $dayId not found")
        val gymId = gymProfileId ?: db.gymProfileDao().getDefault()?.id
        val sessionId = dao.insertSession(
            WorkoutSessionEntity(
                name = day.day.name,
                startedAt = now,
                programDayId = dayId,
                gymProfileId = gymId,
            ),
        )
        for (pe in day.exercises.sortedBy { it.plannedExercise.position }) {
            val seId = dao.insertSessionExercise(
                SessionExerciseEntity(
                    sessionId = sessionId,
                    exerciseId = pe.exercise.id,
                    plannedExerciseId = pe.plannedExercise.id,
                    position = pe.plannedExercise.position,
                    supersetGroup = pe.plannedExercise.supersetGroup,
                    notes = pe.plannedExercise.notes,
                ),
            )
            val suggestion = progression.suggest(pe.plannedExercise.id, gymId)
            val planned = pe.sets.sortedBy { it.position }
            val warmups = planned.filter { it.setType != SetType.WORKING }
            val working = planned.filter { it.setType == SetType.WORKING }
                .let { w -> if (suggestion != null && suggestion.sets < w.size) w.take(suggestion.sets) else w }
            var position = 0
            for (p in warmups) {
                dao.insertSet(
                    LoggedSetEntity(
                        sessionExerciseId = seId, position = position++, setType = p.setType,
                        weightKg = p.targetWeightKg ?: 0.0, reps = p.repsMin, rir = p.targetRir, isCompleted = false,
                    ),
                )
            }
            working.forEachIndexed { i, p ->
                dao.insertSet(
                    LoggedSetEntity(
                        sessionExerciseId = seId,
                        position = position++,
                        setType = SetType.WORKING,
                        weightKg = p.targetWeightKg ?: suggestion?.weightKg ?: 0.0,
                        reps = suggestion?.reps?.getOrNull(i) ?: suggestion?.reps?.lastOrNull() ?: p.repsMin,
                        rir = suggestion?.targetRir ?: p.targetRir,
                        isCompleted = false,
                    ),
                )
            }
        }
        sessionId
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
