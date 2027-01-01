package de.gymtracker.data.repo

import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.model.SetType
import de.gymtracker.core.progression.GymLoadGrid
import de.gymtracker.core.progression.LoadGrid
import de.gymtracker.core.progression.PerformedSet
import de.gymtracker.core.progression.ProgressionEngine
import de.gymtracker.core.progression.ProgressionTarget
import de.gymtracker.core.progression.SessionPerformance
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.data.db.GymDatabase

/** Gewichtsraster und Ausstattung für eine Übung in einem Gym. */
data class LoadContext(val grid: GymLoadGrid, val spec: GymLoadSpec)

/** Vorschlag aus dem Verlauf samt allem, um ihn im laufenden Training nach jedem Satz anzupassen. */
class PlannedProgress(val base: Suggestion, private val rule: ProgressionRule, private val target: ProgressionTarget, private val grid: LoadGrid) {
    fun after(done: List<PerformedSet>): Suggestion = ProgressionEngine.withinWorkout(rule, target, base, done, grid)
}

/**
 * Verbindet die Progressionsengine mit den Daten: Plan-Schema, Verlauf (nur abgeschlossene Trainings,
 * nur abgehakte Arbeitssätze), Gewichtsraster des Gyms und Deload-Markierung der Plan-Woche.
 */
class ProgressionService(
    private val db: GymDatabase,
) {
    /** Verlauf der Übung als Trainings, neuestes zuerst. */
    suspend fun history(exerciseId: Long, sessions: Int = 8): List<SessionPerformance> =
        db.sessionDao().workingSetHistory(exerciseId)
            .groupBy { it.sessionId } // LinkedHashMap: Reihenfolge der Abfrage (neueste zuerst) bleibt
            .values.take(sessions)
            .map { rows -> SessionPerformance(rows.map { PerformedSet(it.weightKg, it.reps, it.rir) }, deload = rows.first().deload) }

    /** Raster der Übung im Gym (`null` = Standard-Gym). Ohne Gym gelten Standardwerte. */
    suspend fun loadContext(exerciseId: Long, gymProfileId: Long?): LoadContext? {
        val exercise = db.exerciseDao().getWithMuscles(exerciseId)?.exercise ?: return null
        val gymDao = db.gymProfileDao()
        val gym = gymProfileId?.let { gymDao.get(it)?.profile } ?: gymDao.getDefault()
        // Eine Griffvariante läuft am selben Gerät: ohne eigenen Stapel gilt der ihrer Vorlage.
        val source = exercise.externalId?.takeIf { VariantId.grip(it) != null }?.let { db.exerciseDao().getByExternalId(VariantId.source(it)) }
        val stack = gym?.let { g -> gymDao.stackFor(g.id, exerciseId) ?: source?.let { gymDao.stackFor(g.id, it.id) } }
        val spec = gym?.loadSpec() ?: GymLoadSpec()
        return LoadContext(GymLoadGrid(exercise.equipment, spec, stack?.spec()), spec)
    }

    /**
     * Vorschlag für eine geplante Übung. `gymProfileId == null` nutzt das Standard-Gym.
     * Mit `exerciseId` wird die Progression der Planregel auf eine Ersatzübung angewendet
     * (Verlauf, Gewichtsraster und Stapel der Ersatzübung).
     * Liefert null, wenn die geplante Übung nicht (mehr) existiert oder keine Arbeitssätze hat.
     */
    suspend fun suggest(plannedExerciseId: Long, gymProfileId: Long?, exerciseId: Long? = null): Suggestion? =
        progress(plannedExerciseId, gymProfileId, exerciseId)?.base

    /** Wie [suggest], aber im laufenden Training anpassbar. */
    suspend fun progress(plannedExerciseId: Long, gymProfileId: Long?, exerciseId: Long? = null): PlannedProgress? {
        val pe = db.programDao().getPlannedWithSets(plannedExerciseId) ?: return null
        val working = pe.sets.filter { it.setType == SetType.WORKING }.sortedBy { it.position }
        val first = working.firstOrNull() ?: return null
        val target = ProgressionTarget(
            sets = working.size,
            repsMin = first.repsMin.coerceAtLeast(1),
            repsMax = first.repsMax.coerceAtLeast(first.repsMin.coerceAtLeast(1)),
            targetRir = first.targetRir,
        )
        val actualId = exerciseId ?: pe.exercise.id
        val ctx = loadContext(actualId, gymProfileId) ?: return null
        val deload = db.programDao().isDeloadWeek(plannedExerciseId) ?: false
        val rule = pe.plannedExercise.progressionRule
        return PlannedProgress(ProgressionEngine.suggest(rule, target, history(actualId), ctx.grid, deload), rule, target, ctx.grid)
    }
}
