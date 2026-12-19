package de.gymtracker.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.repo.GymRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GymsViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {
    val profiles: StateFlow<List<GymProfileWithStacks>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String, onCreated: (Long) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch { onCreated(repo.create(name)) }
    }

    fun setDefault(id: Long) = viewModelScope.launch { repo.setDefault(id) }
}

@HiltViewModel
class GymEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: GymRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])

    val profile: StateFlow<GymProfileWithStacks?> = repo.observeAll()
        .map { list -> list.firstOrNull { it.profile.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(profile: GymProfileEntity) = viewModelScope.launch { repo.update(profile) }
    fun setDefault() = viewModelScope.launch { repo.setDefault(id) }

    /** `onResult(false)`, wenn das Profil das letzte ist und nicht gelöscht wurde. */
    fun delete(onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(repo.delete(id)) }
    }

    fun saveStack(stack: MachineStackEntity) = viewModelScope.launch { repo.saveStack(stack) }
    fun deleteStack(stack: MachineStackEntity) = viewModelScope.launch { repo.deleteStack(stack) }
}
