package de.gymtracker.ui.exercises

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.catalog.ExerciseSearch
import de.gymtracker.core.catalog.ExerciseTypes
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripAxes
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.data.machines.MachineVariants
import de.gymtracker.data.machines.MovementOption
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
import de.gymtracker.data.repo.hasMachine
import de.gymtracker.data.repo.loadSpec
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Eine Ausführung eines Übungstyps: allgemein, mit einer Hantel, besondere Ausführung oder Herstellergerät.
 * [members] sind die vorhandenen Übungen je Griff, die erste ist die Vorlage für weitere Griffe.
 */
data class ExerciseOption(
    val key: String,
    /** Gespeicherter deutscher Wert, leer = allgemein. */
    val label: String,
    val title: String,
    val isDevice: Boolean,
    val axes: GripAxes,
    val members: List<Pair<Grip, ExerciseWithMuscles>>,
    /** Herstellerneutrale Ausführung, die erst bei der Auswahl angelegt wird. */
    val create: MovementOption? = null,
    /** Bei Geräten die herstellerneutrale Ausführung (deutscher Wert), zu der sie gehören. */
    val generic: String = "",
) {
    val preview: ExerciseWithMuscles get() = members.firstOrNull()?.second ?: create!!.preview

    /** "Gym80 · Brustpresse sitzend (3016)" zerlegt in Hersteller und Gerät, für die Liste nach Herstellern. */
    val maker: String get() = title.substringBefore(" · ")
    val model: String get() = title.substringAfter(" · ")

    /** "Einarmig", "Abwechselnd" usw. und die Ausführung ohne diesen Zusatz; doppelte Übungen ("id:") stehen für sich. */
    val limb: String? get() = if (key.startsWith("id:")) null else label.split(" · ").firstOrNull { it in ExerciseTypes.LIMBS }
    val base: String get() = if (key.startsWith("id:")) key else label.split(" · ").filter { it !in ExerciseTypes.LIMBS }.joinToString(" · ")

    /** Vorhandene Übung zu [grip]. "Mittel" ist der Normalfall: Ohne Griffweite und mit "Mittel" ist dieselbe Übung gemeint. */
    fun memberFor(grip: Grip): ExerciseWithMuscles? =
        (members.firstOrNull { it.first == grip } ?: members.firstOrNull { it.first.withoutMedium == grip.withoutMedium })?.second

    /** Griff, der beim Öffnen gewählt ist: ohne Vorgabe, sonst der mittlere, sonst der erste vorhandene. */
    val defaultGrip: Grip
        get() = members.map { it.first }.let { g -> g.firstOrNull { it.isEmpty } ?: g.firstOrNull { it.width == GripWidth.MEDIUM } ?: g.firstOrNull() ?: Grip.NONE }
}

/**
 * Zeile unter "Ausführung", meist die Hantel oder Station ([key], deutscher Wert). [choices] unterscheiden sich in Variante
 * ("Ketten"), Armen oder Beinen, [devices] sind ihre Herstellergeräte.
 */
data class OptionRow(val key: String, val title: String, val choices: List<ExerciseOption>, val devices: List<ExerciseOption>) {
    /** "Ketten" bei "Langhantel · Ketten · Einarmig" in der Zeile "Langhantel", null = normale Ausführung. */
    fun kind(o: ExerciseOption): String? = kindIn(key, o)

    /** Varianten zum Auswählen; gibt es nur eine, steht sie schon im Titel der Zeile. */
    val kinds: List<String> get() = choices.map(::kind).distinct().let { k -> if (k.size > 1) k.filterNotNull() else emptyList() }

    /** Ausführung mit dieser Variante, möglichst mit denselben Armen oder Beinen wie [from]. */
    fun withKind(kind: String?, from: ExerciseOption): ExerciseOption? =
        choices.filter { kind(it) == kind }.let { c -> c.firstOrNull { it.limb == from.limb } ?: c.firstOrNull() }
}

private fun kindIn(row: String, o: ExerciseOption): String? =
    if (o.key.startsWith("id:")) null else (o.base.split(" · ") - row.split(" · ").toSet()).joinToString(" · ").ifEmpty { null }

private val Grip.withoutMedium: Grip get() = if (width == GripWidth.MEDIUM) copy(width = null) else this

/** Zuletzt benutzte Ausführung mit dem schwersten Satz dieses Tages. */
data class RecentPick(val option: ExerciseOption, val grip: Grip, val day: de.gymtracker.data.repo.ExerciseDay)

/** Übungstyp mit seinen Ausführungen (mindestens eine). */
data class ExerciseGroup(val key: String, val name: String, val options: List<ExerciseOption>, val matched: Set<Long> = emptySet()) {
    val first: ExerciseWithMuscles get() = options.first().preview
    val devices: Int get() = options.count { it.isDevice }

    /** Vorauswahl: das Gerät oder die Ausführung, nach der gesucht wurde, sonst die erste. */
    val preselected: Pair<ExerciseOption, Grip> get() = searched ?: options.first().let { it to it.defaultGrip }

    /** Das Gerät oder die Ausführung, nach der gesucht wurde. */
    val searched: Pair<ExerciseOption, Grip>?
        get() {
            val total = options.sumOf { it.members.size }
            val hit = if (matched.size in 1 until total) options.firstOrNull { o -> o.members.any { it.second.exercise.id in matched } } else null
            val grip = hit?.members?.singleOrNull { it.second.exercise.id in matched }?.first
            return hit?.let { it to (grip ?: it.defaultGrip) }
        }
}

/** Schlüssel von Ausführungen, die es noch nicht als Übung gibt. */
internal const val NEW = "limb:"

/** So viele zuletzt benutzte Ausführungen stehen im Auswahlblatt. */
private const val MAX_RECENT = 3

/** So viele zuletzt benutzte Übungen stehen beim Hinzufügen oben. Mehr IDs laden, weil das Gym einige ausblenden kann. */
private const val RECENT_EXERCISES = 6
private const val RECENT_IDS = 40

class ExercisesViewModel(
    private val repo: ExerciseRepository,
    gymRepo: GymRepository,
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    savedState: androidx.lifecycle.SavedStateHandle = androidx.lifecycle.SavedStateHandle(),
    private val workouts: de.gymtracker.data.repo.WorkoutRepository? = null,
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
    private val gym: Flow<GymProfileEntity?> = gymRepo.observeDefault().map { it?.profile }.distinctUntilChanged()

    private data class Hits(val shown: List<ExerciseWithMuscles>, val matched: List<ExerciseWithMuscles>)
    private data class Narrow(val query: String, val muscle: Muscle?, val brand: String?, val line: String?, val subgroup: de.gymtracker.core.model.MuscleSubgroup?)

    private val narrow = combine(query, muscle, brand, line, subgroup) { q, m, b, l, s -> Narrow(q, m, b, l, s) }

    /**
     * Gerät, "Mein Gym" und Kategorie schränken die Ausführungen ein. Suche, Muskel und Hersteller wählen dagegen Übungstypen
     * aus: Der Treffer bringt den ganzen Typ mit, damit unter "Latzug" immer alle Geräte stehen.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val hits: Flow<Hits> = equipment.flatMapLatest { repo.search("", it, null) }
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
        .combine(gymOnly) { list, only -> list to only }
        .combine(gym) { (all, only), gym ->
            // Die Geräteauswahl des Gyms gilt immer, das übrige Equipment nur mit "Nur mein Gym".
            val list = if (gym == null) all else all.filter { gym.hasMachine(it.exercise) }
            val available = gym?.equipment
            if (only && available != null) list.filter { e ->
                // Maschinen und Übungen mit eigenem Gerät: Equipment genügt; freie Übungen mit Bank brauchen die Hantelbank.
                e.exercise.equipment in available &&
                    (Equipment.BENCH in available || e.exercise.equipment == Equipment.MACHINE || !de.gymtracker.core.machines.MotionResolver.needsBench(catalog.motionFor(e.exercise, e.primary)))
            } else list
        }
        .combine(narrow) { list, n ->
            val words = ExerciseSearch.words(n.query)
            Hits(list, list.filter { e ->
                (n.muscle == null || n.muscle in e.primary) &&
                    ((n.brand == null && n.line == null) || catalog.index.matches(e.exercise.externalId, n.brand, n.line)) &&
                    (n.subgroup == null || de.gymtracker.core.model.MuscleSubgroup.classify(n.subgroup.muscle, e.exercise.nameEn, e.exercise.name) == n.subgroup) &&
                    (words.isEmpty() || ExerciseSearch.matches(words, searchText(e)))
            })
        }

    val exercises: StateFlow<List<ExerciseWithMuscles>> = hits.map { it.matched }
        // Filtern und Gruppieren laufen bei jedem Buchstaben über den ganzen Katalog, deshalb nicht auf dem Oberflächen-Thread.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Jeder Übungstyp genau einmal; Hanteln, Geräte und besondere Ausführungen stehen darunter. */
    val groups: StateFlow<List<ExerciseGroup>> = hits.combine(repo.observeUsedIds()) { h, used -> group(h, used) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Zuletzt trainierte Übungen für den Anfang der Auswahl, in genau der benutzten Ausführung. */
    val recentExercises: StateFlow<List<ExerciseWithMuscles>> = combine(groups, repo.observeRecentIds(RECENT_IDS)) { all, ids ->
        val byId = all.flatMap { g -> g.options.flatMap { o -> o.members.map { it.second } } }.associateBy { it.exercise.id }
        ids.mapNotNull(byId::get).take(RECENT_EXERCISES)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val searchCache = de.gymtracker.data.ConcurrentCache<Pair<Long, String>, String>()

    /** Deutsche und englische Namen der Übung und ihres Typs, unabhängig von der App-Sprache. */
    private fun searchText(ex: ExerciseWithMuscles): String = searchCache.getOrPut(ex.exercise.id to ex.exercise.name) {
        val e = ex.exercise
        val place = catalog.placeOf(ex)
        val machine = if (e.equipment == Equipment.MACHINE) {
            de.gymtracker.core.catalog.ExerciseGrouping.machineSearchNames(catalog.motionFor(e, ex.primary).id)
        } else emptyList()
        ExerciseSearch.haystack(listOfNotNull(e.name, e.nameEn, catalog.germanName(e.externalId), place.fallbackName) + ExerciseTypes.searchNames(place.typeKey) + machine)
    }

    private fun group(hits: Hits, used: Set<Long>): List<ExerciseGroup> {
        val matched = hits.matched.groupBy({ catalog.placeOf(it).typeKey }, { it.exercise.id })
        return hits.shown.groupBy { catalog.placeOf(it).typeKey }.filterKeys { it in matched }
            .map { (key, items) ->
                val place = catalog.placeOf(items.first())
                // Typen ohne eigenen Eintrag haben genau einen Namen; in der englischen App ist das der Name der Übung.
                val name = place.typeName ?: if (AppLocale.isEnglish && !key.startsWith("machine:")) items.first().exercise.name else place.fallbackName
                ExerciseGroup(key, name, options(name, items, used), matched.getValue(key).toSet())
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun options(typeName: String, items: List<ExerciseWithMuscles>, used: Set<Long>): List<ExerciseOption> {
        val placed = items.map { e -> e to catalog.placeOf(e).let { it.copy(grip = ExerciseTypes.normalized(it.typeKey, it.axes, it.grip)) } }
        val result = mutableListOf<ExerciseOption>()
        for ((bucket, all) in placed.groupBy { it.second.brand to it.second.option }) {
            val (brand, label) = bucket
            // Gleiche Ausführung mit gleichem Griff steht nur einmal da. Was benutzt wird oder selbst angelegt ist, bleibt aber immer erreichbar.
            val extra = mutableListOf<ExerciseWithMuscles>()
            val members = all.groupBy({ it.second.grip }, { it.first }).map { (grip, same) ->
                val order = same.sortedWith(compareBy({ it.exercise.id !in used }, { !it.exercise.isCustom }, { catalog.placeOf(it).grip.hold != null }, { it.exercise.id }))
                // Griffvarianten legt die App selbst an; unbenutzt sind sie überflüssig.
                extra += order.drop(1).filter { it.exercise.id in used || it.exercise.isCustom && VariantId.grip(it.exercise.externalId) == null }
                grip to order.first()
            }.sortedWith(compareBy({ !it.first.isEmpty }, { it.second.exercise.isCustom }, { it.second.exercise.id }))
            val first = all.first().second
            result += ExerciseOption("${brand.orEmpty()}|$label", label, brand ?: ExerciseTypes.optionTitle(label, members.first().second.exercise.name), brand != null, first.axes, members, generic = first.generic)
            for (e in extra) {
                val own = if (e.exercise.isCustom) tr(" · eigene", " · custom") else ""
                result += ExerciseOption("id:${e.exercise.id}", label, e.exercise.name + own, false, GripAxes.NONE, listOf(Grip.NONE to e))
            }
        }
        // Bewegungen, die es nur als Herstellergerät gibt, bekommen eine allgemeine Ausführung.
        placed.filter { it.second.brand != null }.groupBy { it.second.generic }.forEach { (label, devices) ->
            if (result.any { !it.isDevice && it.label == label } || !ExerciseTypes.isOffered(devices.first().second.typeKey, label)) return@forEach
            val title = ExerciseTypes.optionTitle(label, label)
            val option = MovementOption(if (label.isEmpty()) typeName else "$typeName ($title)", null, devices.map { it.second.brand!! to it.first })
            result += ExerciseOption("new:$label", label, title, false, GripAxes.NONE, emptyList(), option)
        }
        return result.sortedWith(compareBy({ it.isDevice }, { it.label.isNotEmpty() }, { it.label.split(" · ").size }, { it.label != "Langhantel" }, { it.title.lowercase() }))
    }

    /** Übung zu Ausführung und Griff: die vorhandene oder eine neu angelegte mit eigenem Verlauf. */
    fun pick(group: ExerciseGroup, option: ExerciseOption, grip: Grip, onPicked: (Long) -> Unit) {
        option.members.singleOrNull()?.second?.takeIf { it.exercise.id == 0L }?.let { new ->
            viewModelScope.launch { onPicked(repo.save(new.exercise, new.primary.toSet(), new.secondary.toSet())) }
            return
        }
        val wanted = ExerciseTypes.normalized(group.key, option.axes, grip.within(option.axes))
        val existing = option.memberFor(wanted) ?: option.members.firstOrNull()?.second?.takeIf { option.axes.isEmpty }
        if (existing != null) { onPicked(existing.exercise.id); return }
        viewModelScope.launch {
            onPicked(
                option.create?.let { MachineVariants.ensureNeutral(repo, catalog, it) } ?: MachineVariants.ensureGrip(
                    repo, option.members.first().second,
                    if (option.isDevice) option.title else if (option.label.isEmpty()) group.name else "${group.name} – ${option.title}",
                    wanted,
                ),
            )
        }
    }

    /** Die zuletzt trainierten Ausführungen dieses Typs, neueste zuerst. */
    suspend fun recentPicks(group: ExerciseGroup): List<RecentPick> {
        val repo = workouts ?: return emptyList()
        return group.options.flatMap { o -> o.members.map { (grip, e) -> Triple(o, grip, e.exercise.id) } }
            .mapNotNull { (o, grip, id) -> repo.recentDays(id, 1).firstOrNull()?.let { RecentPick(o, grip, it) } }
            .sortedByDescending { it.day.startedAt }.take(MAX_RECENT)
    }

    /** Übung, die beim Antippen direkt geöffnet wird, oder null für das Auswahlblatt: nur wenn es nichts zu wählen gibt. */
    fun directPick(group: ExerciseGroup): Long? {
        val only = group.options.singleOrNull() ?: return null
        if (only.create != null || only.isDevice || !only.axes.isEmpty || optionRows(group).singleOrNull()?.choices?.size != 1) return null
        return only.members.singleOrNull()?.second?.exercise?.id
    }

    /** Ausführungen fürs Auswahlblatt: eine Zeile je Hantel oder Station, Varianten und "Einarmig" stehen darunter als Option, Geräte bei ihrer Bauart. */
    fun optionRows(group: ExerciseGroup): List<OptionRow> {
        val (devices, known) = group.options.partition { it.isDevice }
        val general = if (known.isEmpty()) known else known + newImplements(group)
        if (general.isEmpty()) return listOf(OptionRow("", tr("Gerät", "Machine"), emptyList(), devices))
        val plain = general.any { it.base.isEmpty() }
        // Eine Zeile je Hantel oder Station. Ohne Hantel steht die Variante bei der allgemeinen Ausführung, außer sie hat eigene Geräte.
        val families = general.groupBy { o ->
            val implement = if (o.key.startsWith("id:")) "" else ExerciseTypes.implementOf(o.base)
            when {
                implement.isNotEmpty() -> implement
                plain && !o.key.startsWith("id:") && devices.none { it.generic == o.base } -> ""
                else -> o.base
            }
        }
        return families.map { (key, options) ->
            val choices = options + newLimbs(group, key, options.filter { kindIn(key, it) == null })
            // Geräte ohne eigene neutrale Ausführung stehen bei der allgemeinen.
            val own = devices.filter { it.generic == key || key == (if ("" in families) "" else families.keys.first()) && it.generic !in families }
            val only = options.map { it.base }.distinct().singleOrNull()
            val title = when {
                key.isEmpty() && own.isNotEmpty() -> tr("Gerät", "Machine")
                only != null && options.all { it.limb == null } -> options.first().title
                else -> ExerciseTypes.optionTitle(only ?: key, options.first().title)
            }
            OptionRow(key, title, choices.sortedWith(compareBy({ kindIn(key, it) != null }, { it.limb != null })), own)
        }
    }

    /** Arme oder Beine, die es zu dieser Ausführung noch nicht gibt; angelegt werden sie erst bei der Auswahl. */
    private fun newLimbs(group: ExerciseGroup, base: String, options: List<ExerciseOption>): List<ExerciseOption> {
        val source = options.firstNotNullOfOrNull { it.members.firstOrNull()?.second } ?: return emptyList()
        if (source.exercise.category != ExerciseCategory.STRENGTH || base.isNotEmpty() && !ExerciseTypes.isImplement(base)) return emptyList()
        val regions = source.primary.map { it.region }.toSet()
        val legs = BodyRegion.LEGS in regions
        val equipment = source.exercise.equipment
        val free = equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL
        val hands = free || equipment == Equipment.CABLE || equipment == Equipment.MACHINE && group.key == "incline_press"
        val existing = options.mapNotNull { it.limb }
        val wanted = buildList {
            if (regions.isNotEmpty() && !legs && BodyRegion.CORE !in regions && hands) {
                // Beidarmig ist der Normalfall und nur dort ein Zusatz, wo es die Übung bisher nur einarmig gibt.
                val twoBells = group.options.any { "Zwei Kettlebells" in it.label }
                if (options.any { it.limb != "Einarmig" }) add("Einarmig") else if (!twoBells) add("Beidarmig")
                if (free) add("Abwechselnd")
            }
            if (legs && (equipment == Equipment.CABLE || equipment == Equipment.MACHINE)) add("Einbeinig")
        }
        return wanted.filter { it !in existing && ExerciseTypes.isOffered(group.key, it) }.mapNotNull { limb ->
            val label = listOf(base, limb).filter { it.isNotEmpty() }.joinToString(" · ")
            // Nur anbieten, was nach dem Anlegen auch wieder in dieser Zeile steht. Den Kabelzug muss der Name nennen, die Hantel nicht.
            listOf(limb, label).distinct().firstNotNullOfOrNull { newOption(group, source, label, it, equipment) }
                // Was genauso aussieht, ist keine eigene Variante (z. B. Übungen, die man ohnehin einarmig macht).
                ?.takeIf { poses(it.preview) != poses(source) }
        }
    }

    private fun poses(e: ExerciseWithMuscles) =
        catalog.motionFor(e.exercise, e.primary).let { m -> listOf(0f, 0.3f, 1f).map { de.gymtracker.core.machines.MotionEngine.frame(m, it) } }

    /** Ausführung, die erst bei der Auswahl angelegt wird, oder null, wenn sie danach nicht als [label] einsortiert würde. */
    private fun newOption(group: ExerciseGroup, source: ExerciseWithMuscles, label: String, suffix: String, equipment: Equipment): ExerciseOption? {
        val e = source.copy(
            exercise = source.exercise.copy(
                id = 0, externalId = null, name = "${group.name} – ${ExerciseTypes.optionTitle(suffix, suffix)}", equipment = equipment,
                imagePaths = emptyList(), videoUri = null, notes = "", isArchived = false,
            ),
        )
        if (catalog.placeOf(e).let { it.typeKey != group.key || it.option != label }) return null
        return ExerciseOption("$NEW$label", label, ExerciseTypes.optionTitle(label, label), false, GripAxes.NONE, listOf(Grip.NONE to e))
    }

    /** Andere Hanteln oder Kabelgriffe, mit denen es die Übung noch nicht gibt. */
    private fun newImplements(group: ExerciseGroup): List<ExerciseOption> {
        val ex = group.first
        if (ex.exercise.category != ExerciseCategory.STRENGTH) return emptyList()
        val items = group.options.flatMap { o -> o.members.map { it.second } }
        val equipment = items.map { it.exercise.equipment }.toSet()
        val regions = ex.primary.map { it.region }.toSet()
        val legs = BodyRegion.LEGS in regions
        val core = BodyRegion.CORE in regions
        val implements = de.gymtracker.core.catalog.ExerciseGrouping.FREE_IMPLEMENTS
        val labels = buildList {
            // Eine andere Hantel passt nur, wo man schon eine in der Hand hat.
            if (equipment.any { it in implements.values }) addAll(implements.keys)
            else if (equipment == setOf(Equipment.CABLE) && !legs && !core && group.options.all { it.axes.isEmpty }) addAll(de.gymtracker.core.catalog.ExerciseGrouping.CABLE_ATTACHMENTS)
        }
        val existing = implements.filterValues { it in equipment }.keys
        return labels.filter { l -> group.options.none { l in it.label } && ExerciseTypes.isOffered(group.key, l, existing) && !(legs && l == "SZ-Stange") }.mapNotNull { l ->
            val source = items.firstOrNull { l in implements && it.exercise.equipment in implements.values } ?: items.first()
            newOption(group, source, l, l, implements[l] ?: source.exercise.equipment)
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
    val isCardio: Boolean get() = base?.category == ExerciseCategory.CARDIO
    val isValid: Boolean get() = name.isNotBlank() && (isCardio || primary.isNotEmpty())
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
