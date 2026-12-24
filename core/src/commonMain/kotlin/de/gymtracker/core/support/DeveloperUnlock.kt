package de.gymtracker.core.support

/**
 * Entwickleroptionen werden freigetippt: [TAPS]-mal auf die Versionsnummer in "Version und Patchnotes".
 * Ab [HINT_FROM_REMAINING] verbleibenden Tippern kommt ein Hinweis, damit man den Fortschritt sieht.
 */
object DeveloperUnlock {
    const val TAPS = 7
    const val HINT_FROM_REMAINING = 3

    sealed interface Step {
        /** Noch nichts zu melden. */
        data object Silent : Step

        /** Noch [remaining] Tipper bis zur Freischaltung. */
        data class Countdown(val remaining: Int) : Step

        data object Unlocked : Step
    }

    /** Was nach dem [tapCount]-ten Tipper (ab 1) passiert. */
    fun step(tapCount: Int): Step {
        val remaining = TAPS - tapCount
        return when {
            remaining <= 0 -> Step.Unlocked
            remaining <= HINT_FROM_REMAINING -> Step.Countdown(remaining)
            else -> Step.Silent
        }
    }
}
