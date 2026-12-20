package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.LoadEntryMode
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.loadSpec
import de.gymtracker.data.settings.LoadModeStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Eingabemodus (pro Seite / ohne Stange) je Übung plus Stangengewichte des Standard-Gyms. */
@HiltViewModel
class LoadModeViewModel @Inject constructor(
    private val store: LoadModeStore,
    repo: GymRepository,
) : ViewModel() {
    val modes: StateFlow<Map<Long, LoadEntryMode>> = store.modes

    val spec: StateFlow<GymLoadSpec> = repo.observeDefault()
        .map { it?.profile?.loadSpec() ?: GymLoadSpec() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GymLoadSpec())

    fun setMode(exerciseId: Long, mode: LoadEntryMode) = store.set(exerciseId, mode)
}
