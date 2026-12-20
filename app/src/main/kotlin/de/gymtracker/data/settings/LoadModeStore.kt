package de.gymtracker.data.settings

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.gym.LoadEntryMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Eingabemodus des Gewichts je Übung (pro Seite, ohne Stange). Gespeichert werden Sätze weiterhin als Gesamtlast in kg;
 * der Modus betrifft nur Eingabe und Anzeige. SharedPreferences "load_mode", ein String "id:code,id:code".
 */
@Singleton
class LoadModeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _modes = MutableStateFlow(LoadEntryMode.parseMap(prefs.getString(KEY_MODES, null)))
    val modes: StateFlow<Map<Long, LoadEntryMode>> = _modes

    fun modeFor(exerciseId: Long): LoadEntryMode = _modes.value[exerciseId] ?: LoadEntryMode()

    fun set(exerciseId: Long, mode: LoadEntryMode) {
        val next = _modes.value.toMutableMap().apply { if (mode.isDefault) remove(exerciseId) else put(exerciseId, mode) }
        prefs.edit().putString(KEY_MODES, LoadEntryMode.formatMap(next)).apply()
        _modes.value = next
    }

    companion object {
        const val PREFS = "load_mode"
        const val KEY_MODES = "modes"
    }
}
