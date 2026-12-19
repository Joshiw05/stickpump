package de.gymtracker.core.workout

/** Fortschritt einer Übung innerhalb eines Supersatzes (abgehakte und geplante Arbeitssätze). */
data class SupersetMember(val id: Long, val completedSets: Int, val plannedSets: Int)

/**
 * Was nach dem Abhaken eines Satzes passiert.
 * `nextId`: Übung, mit der es weitergeht (null = nichts mehr offen). `startRest`: Pause starten.
 */
data class SupersetStep(val nextId: Long?, val startRest: Boolean)

/**
 * Ablauf eines Supersatzes: Die Übungen wechseln sich ab, die Pause beginnt erst, wenn alle Übungen
 * der Runde einen Satz haben. Hat eine Übung weniger Sätze, wird sie in späteren Runden übersprungen.
 */
object Superset {
    /**
     * @param members Übungen der Gruppe in Reihenfolge, Zähler inklusive des gerade abgehakten Satzes.
     * @param justCompletedId die Übung, deren Satz eben abgehakt wurde.
     */
    fun afterSet(members: List<SupersetMember>, justCompletedId: Long): SupersetStep {
        val idx = members.indexOfFirst { it.id == justCompletedId }
        if (idx < 0 || members.size < 2) return SupersetStep(null, true)
        val round = members[idx].completedSets
        val order = (1..members.size).map { members[(idx + it) % members.size] }
        // Noch offen in dieser Runde: Mitglieder, die diese Runde noch nicht haben, aber geplant haben.
        order.firstOrNull { it.id != justCompletedId && it.completedSets < round && it.plannedSets >= round }
            ?.let { return SupersetStep(it.id, false) }
        // Runde fertig: Pause, danach geht es mit dem nächsten Mitglied weiter, das noch Sätze offen hat.
        val next = order.firstOrNull { it.completedSets < it.plannedSets }
        return SupersetStep(next?.id, true)
    }
}
