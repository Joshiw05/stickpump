package de.gymtracker.data.settings

import de.gymtracker.data.KeyValueStore

/** Merkt sich, ob das Onboarding beim ersten Start abgeschlossen oder übersprungen wurde. */
class OnboardingStore(private val prefs: KeyValueStore) {

    val done: Boolean get() = prefs.getBoolean(KEY_DONE, false)

    fun markDone() {
        prefs.edit { putBoolean(KEY_DONE, true) }
    }

    companion object {
        const val PREFS = "onboarding"
        private const val KEY_DONE = "done"
    }
}
