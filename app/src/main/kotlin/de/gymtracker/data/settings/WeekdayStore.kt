package de.gymtracker.data.settings

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.DayOfWeek

/** Eigene Wochentag-Zuordnung je Plan und Tag-Position (SharedPreferences "schedule"). */
@Singleton
class WeekdayStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    /** Zählt bei jeder Änderung hoch, damit Ansichten neu laden. */
    val version: StateFlow<Int> = _version

    fun overrides(programId: Long): Map<Int, DayOfWeek> =
        prefs.all.mapNotNull { (k, v) ->
            val prefix = "p${programId}_d"
            if (!k.startsWith(prefix)) return@mapNotNull null
            val idx = k.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            runCatching { DayOfWeek.valueOf(v as String) }.getOrNull()?.let { idx to it }
        }.toMap()

    fun set(programId: Long, dayIndex: Int, day: DayOfWeek?) {
        val key = "p${programId}_d$dayIndex"
        prefs.edit().apply { if (day == null) remove(key) else putString(key, day.name) }.apply()
        _version.value++
    }

    companion object {
        const val PREFS = "schedule"
    }
}
