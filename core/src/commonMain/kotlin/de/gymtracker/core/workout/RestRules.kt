package de.gymtracker.core.workout

import de.gymtracker.core.model.SetType

data class RestSet(val id: Long, val type: SetType, val parentId: Long?, val done: Boolean)

data class RestExercise(val id: Long, val supersetGroup: Int?, val sets: List<RestSet>)

enum class RestStep {
    /** Drop-Kette läuft noch: ohne Pause weiter, eine laufende Pause bleibt unberührt. */
    CONTINUE,

    /** Supersatz-Runde läuft noch: eine laufende Pause endet. */
    SKIP,
    WARMUP_REST,
    WORKING_REST,
}

/** [nextExerciseId]: Übung, mit der es im Supersatz weitergeht, sonst null. */
data class AfterSet(val step: RestStep, val nextExerciseId: Long? = null)

/**
 * Was nach dem Abhaken eines Satzes passiert, gleich für Handy und Uhr: Aufwärmsätze kurze Pause;
 * Drop-Ketten ohne Pause bis zum letzten Drop; im Supersatz erst nach der Runde.
 */
object RestRules {
    /** @param exercises Übungen in Reihenfolge, der Satz [setId] ist darin schon abgehakt. */
    fun afterSet(exercises: List<RestExercise>, setId: Long): AfterSet {
        val own = exercises.firstOrNull { e -> e.sets.any { it.id == setId } } ?: return AfterSet(RestStep.WORKING_REST)
        val set = own.sets.first { it.id == setId }
        if (set.type == SetType.WARMUP) return AfterSet(RestStep.WARMUP_REST)
        val chainRoot = if (set.type == SetType.DROP) set.parentId else set.id
        if (own.sets.any { it.type == SetType.DROP && it.parentId == chainRoot && !it.done }) return AfterSet(RestStep.CONTINUE)
        val group = own.supersetGroup ?: return AfterSet(RestStep.WORKING_REST)
        val step = Superset.afterSet(
            exercises.filter { it.supersetGroup == group }.map { e ->
                val working = e.sets.filter { it.type == SetType.WORKING }
                SupersetMember(e.id, working.count { it.done }, working.size)
            },
            own.id,
        )
        return AfterSet(if (step.startRest) RestStep.WORKING_REST else RestStep.SKIP, step.nextId)
    }
}
