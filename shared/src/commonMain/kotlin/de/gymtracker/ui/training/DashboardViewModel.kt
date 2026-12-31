package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.health.StepsRepository
import de.gymtracker.data.health.StepsState
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import de.gymtracker.core.model.Muscle
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn

/**
 * Datenquelle fürs Dashboard: aktuelles Körpergewicht (Profil, folgt der Übernahme aus Health Connect)
 * und der Verlauf der letzten 7 Gewichtsmessungen.
 */
class DashboardViewModel(
    private val profile: ProfileStore,
    metrics: BodyMetricDao,
    private val steps: StepsRepository,
    private val stats: StatsRepository,
) : ViewModel() {
    private val _weekMuscles = MutableStateFlow<Map<Muscle, Double>>(emptyMap())
    /** Satzvolumen je Muskel in der laufenden Woche, für die Kachel "Muskeln". */
    val weekMuscles: StateFlow<Map<Muscle, Double>> = _weekMuscles
    val bodyMap get() = stats.bodyMap

    fun refreshWeek() {
        viewModelScope.launch {
            _weekMuscles.value = stats.weeklyVolume(Clock.System.now(), TimeZone.currentSystemDefault(), 1).last().muscles
        }
    }

    /** Ändert sich ein Messwert, wird das Profilgewicht neu gelesen (Sync kann es gesetzt haben). */
    val bodyWeightKg: StateFlow<Double> = metrics.observeLatestWeight()
        .map { profile.bodyWeightKg }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), profile.bodyWeightKg)

    /** Letzte 7 Gewichte, älteste zuerst. */
    val weightTrend: StateFlow<List<Double>> = metrics.observeLastWeights(7)
        .map { rows -> rows.mapNotNull { it.weightKg }.reversed() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _steps = MutableStateFlow<StepsState>(StepsState.Hidden)
    /** Schritte aus dem Gesundheitsdienst, neu gelesen bei [refreshSteps]. */
    val stepsState: StateFlow<StepsState> = _steps

    /** Berechtigung für Schritte, null wenn der Dienst keine liefert. */
    val stepsPermission: String? get() = steps.permission

    fun refreshSteps() {
        viewModelScope.launch { _steps.value = steps.load() }
    }
}
