package de.gymtracker.ui.exercises

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.catalog.ExerciseSearch
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.loadSpec
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Eine konkrete Übung als Variante einer Grundübung. */
data class ExerciseVariantItem(val item: ExerciseWithMuscles, val label: String)

/**
 * Eine Ausführung einer Maschinen-Grundübung: die herstellerneutrale Übung ([generic], fehlt sie, wird sie
 * bei Auswahl angelegt) und die Herstellergeräte derselben Bewegung als optionale Auswahl.
 */
data class MachineChoice(
    val title: String,
    val motion: String,
    val generic: ExerciseVariantItem?,
    val brands: List<ExerciseVariantItem>,
) {
    /** Vorschaubild/Animation: die neutrale Übung, sonst das erste Gerät. */
    val preview: ExerciseWithMuscles get() = (generic ?: brands.first()).item
}

/** Varianten für eine Seite oder beide (siehe ExercisesViewModel.addableVariants). */
private val LIMB_LABELS = setOf(tr("Einarmig", "Single-arm"), tr("Beidarmig", "Both arms"), tr("Abwechselnd", "Alternating"), tr("Einbeinig", "Single-leg"))

/** Grundübung mit ihren Varianten (mindestens eine). */
data class ExerciseGroup(
    val key: String,
    val name: String,
    val variants: List<ExerciseVariantItem>,
    /** Nur bei Maschinen: gleiche Bewegungen zusammengefasst, Hersteller optional. Sonst leer. */
    val machineChoices: List<MachineChoice> = emptyList(),
) {
    val first: ExerciseWithMuscles get() = variants.first().item
    /** Anzahl der wählbaren Ausführungen (bei Maschinen ohne die optionalen Herstellergeräte). */
    val choiceCount: Int get() = if (machineChoices.isNotEmpty()) machineChoices.size else variants.size
}

class ExercisesViewModel(
    private val repo: ExerciseRepository,
    gymRepo: GymRepository,
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    savedState: androidx.lifecycle.SavedStateHandle = androidx.lifecycle.SavedStateHandle(),
) : ViewModel() {

    /** Hersteller- und Linienfilter (Gerätekatalog). */
    val brand = MutableStateFlow<String?>(null)
    val line = MutableStateFlow<String?>(null)

    fun selectBrand(b: String?) { brand.value = b; line.value = null }
    fun selectLine(l: String?) { line.value = if (line.value == l) null else l }

    val query = MutableStateFlow("")
    val equipment = MutableStateFlow<Set<Equipment>>(emptySet())
    /** Vorauswahl aus dem Übungs-Browser (Route `exercises/muscle/{muscle}`). */
    val muscle = MutableStateFlow(savedState.get<String>("muscle")?.let { m -> Muscle.entries.firstOrNull { it.name == m } })
    val strengthOnly = MutableStateFlow(true)
    /** Nur Cardio, auch als Vorauswahl über die Route `exercises/muscle/CARDIO`. */
    val cardioOnly = MutableStateFlow(savedState.get<String>("muscle") == ExerciseCategory.CARDIO.name)
    /** Unterkategorie des gewählten Muskels (z. B. obere Brust), null = alle. */
    val subgroup = MutableStateFlow<de.gymtracker.core.model.MuscleSubgroup?>(null)

    /** Nur Übungen mit Equipment, das im Standard-Gym verfügbar ist. */
    val gymOnly = MutableStateFlow(false)
    private val gymEquipment: Flow<Set<Equipment>?> = gymRepo.observeDefault().map { it?.profile?.equipment }

    @OptIn(ExperimentalCoroutinesApi::class)
    val exercises: StateFlow<List<ExerciseWithMuscles>> =
        combine(equipment, muscle) { e, m -> e to m }
            .flatMapLatest { (e, m) -> repo.search("", e, m) }
            .combine(query) { list, q ->
                val words = ExerciseSearch.words(q)
                if (words.isEmpty()) list else list.filter { ExerciseSearch.matches(words, searchText(it)) }
            }
            .combine(combine(strengthOnly, cardioOnly, query) { s, c, q -> Triple(s, c, q.isNotBlank()) }) { list, (strength, cardio, searching) ->
                when {
                    cardio -> list.filter { it.exercise.category == ExerciseCategory.CARDIO }
                    // Eine Suche findet auch Cardio, ohne dass man erst den Filter umstellen muss.
                    strength -> list.filter {
                        it.exercise.category == ExerciseCategory.STRENGTH || it.exercise.isCustom || (searching && it.exercise.category == ExerciseCategory.CARDIO)
                    }
                    else -> list
                }
            }
            .combine(combine(brand, line) { b, l -> b to l }) { list, (b, l) ->
                if (b == null && l == null) list else list.filter { catalog.index.matches(it.exercise.externalId, b, l) }
            }
            .combine(subgroup) { list, sub ->
                if (sub == null) list
                else list.filter { de.gymtracker.core.model.MuscleSubgroup.classify(sub.muscle, it.exercise.nameEn, it.exercise.name) == sub }
            }
            .combine(gymOnly) { list, only -> list to only }
            .combine(gymEquipment) { (list, only), available ->
                if (only && available != null) list.filter { e ->
                    // Maschinen und Übungen mit eigenem Gerät: Equipment genügt; freie Übungen mit Bank brauchen die Hantelbank.
                    e.exercise.equipment in available &&
                        (Equipment.BENCH in available || e.exercise.equipment == Equipment.MACHINE || !de.gymtracker.core.machines.MotionResolver.needsBench(catalog.motionFor(e.exercise, e.primary)))
                } else list
            }
            // Filtern und Gruppieren laufen bei jedem Buchstaben über den ganzen Katalog, deshalb nicht auf dem Oberflächen-Thread.
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Übungen zu Grundübungen zusammengefasst; Stange, Griff, Attachment oder Maschine sind die Varianten. */
    val groups: StateFlow<List<ExerciseGroup>> = exercises
        .map { list -> group(list) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val variantCache = de.gymtracker.data.ConcurrentCache<Pair<Long, String>, de.gymtracker.core.catalog.ExerciseVariant>()

    fun variantOf(ex: ExerciseWithMuscles): de.gymtracker.core.catalog.ExerciseVariant =
        variantCache.getOrPut(ex.exercise.id to ex.exercise.name) {
            // Cardiogeräte sind je eine eigene Übung, keine Varianten einer Grundübung.
            if (ex.exercise.category == ExerciseCategory.CARDIO) {
                return@getOrPut de.gymtracker.core.catalog.ExerciseVariant("cardio:${ex.exercise.id}", ex.exercise.name, "Standard")
            }
            val pattern = if (ex.exercise.equipment == Equipment.MACHINE) catalog.motionFor(ex.exercise, ex.primary).id else null
            de.gymtracker.core.catalog.ExerciseGrouping.of(ex.exercise.name, ex.exercise.equipment, pattern)
        }

    private val searchCache = de.gymtracker.data.ConcurrentCache<Pair<Long, String>, String>()

    /** Deutsche und englische Namen der Übung und ihrer Maschinen-Hauptübung, unabhängig von der App-Sprache. */
    private fun searchText(ex: ExerciseWithMuscles): String = searchCache.getOrPut(ex.exercise.id to ex.exercise.name) {
        val e = ex.exercise
        val machine = if (e.equipment == Equipment.MACHINE) {
            de.gymtracker.core.catalog.ExerciseGrouping.machineSearchNames(catalog.motionFor(e, ex.primary).id)
        } else emptyList()
        ExerciseSearch.haystack(listOfNotNull(e.name, e.nameEn, catalog.germanName(e.externalId), variantOf(ex).baseName) + machine)
    }

    private fun group(list: List<ExerciseWithMuscles>): List<ExerciseGroup> =
        list.groupBy { variantOf(it).baseKey }
            .map { (key, items) ->
                val variants = items.map { ExerciseVariantItem(it, variantOf(it).variantLabel) }
                    .sortedWith(compareBy({ it.item.exercise.isCustom }, { it.label }))
                ExerciseGroup(key, variantOf(items.first()).baseName, variants, if (key.startsWith("machine:")) machineChoices(variants) else emptyList())
            }
            .sortedBy { it.name.lowercase() }

    /**
     * Fasst Maschinenvarianten nach Bewegung zusammen: jede herstellerneutrale Übung ist eine Ausführung,
     * Herstellergeräte hängen als optionale Auswahl an der ersten neutralen Übung derselben Bewegung.
     * Bewegungen nur mit Herstellergeräten bekommen eine neutrale Ausführung, die bei Auswahl angelegt wird.
     */
    private fun machineChoices(variants: List<ExerciseVariantItem>): List<MachineChoice> {
        val info = variants.map { it to variantOf(it.item) }
        val neutral = info.filter { it.second.brand == null }
        val branded = info.filter { it.second.brand != null }
        val motions = info.mapNotNull { it.second.motion }.distinct()
        val base = info.first().second.baseName
        fun titleFor(motion: String) =
            if (motions.size > 1) de.gymtracker.core.catalog.ExerciseGrouping.motionLabel(motion)?.let { "$base ($it)" } ?: base else base
        // Geräte hängen an der neutralen Übung derselben Bewegung, deren Name am besten passt
        // (z. B. Wadenmaschine an "Wadenheben stehend", nicht an "Schulterheben an der Wadenmaschine").
        fun words(n: String) = n.lowercase().split(Regex("""[^a-zäöüß]+""")).filter { it.length > 3 }.toSet()
        val home = branded.associate { (b, ev) ->
            val candidates = neutral.filter { it.second.motion == ev.motion }
            val bw = words(b.item.exercise.name)
            b.item.exercise.id to candidates.maxByOrNull { c -> words(c.first.item.exercise.name).count { w -> bw.any { it.startsWith(w) || w.startsWith(it) } } }?.first?.item?.exercise?.id
        }
        val choices = mutableListOf<MachineChoice>()
        val taken = mutableSetOf<String>()
        neutral.forEach { (v, ev) ->
            val motion = ev.motion.orEmpty()
            taken += motion
            val brands = branded.filter { home[it.first.item.exercise.id] == v.item.exercise.id }.map { it.first }
            choices += MachineChoice(v.item.exercise.name, motion, v, brands)
        }
        branded.groupBy { it.second.motion.orEmpty() }
            .filterKeys { it !in taken }
            .forEach { (motion, items) -> choices += MachineChoice(titleFor(motion), motion, null, items.map { it.first }) }
        return choices
    }

    /**
     * Legt die herstellerneutrale Übung einer Ausführung an (Kopie des ersten Geräts ohne Hersteller,
     * Animation über das Bewegungsmuster) oder findet die schon angelegte, und meldet die ID.
     */
    fun pickNeutral(choice: MachineChoice, onPicked: (Long) -> Unit) {
        choice.generic?.let { onPicked(it.item.exercise.id); return }
        val option = de.gymtracker.data.machines.MovementOption(choice.title, null, choice.brands.map { it.label to it.item })
        viewModelScope.launch { onPicked(de.gymtracker.data.machines.MachineVariants.ensureNeutral(repo, catalog, option)) }
    }

    /**
     * Übung, die beim Antippen der Grundübung direkt geöffnet wird, oder null für das Auswahlblatt:
     * nur bei genau einer Variante, die herstellerneutral ist (oder keine Maschine), und ohne anlegbare Varianten.
     */
    fun directPick(group: ExerciseGroup): Long? {
        if (group.variants.size != 1) return null
        if (group.machineChoices.any { it.generic == null }) return null
        if (addableVariants(group).isNotEmpty()) return null
        return group.first.exercise.id
    }

    /** Varianten, die für eine Grundübung zusätzlich angelegt werden können (fehlende Stangen/Attachments). */
    fun addableVariants(group: ExerciseGroup): List<String> {
        val existing = group.variants.map { it.label.lowercase() }
        val options = when {
            group.key.startsWith("cable:") -> de.gymtracker.core.catalog.ExerciseGrouping.CABLE_ATTACHMENTS
            group.key.startsWith("free:") -> de.gymtracker.core.catalog.ExerciseGrouping.FREE_IMPLEMENTS.keys.toList()
            else -> emptyList()
        }
        return (options + limbOptions(group)).filter { o -> existing.none { o.lowercase() in it } }
    }

    /**
     * Ausführungsvarianten für eine Seite oder beide: Oberkörper mit Kurzhantel, Kettlebell oder Kabel
     * einarmig/beidarmig (Kurzhantel und Kettlebell auch abwechselnd), Beine an Kabel und Maschine einbeinig.
     * Die Animation zeigt die Variante über den Namen (MotionResolver.limbModeOf).
     */
    private fun limbOptions(group: ExerciseGroup): List<String> {
        val ex = group.first.exercise
        if (ex.category != de.gymtracker.core.model.ExerciseCategory.STRENGTH) return emptyList()
        val regions = group.first.primary.map { it.region }.toSet()
        val legs = de.gymtracker.core.model.BodyRegion.LEGS in regions
        val upper = regions.any { it != de.gymtracker.core.model.BodyRegion.LEGS && it != de.gymtracker.core.model.BodyRegion.CORE }
        val equipment = group.variants.map { it.item.exercise.equipment }.toSet()
        val free = equipment.any { it == Equipment.DUMBBELL || it == Equipment.KETTLEBELL }
        return buildList {
            if (upper && !legs && (free || Equipment.CABLE in equipment)) {
                add(tr("Einarmig", "Single-arm")); add(tr("Beidarmig", "Both arms"))
                if (free) add(tr("Abwechselnd", "Alternating"))
            }
            if (legs && (Equipment.CABLE in equipment || Equipment.MACHINE in equipment)) add(tr("Einbeinig", "Single-leg"))
        }
    }

    /** Legt die Grundübung mit einer neuen Stange oder einem Attachment als eigene Übung an und meldet die ID. */
    fun addVariant(group: ExerciseGroup, label: String, onCreated: (Long) -> Unit) {
        // Seitenvarianten (einarmig …) mit der Kurzhantel-/Kettlebell-Version als Vorlage, sonst die erste Variante.
        val base = group.variants.firstOrNull { label in LIMB_LABELS && it.item.exercise.equipment in setOf(Equipment.DUMBBELL, Equipment.KETTLEBELL, Equipment.CABLE) }?.item ?: group.first
        val equipment = if (group.key.startsWith("free:")) {
            de.gymtracker.core.catalog.ExerciseGrouping.FREE_IMPLEMENTS[label] ?: base.exercise.equipment
        } else base.exercise.equipment
        viewModelScope.launch {
            val id = repo.save(
                base.exercise.copy(
                    id = 0, externalId = null, name = "${group.name} – $label", equipment = equipment,
                    imagePaths = emptyList(), videoUri = null, notes = "", isArchived = false,
                ),
                base.primary.toSet(),
                base.secondary.toSet(),
            )
            onCreated(id)
        }
    }

    fun toggleEquipment(e: Equipment) = equipment.update { if (e in it) it - e else it + e }
    fun clearFilters() {
        brand.value = null; line.value = null; equipment.value = emptySet(); muscle.value = null; subgroup.value = null
    }
    fun selectMuscle(m: Muscle?) { muscle.value = m; subgroup.value = null }
    fun selectSubgroup(s: de.gymtracker.core.model.MuscleSubgroup?) { subgroup.value = s }
}

class ExerciseDetailViewModel(
    savedState: SavedStateHandle,
    private val repo: ExerciseRepository,
    private val gymRepo: GymRepository,
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    private val workouts: de.gymtracker.data.repo.WorkoutRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])
    val exercise = MutableStateFlow<ExerciseWithMuscles?>(null)

    /** Letzte Trainingstage mit dieser Übung. */
    val history = MutableStateFlow<List<de.gymtracker.data.repo.ExerciseDay>>(emptyList())

    /** Standard-Gym mit seinen Stapeln, für den Abschnitt "Gewichtsstapel". */
    val gym: StateFlow<GymProfileWithStacks?> = gymRepo.observeDefault()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveStack(stack: MachineStackEntity) {
        viewModelScope.launch { gymRepo.saveStack(stack) }
    }

    fun deleteStack(stack: MachineStackEntity) {
        viewModelScope.launch { gymRepo.deleteStack(stack) }
    }

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            exercise.value = repo.get(id)
            history.value = workouts.recentDays(id)
        }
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

class ExerciseEditViewModel(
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
