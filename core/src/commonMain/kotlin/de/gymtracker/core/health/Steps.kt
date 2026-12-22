package de.gymtracker.core.health

/** Schritte der letzten Tage fürs Dashboard: [days] ältester Tag zuerst, der letzte Eintrag ist heute. */
data class StepsSummary(val days: List<Long>, val goal: Int = Steps.DEFAULT_GOAL) {
    val today: Long get() = days.lastOrNull() ?: 0L

    /** Anteil des Tagesziels, auf 0..1 begrenzt. */
    val progress: Float get() = if (goal <= 0) 0f else (today.toFloat() / goal).coerceIn(0f, 1f)

    /** Durchschnitt über alle Tage der Liste (heute zählt mit, auch wenn der Tag noch läuft). */
    val average: Long get() = if (days.isEmpty()) 0L else days.sum() / days.size
}

object Steps {
    const val DEFAULT_GOAL = 10_000
    const val WINDOW_DAYS = 7

    /** Bringt die Rohwerte des Gesundheitsdienstes auf genau [WINDOW_DAYS] Einträge; null, wenn nichts gelesen wurde. */
    fun summarize(raw: List<Long>, goal: Int = DEFAULT_GOAL): StepsSummary? {
        if (raw.isEmpty()) return null
        val days = raw.map { it.coerceAtLeast(0L) }.takeLast(WINDOW_DAYS)
        return StepsSummary(List(WINDOW_DAYS - days.size) { 0L } + days, goal)
    }
}
