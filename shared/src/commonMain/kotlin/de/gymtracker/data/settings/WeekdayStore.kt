package de.gymtracker.data.settings

import de.gymtracker.data.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.DayOfWeek

/** Eigene Wochentag-Zuordnung je Plan und Tag-Position (Ablage "schedule"), mehrere Wochentage mit Komma getrennt. */
class WeekdayStore(private val prefs: KeyValueStore) {
    private val _version = MutableStateFlow(0)
    /** Zählt bei jeder Änderung hoch, damit Ansichten neu laden. */
    val version: StateFlow<Int> = _version

    fun overrides(programId: Long): Map<Int, Set<DayOfWeek>> =
        prefs.keys.mapNotNull { k ->
            val prefix = "p${programId}_d"
            if (!k.startsWith(prefix)) return@mapNotNull null
            val idx = k.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            val names = prefs.getString(k, null).orEmpty().split(',')
            DayOfWeek.entries.filter { it.name in names }.toSet().ifEmpty { null }?.let { idx to it }
        }.toMap()

    fun set(programId: Long, dayIndex: Int, days: Set<DayOfWeek>) {
        val key = "p${programId}_d$dayIndex"
        prefs.edit { if (days.isEmpty()) remove(key) else putString(key, days.sorted().joinToString(",") { it.name }) }
        _version.value++
    }

    companion object {
        const val PREFS = "schedule"
    }
}
