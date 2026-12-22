package de.gymtracker.data.settings

import de.gymtracker.data.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.DayOfWeek

/** Eigene Wochentag-Zuordnung je Plan und Tag-Position (Ablage "schedule"). */
class WeekdayStore(private val prefs: KeyValueStore) {
    private val _version = MutableStateFlow(0)
    /** Zählt bei jeder Änderung hoch, damit Ansichten neu laden. */
    val version: StateFlow<Int> = _version

    fun overrides(programId: Long): Map<Int, DayOfWeek> =
        prefs.keys.mapNotNull { k ->
            val prefix = "p${programId}_d"
            if (!k.startsWith(prefix)) return@mapNotNull null
            val idx = k.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            runCatching { DayOfWeek.valueOf(prefs.getString(k, null)!!) }.getOrNull()?.let { idx to it }
        }.toMap()

    fun set(programId: Long, dayIndex: Int, day: DayOfWeek?) {
        val key = "p${programId}_d$dayIndex"
        prefs.edit { if (day == null) remove(key) else putString(key, day.name) }
        _version.value++
    }

    companion object {
        const val PREFS = "schedule"
    }
}
