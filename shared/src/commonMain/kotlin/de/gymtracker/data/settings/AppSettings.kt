package de.gymtracker.data.settings

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks

/** Welcher App-Teil beim Öffnen erscheint. */
enum class StartArea(val label: String) { WORKOUT("Workout"), NUTRITION(tr("Ernährung", "Nutrition")), LAST(tr("Zuletzt benutzt", "Last used")) }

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
    /** Beim Trainingsstart nach der Spindnummer fragen. Standard an. */
    val askLocker: Boolean = true,
    /** Session, in der der Pausentimer eingeschaltet wurde. Standard: Pausen aus (null). */
    val restEnabledSessionId: Long? = null,
    val startArea: StartArea = StartArea.WORKOUT,
    /** Beim Start nach einer neuen Version suchen (nur Android). Standard an. */
    val autoUpdateCheck: Boolean = true,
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
