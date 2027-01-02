package de.gymtracker.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.machines.MotionSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GymsViewModel(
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

/** Ein Gerät in der Auswahl; mehrere [ids], wenn es je Griff eine eigene Übung gibt. */
data class GymMachine(val name: String, val ids: Set<String>, val motion: MotionSpec) {
    /** "Gym80 · Beinbeuger liegend (3002)" zerlegt in Gerät und Modell; ohne Hersteller gibt es kein Modell. */
    val title: String get() = if (" · " in name) name.substringAfter(" · ").substringBeforeLast(" (") else name
    val model: String? get() = if (" · " in name) name.substringAfterLast(" (", "").removeSuffix(")").ifEmpty { null } else null

    fun isIn(chosen: Set<String>) = ids.any { it in chosen }
}

/** Eine Serie eines Herstellers, oder ohne [maker] die übrigen Geräte und Cardio. */
data class MachineSection(val title: String, val maker: String?, val machines: List<GymMachine>) {
    val line: String get() = maker?.let { title.removePrefix(it).trim() } ?: title
    val ids: Set<String> = machines.flatMap { it.ids }.toSet()
}

class GymEditViewModel(
    savedState: SavedStateHandle,
    private val repo: GymRepository,
    exercises: ExerciseRepository,
    private val catalog: MachineCatalog,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])

    val profile: StateFlow<GymProfileWithStacks?> = repo.observeAll()
        .map { list -> list.firstOrNull { it.profile.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Alle mitgelieferten Geräte nach Hersteller und Serie, danach die ohne Hersteller und Cardio. */
    val machines: StateFlow<List<MachineSection>> = exercises.search("", setOf(Equipment.MACHINE), null).map(::sections)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun sections(list: List<ExerciseWithMuscles>): List<MachineSection> {
        val devices = catalog.seeds.associate { it.machine.externalId to it.machine }
        return list.filter { e ->
            val id = e.exercise.externalId
            !e.exercise.isCustom && id != null && VariantId.source(id) == id && !id.startsWith(MachineCatalog.PATTERN_PREFIX)
        }.groupBy { e ->
            val device = devices[e.exercise.externalId]
            when {
                device != null -> 0 to "${device.brand} ${device.line}"
                e.exercise.category != ExerciseCategory.CARDIO -> 1 to tr("Ohne Hersteller", "No brand")
                else -> 2 to tr("Cardiogeräte", "Cardio machines")
            }
        }.entries.sortedWith(compareBy({ it.key.first }, { it.key.second })).map { (key, items) ->
            MachineSection(
                key.second, items.firstNotNullOfOrNull { devices[it.exercise.externalId]?.brand },
                items.groupBy { catalog.placeOf(it).brand ?: it.exercise.name }
                    .map { (name, same) -> GymMachine(name, same.mapNotNull { it.exercise.externalId }.toSet(), same.first().let { catalog.motionFor(it.exercise, it.primary) }) }.sortedBy { it.name.lowercase() },
            )
        }
    }

    fun setMachines(ids: Set<String>, available: Boolean) = viewModelScope.launch {
        repo.setMachines(id, ids, available, machines.value.flatMap { it.ids }.toSet())
    }

    fun save(profile: GymProfileEntity) = viewModelScope.launch { repo.update(profile) }
    fun setDefault() = viewModelScope.launch { repo.setDefault(id) }

    /** `onResult(false)`, wenn das Profil das letzte ist und nicht gelöscht wurde. */
    fun delete(onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(repo.delete(id)) }
    }

    fun saveStack(stack: MachineStackEntity) = viewModelScope.launch { repo.saveStack(stack) }
    fun deleteStack(stack: MachineStackEntity) = viewModelScope.launch { repo.deleteStack(stack) }
}
