package de.gymtracker.data.settings

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Welcher App-Teil beim Öffnen erscheint. */
enum class StartArea(val label: String) { WORKOUT("Workout"), NUTRITION("Ernährung"), LAST("Zuletzt benutzt") }

/** Alle App-Einstellungen. Gewichte werden intern immer in kg gespeichert, [unit] betrifft nur Anzeige und Eingabe. */
data class AppSettings(
    val unit: WeightUnit = WeightUnit.KG,
    val restSeconds: Int = DEFAULT_REST_SECONDS,
    val warmupRestSeconds: Int = DEFAULT_WARMUP_REST_SECONDS,
    val secondaryWeight: Double = DEFAULT_SECONDARY_WEIGHT,
    val landmarkOverrides: Map<Muscle, VolumeLandmarks> = emptyMap(),
    /** RIR im Training und in Plänen anzeigen. Standard aus. */
    val showRir: Boolean = false,
    /** Pausenzeiten in Plänen anzeigen. Standard aus. */
    val showRestTimes: Boolean = false,
    /** Session, in der der Pausentimer eingeschaltet wurde. Standard: Pausen aus (null). */
    val restEnabledSessionId: Long? = null,
    val startArea: StartArea = StartArea.WORKOUT,
) {
    fun restEnabledFor(sessionId: Long?): Boolean = sessionId != null && sessionId == restEnabledSessionId

    fun landmarks(m: Muscle): VolumeLandmarks = landmarkOverrides[m] ?: VolumeLandmarks.defaults(m)

    companion object {
        const val DEFAULT_REST_SECONDS = 120
        const val DEFAULT_WARMUP_REST_SECONDS = 60
        const val DEFAULT_SECONDARY_WEIGHT = 0.5
        val REST_RANGE = 15..900
        val SECONDARY_RANGE = 0.0..1.0
    }
}

/** Persistiert [AppSettings] in SharedPreferences "settings" und bietet sie als Flow an. */
@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = state.asStateFlow()
    val current: AppSettings get() = state.value

    private fun read() = AppSettings(
        unit = runCatching { WeightUnit.valueOf(prefs.getString(KEY_UNIT, null) ?: "KG") }.getOrDefault(WeightUnit.KG),
        restSeconds = prefs.getInt(KEY_REST, AppSettings.DEFAULT_REST_SECONDS).coerceIn(AppSettings.REST_RANGE),
        warmupRestSeconds = prefs.getInt(KEY_WARMUP_REST, AppSettings.DEFAULT_WARMUP_REST_SECONDS).coerceIn(AppSettings.REST_RANGE),
        secondaryWeight = prefs.getFloat(KEY_SECONDARY, AppSettings.DEFAULT_SECONDARY_WEIGHT.toFloat()).toDouble()
            .coerceIn(AppSettings.SECONDARY_RANGE),
        landmarkOverrides = VolumeLandmarks.decodeOverrides(prefs.getString(KEY_LANDMARKS, null)),
        showRir = prefs.getBoolean(KEY_SHOW_RIR, false),
        showRestTimes = prefs.getBoolean(KEY_SHOW_REST_TIMES, false),
        restEnabledSessionId = prefs.getLong(KEY_REST_SESSION, -1L).takeIf { it >= 0 },
        startArea = StartArea.entries.firstOrNull { it.name == prefs.getString(KEY_START_AREA, null) } ?: StartArea.WORKOUT,
    )

    fun setStartArea(area: StartArea) {
        prefs.edit().putString(KEY_START_AREA, area.name).apply()
        state.value = state.value.copy(startArea = area)
    }

    /** War zuletzt die Ernährung offen? Nur für [StartArea.LAST]. */
    var lastWasNutrition: Boolean
        get() = prefs.getBoolean(KEY_LAST_NUTRITION, false)
        set(value) = prefs.edit().putBoolean(KEY_LAST_NUTRITION, value).apply()

    fun setShowRir(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_RIR, show).apply()
        state.value = state.value.copy(showRir = show)
    }

    fun setShowRestTimes(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_REST_TIMES, show).apply()
        state.value = state.value.copy(showRestTimes = show)
    }

    /** Schaltet den Pausentimer für genau eine Session ein oder aus; neue Trainings starten ohne Pausen. */
    fun setRestEnabled(sessionId: Long, enabled: Boolean) {
        val v = if (enabled) sessionId else null
        prefs.edit().putLong(KEY_REST_SESSION, v ?: -1L).apply()
        state.value = state.value.copy(restEnabledSessionId = v)
    }

    /** Liest nach einer Wiederherstellung die Datei neu ein. */
    fun reload() {
        state.value = read()
    }

    fun setUnit(unit: WeightUnit) {
        prefs.edit().putString(KEY_UNIT, unit.name).apply()
        state.value = state.value.copy(unit = unit)
    }

    fun setRestSeconds(seconds: Int) {
        val v = seconds.coerceIn(AppSettings.REST_RANGE)
        prefs.edit().putInt(KEY_REST, v).apply()
        state.value = state.value.copy(restSeconds = v)
    }

    fun setWarmupRestSeconds(seconds: Int) {
        val v = seconds.coerceIn(AppSettings.REST_RANGE)
        prefs.edit().putInt(KEY_WARMUP_REST, v).apply()
        state.value = state.value.copy(warmupRestSeconds = v)
    }

    fun setSecondaryWeight(weight: Double) {
        val v = weight.coerceIn(AppSettings.SECONDARY_RANGE)
        prefs.edit().putFloat(KEY_SECONDARY, v.toFloat()).apply()
        state.value = state.value.copy(secondaryWeight = v)
    }

    /** Setzt die Richtwerte eines Muskels; gleich dem Standard entfernt die Überschreibung. */
    fun setLandmarks(muscle: Muscle, landmarks: VolumeLandmarks) {
        val map = state.value.landmarkOverrides.toMutableMap()
        if (landmarks == VolumeLandmarks.defaults(muscle)) map.remove(muscle) else map[muscle] = landmarks
        writeLandmarks(map)
    }

    fun resetLandmarks() = writeLandmarks(emptyMap())

    private fun writeLandmarks(map: Map<Muscle, VolumeLandmarks>) {
        prefs.edit().putString(KEY_LANDMARKS, VolumeLandmarks.encodeOverrides(map)).apply()
        state.value = state.value.copy(landmarkOverrides = map)
    }

    companion object {
        const val PREFS = "settings"
        private const val KEY_START_AREA = "startArea"
        private const val KEY_LAST_NUTRITION = "lastWasNutrition"
        private const val KEY_UNIT = "unit"
        private const val KEY_REST = "restSeconds"
        private const val KEY_WARMUP_REST = "warmupRestSeconds"
        private const val KEY_SECONDARY = "secondaryWeight"
        private const val KEY_LANDMARKS = "landmarks"
        private const val KEY_SHOW_RIR = "showRir"
        private const val KEY_SHOW_REST_TIMES = "showRestTimes"
        private const val KEY_REST_SESSION = "restEnabledSessionId"
    }
}
