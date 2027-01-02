package de.gymtracker.data.settings

import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.data.KeyValueStore
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persistiert [AppSettings] in der Ablage "settings" und bietet sie als Flow an. */
class SettingsStore(private val prefs: KeyValueStore) {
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
        askLocker = prefs.getBoolean(KEY_ASK_LOCKER, true),
        restEnabledSessionId = prefs.getLong(KEY_REST_SESSION, -1L).takeIf { it >= 0 },
        startArea = StartArea.entries.firstOrNull { it.name == prefs.getString(KEY_START_AREA, null) } ?: StartArea.WORKOUT,
        autoUpdateCheck = prefs.getBoolean(KEY_AUTO_UPDATE, true),
    )

    /** Die gewählte Sprache, null solange nie gewählt wurde (dann gilt die Gerätesprache). */
    val chosenLanguage: AppLanguage? get() = storedLanguage(prefs)

    /**
     * Speichert die Sprache. Die laufende App behält ihre Sprache ([AppLocale]) bis zum Neustart,
     * damit nicht die Hälfte der Texte schon umgestellt ist.
     */
    fun setLanguage(language: AppLanguage) = prefs.edit { putString(KEY_LANGUAGE, language.name) }

    fun setStartArea(area: StartArea) {
        prefs.edit { putString(KEY_START_AREA, area.name) }
        state.value = state.value.copy(startArea = area)
    }

    /** War zuletzt die Ernährung offen? Nur für [StartArea.LAST]. */
    var lastWasNutrition: Boolean
        get() = prefs.getBoolean(KEY_LAST_NUTRITION, false)
        set(value) = prefs.edit { putBoolean(KEY_LAST_NUTRITION, value) }

    fun setAutoUpdateCheck(on: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_UPDATE, on) }
        state.value = state.value.copy(autoUpdateCheck = on)
    }

    fun setShowRir(show: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_RIR, show) }
        state.value = state.value.copy(showRir = show)
    }

    fun setShowRestTimes(show: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_REST_TIMES, show) }
        state.value = state.value.copy(showRestTimes = show)
    }

    fun setAskLocker(ask: Boolean) {
        prefs.edit { putBoolean(KEY_ASK_LOCKER, ask) }
        state.value = state.value.copy(askLocker = ask)
    }

    /** Training, in dem schon nach der Spindnummer gefragt wurde. */
    var lockerAskedSessionId: Long
        get() = prefs.getLong(KEY_LOCKER_SESSION, -1L)
        set(value) = prefs.edit { putLong(KEY_LOCKER_SESSION, value) }

    /** Schaltet den Pausentimer für genau eine Session ein oder aus; neue Trainings starten ohne Pausen. */
    fun setRestEnabled(sessionId: Long, enabled: Boolean) {
        val v = if (enabled) sessionId else null
        prefs.edit { putLong(KEY_REST_SESSION, v ?: -1L) }
        state.value = state.value.copy(restEnabledSessionId = v)
    }

    /** Liest nach einer Wiederherstellung die Datei neu ein. */
    fun reload() {
        state.value = read()
    }

    fun setUnit(unit: WeightUnit) {
        prefs.edit { putString(KEY_UNIT, unit.name) }
        state.value = state.value.copy(unit = unit)
    }

    fun setRestSeconds(seconds: Int) {
        val v = seconds.coerceIn(AppSettings.REST_RANGE)
        prefs.edit { putInt(KEY_REST, v) }
        state.value = state.value.copy(restSeconds = v)
    }

    fun setWarmupRestSeconds(seconds: Int) {
        val v = seconds.coerceIn(AppSettings.REST_RANGE)
        prefs.edit { putInt(KEY_WARMUP_REST, v) }
        state.value = state.value.copy(warmupRestSeconds = v)
    }

    fun setSecondaryWeight(weight: Double) {
        val v = weight.coerceIn(AppSettings.SECONDARY_RANGE)
        prefs.edit { putFloat(KEY_SECONDARY, v.toFloat()) }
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
        prefs.edit { putString(KEY_LANDMARKS, VolumeLandmarks.encodeOverrides(map)) }
        state.value = state.value.copy(landmarkOverrides = map)
    }

    companion object {
        const val PREFS = "settings"
        private const val KEY_LANGUAGE = "language"

        /** Die gespeicherte Wahl, null solange nie gewählt. */
        fun storedLanguage(prefs: KeyValueStore): AppLanguage? = AppLanguage.fromName(prefs.getString(KEY_LANGUAGE, null))

        /**
         * Setzt [AppLocale] für diesen Start: die gewählte Sprache, sonst die des Geräts ([deviceTag] wie "en-US"),
         * sonst Deutsch. Muss laufen, bevor die erste Oberfläche entsteht.
         */
        fun applyStartupLanguage(prefs: KeyValueStore, deviceTag: String?): AppLanguage {
            val language = storedLanguage(prefs) ?: AppLanguage.fromTag(deviceTag)
            AppLocale.language = language
            return language
        }

        private const val KEY_START_AREA = "startArea"
        private const val KEY_LAST_NUTRITION = "lastWasNutrition"
        private const val KEY_UNIT = "unit"
        private const val KEY_REST = "restSeconds"
        private const val KEY_WARMUP_REST = "warmupRestSeconds"
        private const val KEY_SECONDARY = "secondaryWeight"
        private const val KEY_LANDMARKS = "landmarks"
        private const val KEY_AUTO_UPDATE = "autoUpdateCheck"
        private const val KEY_SHOW_RIR = "showRir"
        private const val KEY_SHOW_REST_TIMES = "showRestTimes"
        private const val KEY_ASK_LOCKER = "askLocker"
        private const val KEY_LOCKER_SESSION = "lockerAskedSessionId"
        private const val KEY_REST_SESSION = "restEnabledSessionId"
    }
}
