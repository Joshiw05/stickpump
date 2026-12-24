package de.gymtracker.core.health

/** Schritte der letzten Tage fürs Dashboard: [days] ältester Tag zuerst, der letzte Eintrag ist heute. */
data class StepsSummary(val days: List<Long>, val goal: Int = Steps.DEFAULT_GOAL) {
    val today: Long get() = days.lastOrNull() ?: 0L

    /** Anteil des Tagesziels, auf 0..1 begrenzt. */
    val progress: Float get() = if (goal <= 0) 0f else (today.toFloat() / goal).coerceIn(0f, 1f)

    /** Durchschnitt über alle Tage der Liste (heute zählt mit, auch wenn der Tag noch läuft). */
    val average: Long get() = if (days.isEmpty()) 0L else days.sum() / days.size

    val total: Long get() = days.sum()
    val best: Long get() = days.maxOrNull() ?: 0L

    /** Tage, an denen das Tagesziel erreicht wurde. */
    val goalDays: Int get() = if (goal <= 0) 0 else days.count { it >= goal }
}

object Steps {
    const val DEFAULT_GOAL = 10_000
    const val MIN_GOAL = 1_000
    const val MAX_GOAL = 50_000
    const val GOAL_STEP = 500

    /** Hält ein eingegebenes oder gespeichertes Tagesziel im sinnvollen Bereich. */
    fun clampGoal(goal: Int): Int = goal.coerceIn(MIN_GOAL, MAX_GOAL)
    const val WINDOW_DAYS = 7

    /** Ohne Berechtigung für ältere Daten liefert der Gesundheitsdienst nur etwa 30 Tage. */
    const val FREE_HISTORY_DAYS = 30
    const val HISTORY_DAYS = 90

    /** Bringt die Rohwerte des Gesundheitsdienstes auf genau [window] Einträge; null, wenn nichts gelesen wurde. */
    fun summarize(raw: List<Long>, goal: Int = DEFAULT_GOAL, window: Int = WINDOW_DAYS): StepsSummary? {
        if (raw.isEmpty()) return null
        val days = raw.map { it.coerceAtLeast(0L) }.takeLast(window)
        return StepsSummary(List(window - days.size) { 0L } + days, goal)
    }
}
