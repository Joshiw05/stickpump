package de.gymtracker.data.settings

import de.gymtracker.data.KeyValueStore

/**
 * Merker "diese Installation ist bekannt". Liegt in eigenen Prefs, die von der Android-Sicherung
 * ausgeschlossen sind (backup_rules.xml, data_extraction_rules.xml). Fehlt er bei einer frischen
 * Installation, aber die Datenbank hat schon Trainings oder Pläne, wurden sie aus dem Google-Konto wiederhergestellt.
 */
class InstallStore(
    private val prefs: KeyValueStore,
    /** Frisch installiert (kein Update einer älteren Version). Nur dann können Daten aus einer Systemsicherung stammen. */
    val freshInstall: Boolean,
) {

    val known: Boolean get() = prefs.getBoolean(KEY_KNOWN, false)

    fun markKnown() {
        prefs.edit { putBoolean(KEY_KNOWN, true) }
    }

    /**
     * Nach einer Wiederherstellung muss die Health-Zustimmung neu eingeholt werden: Berechtigungen reisen nicht mit der Sicherung,
     * und das Onboarding mit dem Health-Schritt entfällt. Liegt hier, weil diese Prefs nie Teil einer Sicherung sind.
     */
    val healthConsentPending: Boolean get() = prefs.getBoolean(KEY_HEALTH, false)

    fun setHealthConsentPending(pending: Boolean) {
        prefs.edit { putBoolean(KEY_HEALTH, pending) }
    }

    companion object {
        const val PREFS = "install"
        private const val KEY_KNOWN = "known"
        private const val KEY_HEALTH = "healthConsentPending"
    }
}
