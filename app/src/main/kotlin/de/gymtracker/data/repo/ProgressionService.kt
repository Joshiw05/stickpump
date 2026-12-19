package de.gymtracker.data.repo

import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.model.SetType
import de.gymtracker.core.progression.GymLoadGrid
import de.gymtracker.core.progression.PerformedSet
import de.gymtracker.core.progression.ProgressionEngine
import de.gymtracker.core.progression.ProgressionTarget
import de.gymtracker.core.progression.SessionPerformance
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.data.db.GymDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Verbindet die Progressionsengine mit den Daten: Plan-Schema, Verlauf (nur abgeschlossene Trainings,
 * nur abgehakte Arbeitssätze), Gewichtsraster des Gyms und Deload-Markierung der Plan-Woche.
 */
@Singleton
class ProgressionService @Inject constructor(
    private val db: GymDatabase,
) {
    /** Verlauf der Übung als Trainings, neuestes zuerst. */
    suspend fun history(exerciseId: Long, sessions: Int = 8): List<SessionPerformance> =
        db.sessionDao().workingSetHistory(exerciseId)
            .groupBy { it.sessionId } // LinkedHashMap: Reihenfolge der Abfrage (neueste zuerst) bleibt
            .values.take(sessions)
            .map { rows -> SessionPerformance(rows.map { PerformedSet(it.weightKg, it.reps, it.rir) }) }

    /**
     * Vorschlag für eine geplante Übung. `gymProfileId == null` nutzt das Standard-Gym.
     * Liefert null, wenn die geplante Übung nicht (mehr) existiert oder keine Arbeitssätze hat.
     */
    suspend fun suggest(plannedExerciseId: Long, gymProfileId: Long?): Suggestion? {
        val pe = db.programDao().getPlannedWithSets(plannedExerciseId) ?: return null
        val working = pe.sets.filter { it.setType == SetType.WORKING }.sortedBy { it.position }
        val first = working.firstOrNull() ?: return null
        val target = ProgressionTarget(
            sets = working.size,
            repsMin = first.repsMin.coerceAtLeast(1),
            repsMax = first.repsMax.coerceAtLeast(first.repsMin.coerceAtLeast(1)),
            targetRir = first.targetRir,
        )
        val gymDao = db.gymProfileDao()
        val gym = (gymProfileId?.let { gymDao.get(it)?.profile } ?: gymDao.getDefault())
        val stack = gym?.let { gymDao.stackFor(it.id, pe.exercise.id) }
        val grid = GymLoadGrid(pe.exercise.equipment, gym?.loadSpec() ?: GymLoadSpec(), stack?.spec())
        val deload = db.programDao().isDeloadWeek(plannedExerciseId) ?: false
        return ProgressionEngine.suggest(pe.plannedExercise.progressionRule, target, history(pe.exercise.id), grid, deload)
    }
}
