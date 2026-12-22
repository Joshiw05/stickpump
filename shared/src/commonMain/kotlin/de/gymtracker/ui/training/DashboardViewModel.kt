package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.health.StepsRepository
import de.gymtracker.data.health.StepsState
import de.gymtracker.data.stats.ProfileStore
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
) : ViewModel() {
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
