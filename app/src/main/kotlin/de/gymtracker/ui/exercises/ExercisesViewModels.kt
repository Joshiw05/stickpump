package de.gymtracker.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.data.repo.ExerciseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExercisesViewModel @Inject constructor(
    private val repo: ExerciseRepository,
) : ViewModel() {

    val query = MutableStateFlow("")
    val equipment = MutableStateFlow<Set<Equipment>>(emptySet())
    val muscle = MutableStateFlow<Muscle?>(null)
    val strengthOnly = MutableStateFlow(true)

    @OptIn(ExperimentalCoroutinesApi::class)
    val exercises: StateFlow<List<ExerciseWithMuscles>> =
        combine(query, equipment, muscle) { q, e, m -> Triple(q, e, m) }
            .flatMapLatest { (q, e, m) -> repo.search(q, e, m) }
            .combine(strengthOnly) { list, only ->
                if (only) list.filter { it.exercise.category == ExerciseCategory.STRENGTH || it.exercise.isCustom } else list
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleEquipment(e: Equipment) = equipment.update { if (e in it) it - e else it + e }
    fun selectMuscle(m: Muscle?) { muscle.value = m }
}

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ExerciseRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])
    val exercise = MutableStateFlow<ExerciseWithMuscles?>(null)

    init { reload() }

    fun reload() {
        viewModelScope.launch { exercise.value = repo.get(id) }
    }

    fun setArchived(archived: Boolean) {
        viewModelScope.launch {
            repo.setArchived(id, archived)
            reload()
        }
    }
}

data class ExerciseForm(
    val id: Long = 0,
    val externalId: String? = null,
    val name: String = "",
    val equipment: Equipment = Equipment.BARBELL,
    val primary: Set<Muscle> = emptySet(),
    val secondary: Set<Muscle> = emptySet(),
    val videoUri: String = "",
    val instructions: String = "",
    val notes: String = "",
    val isCustom: Boolean = true,
    val base: ExerciseEntity? = null,
) {
    val isValid: Boolean get() = name.isNotBlank() && primary.isNotEmpty()
}

@HiltViewModel
class ExerciseEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ExerciseRepository,
) : ViewModel() {
    private val id: Long = savedState["id"] ?: 0L
    val form = MutableStateFlow(ExerciseForm())
    val loaded = MutableStateFlow(id == 0L)

    init {
        if (id != 0L) viewModelScope.launch {
            repo.get(id)?.let { e ->
                form.value = ExerciseForm(
                    id = e.exercise.id,
                    externalId = e.exercise.externalId,
                    name = e.exercise.name,
                    equipment = e.exercise.equipment,
                    primary = e.primary.toSet(),
                    secondary = e.secondary.toSet(),
                    videoUri = e.exercise.videoUri.orEmpty(),
                    instructions = e.exercise.instructions,
                    notes = e.exercise.notes,
                    isCustom = e.exercise.isCustom,
                    base = e.exercise,
                )
            }
            loaded.value = true
        }
    }

    fun update(block: (ExerciseForm) -> ExerciseForm) = form.update(block)

    fun togglePrimary(m: Muscle) = form.update {
        if (m in it.primary) it.copy(primary = it.primary - m)
        else it.copy(primary = it.primary + m, secondary = it.secondary - m)
    }

    fun toggleSecondary(m: Muscle) = form.update {
        if (m in it.secondary) it.copy(secondary = it.secondary - m)
        else it.copy(secondary = it.secondary + m, primary = it.primary - m)
    }

    fun save(onDone: (Long) -> Unit) {
        val f = form.value
        if (!f.isValid) return
        viewModelScope.launch {
            val base = f.base ?: ExerciseEntity(name = f.name, equipment = f.equipment)
            val saved = base.copy(
                id = f.id,
                name = f.name.trim(),
                equipment = f.equipment,
                videoUri = f.videoUri.trim().ifEmpty { null },
                instructions = f.instructions.trim(),
                notes = f.notes.trim(),
            )
            onDone(repo.save(saved, f.primary, f.secondary))
        }
    }
}
