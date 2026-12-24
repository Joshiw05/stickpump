package de.gymtracker.data.settings

import de.gymtracker.core.support.ContributorKey
import de.gymtracker.data.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Merkt sich für "Entwickler unterstützen", wann der Hinweis weggetippt wurde und ob ein gültiger Mitwirkenden-Schlüssel eingetragen ist. */
class SupportStore(private val prefs: KeyValueStore) {
    private val _dismissedAt = MutableStateFlow(prefs.getInt(KEY_DISMISSED_AT, 0))
    /** Anzahl abgeschlossener Trainings beim letzten Wegtippen, 0 = nie. */
    val dismissedAt: StateFlow<Int> = _dismissedAt.asStateFlow()

    // Der Schlüssel wird bei jedem Start neu geprüft, ein gespeicherter ungültiger Wert zählt nicht.
    private val _contributor = MutableStateFlow(prefs.getString(KEY_TOKEN, null)?.let { ContributorKey.verify(it) })
    /** Name aus dem gültigen Mitwirkenden-Schlüssel, null = keiner eingetragen. */
    val contributor: StateFlow<String?> = _contributor.asStateFlow()

    private val _developerOptions = MutableStateFlow(prefs.getBoolean(KEY_DEVELOPER, false))
    /** Entwickleroptionen sind freigetippt und erscheinen in den Einstellungen. */
    val developerOptions: StateFlow<Boolean> = _developerOptions.asStateFlow()

    fun setDeveloperOptions(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DEVELOPER, enabled) }
        _developerOptions.value = enabled
    }

    fun dismiss(finishedWorkouts: Int) {
        prefs.edit { putInt(KEY_DISMISSED_AT, finishedWorkouts) }
        _dismissedAt.value = finishedWorkouts
    }

    /** Speichert den Schlüssel nur, wenn er gültig ist. */
    fun setContributorKey(token: String): Boolean {
        val name = ContributorKey.verify(token) ?: return false
        prefs.edit { putString(KEY_TOKEN, token.trim()) }
        _contributor.value = name
        return true
    }

    fun clearContributorKey() {
        prefs.edit { remove(KEY_TOKEN) }
        _contributor.value = null
    }

    companion object {
        const val PREFS = "support"
        private const val KEY_DISMISSED_AT = "dismissedAt"
        private const val KEY_DEVELOPER = "developerOptions"
        private const val KEY_TOKEN = "contributorKey"
    }
}
