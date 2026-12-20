package de.gymtracker.data.body

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.health.PhaseEdits
import de.gymtracker.core.health.PhaseSpan
import de.gymtracker.core.health.WeightBand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Einstellungen der Körperanalyse: von Hand korrigierte Phasen und das Gewichtsband. Teil der Sicherung. */
data class BodyAnalysisPrefs(
    /** Null = automatische Erkennung. */
    val manualPhases: List<PhaseSpan>? = null,
    /** Null = aktuelles Gewicht (7-Tage-Schnitt). */
    val bandCenterKg: Double? = null,
    val bandToleranceKg: Double = WeightBand.DEFAULT_TOLERANCE_KG,
)

@Singleton
class BodyAnalysisStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<BodyAnalysisPrefs> = _state.asStateFlow()

    private fun read() = BodyAnalysisPrefs(
        manualPhases = PhaseEdits.decode(prefs.getString(KEY_PHASES, null)),
        bandCenterKg = if (prefs.contains(KEY_CENTER)) prefs.getFloat(KEY_CENTER, 0f).toDouble().takeIf { it > 0 } else null,
        bandToleranceKg = prefs.getFloat(KEY_TOLERANCE, WeightBand.DEFAULT_TOLERANCE_KG.toFloat()).toDouble()
            .takeIf { it in TOLERANCE_RANGE } ?: WeightBand.DEFAULT_TOLERANCE_KG,
    )

    fun setManualPhases(phases: List<PhaseSpan>?) {
        prefs.edit().apply { if (phases.isNullOrEmpty()) remove(KEY_PHASES) else putString(KEY_PHASES, PhaseEdits.encode(phases)) }.apply()
        _state.value = read()
    }

    fun setBand(centerKg: Double?, toleranceKg: Double) {
        prefs.edit().apply {
            if (centerKg == null) remove(KEY_CENTER) else putFloat(KEY_CENTER, centerKg.toFloat())
            putFloat(KEY_TOLERANCE, toleranceKg.coerceIn(TOLERANCE_RANGE).toFloat())
        }.apply()
        _state.value = read()
    }

    companion object {
        const val PREFS = "body_analysis"
        const val KEY_PHASES = "phases"
        const val KEY_CENTER = "bandCenterKg"
        const val KEY_TOLERANCE = "bandToleranceKg"
        val TOLERANCE_RANGE = 0.25..3.0
    }
}
