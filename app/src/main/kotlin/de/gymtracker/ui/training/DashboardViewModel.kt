package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.stats.ProfileStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Datenquelle fürs Dashboard: aktuelles Körpergewicht (Profil, folgt der Übernahme aus Health Connect)
 * und der Verlauf der letzten 7 Gewichtsmessungen.
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val profile: ProfileStore,
    metrics: BodyMetricDao,
) : ViewModel() {
    /** Ändert sich ein Messwert, wird das Profilgewicht neu gelesen (Sync kann es gesetzt haben). */
    val bodyWeightKg: StateFlow<Double> = metrics.observeLatestWeight()
        .map { profile.bodyWeightKg }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), profile.bodyWeightKg)

    /** Letzte 7 Gewichte, älteste zuerst. */
    val weightTrend: StateFlow<List<Double>> = metrics.observeLastWeights(7)
        .map { rows -> rows.mapNotNull { it.weightKg }.reversed() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
