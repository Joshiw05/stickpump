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
    /** Installierte Version. Eine frische Installation vermerkt sie sofort als gesehen, damit das Neuerungen-Pop-up sie nie als Update zeigt. */
    private val version: String? = null,
) {

    val known: Boolean get() = prefs.getBoolean(KEY_KNOWN, false)

    /** Ob es die Installation schon vor diesem Start gab. Wird beim Anlegen gelesen, bevor [markKnown] sie als bekannt vermerkt. */
    val knownAtStart: Boolean = prefs.getBoolean(KEY_KNOWN, false)

    /** Version, für die das Neuerungen-Pop-up zuletzt gezeigt (oder bei frischer Installation übersprungen) wurde. */
    val whatsNewSeenVersion: String? get() = prefs.getString(KEY_WHATS_NEW, null)

    fun markWhatsNewSeen(version: String) {
        prefs.edit { putString(KEY_WHATS_NEW, version) }
    }

    fun markKnown() {
        if (!knownAtStart && version != null && whatsNewSeenVersion == null) markWhatsNewSeen(version)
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
        private const val KEY_WHATS_NEW = "whatsNewSeen"
        private const val KEY_HEALTH = "healthConsentPending"
    }
}
