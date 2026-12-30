package de.gymtracker.core.program

import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule

/** Satzschema einer geplanten Übung (einheitlich für alle Arbeitssätze). */
data class SetScheme(
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetRir: Int?,
    val restSeconds: Int,
    val progression: ProgressionRule,
) {
    init {
        require(sets in 1..20) { "sets 1..20" }
        require(repsMin in 1..100 && repsMax in repsMin..100) { "reps invalid" }
        require(targetRir == null || targetRir in 0..6) { "rir 0..6" }
    }
}

object PlanDefaults {
    /** Erlaubte Zieldauer einer Cardioübung in Minuten. */
    val CARDIO_MINUTES = 1..600
    const val CARDIO_DEFAULT_MINUTES = 20

    /** Standard beim manuellen Hinzufügen einer Übung: 2 Sätze à 8–12 Wdh., RIR 0, keine Pause, doppelte Progression. */
    val MANUAL = SetScheme(2, 8, 12, 0, 0, ProgressionRule.DOUBLE_PROGRESSION)

    /** Vorschlagswerte beim Hinzufügen einer Übung. Der Nutzer kann alles ändern. */
    fun scheme(goal: ProgramGoal, mechanic: Mechanic?): SetScheme {
        val isolation = mechanic == Mechanic.ISOLATION
        return when (goal) {
            ProgramGoal.STRENGTH ->
                if (isolation) SetScheme(3, 8, 12, 2, 90, ProgressionRule.DOUBLE_PROGRESSION)
                else SetScheme(4, 3, 6, 2, 180, ProgressionRule.LINEAR)
            ProgramGoal.HYPERTROPHY ->
                if (isolation) SetScheme(3, 10, 15, 1, 90, ProgressionRule.DOUBLE_PROGRESSION)
                else SetScheme(3, 6, 10, 2, 150, ProgressionRule.DOUBLE_PROGRESSION)
            ProgramGoal.POWERBUILDING ->
                if (isolation) SetScheme(3, 10, 15, 1, 90, ProgressionRule.DOUBLE_PROGRESSION)
                else SetScheme(3, 5, 8, 2, 150, ProgressionRule.DOUBLE_PROGRESSION)
        }
    }
}

/** Bestimmt den nächsten Trainingstag eines Plans. */
object ProgramCursor {

    /**
     * @param orderedDayIds alle Tage des Plans in Reihenfolge (Woche 1 Tag 1 .. letzte Woche letzter Tag)
     * @param lastDoneDayId zuletzt absolvierter Plantag oder null
     * @return nächster Tag, nach dem letzten Tag wieder der erste. Null bei leerem Plan.
     */
    fun next(orderedDayIds: List<Long>, lastDoneDayId: Long?): Long? {
        if (orderedDayIds.isEmpty()) return null
        val idx = orderedDayIds.indexOf(lastDoneDayId)
        return if (idx < 0) orderedDayIds.first() else orderedDayIds[(idx + 1) % orderedDayIds.size]
    }
}
