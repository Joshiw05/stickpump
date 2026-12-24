package de.gymtracker.core.support

/**
 * Wann der Hinweis "Entwickler unterstützen" auf dem Dashboard erscheint: nach je [EVERY] abgeschlossenen Trainings
 * einmal. Wegtippen merkt sich den Stand, erst der nächste volle Block bringt ihn wieder. Mit gültigem
 * Mitwirkenden-Schlüssel erscheint er nie.
 */
object SupportPrompt {
    const val EVERY = 5

    /**
     * @param finished abgeschlossene Trainings insgesamt
     * @param dismissedAt Anzahl abgeschlossener Trainings, als der Hinweis zuletzt weggetippt wurde (0 = nie)
     * @param workoutRunning während eines laufenden Trainings nie
     */
    fun shouldShow(finished: Int, dismissedAt: Int, contributor: Boolean, workoutRunning: Boolean = false): Boolean =
        !contributor && !workoutRunning && finished >= EVERY && finished / EVERY > dismissedAt / EVERY
}
