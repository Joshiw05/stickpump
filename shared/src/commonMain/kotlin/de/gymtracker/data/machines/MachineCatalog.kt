package de.gymtracker.data.machines

import de.gymtracker.core.catalog.ExercisePlace
import de.gymtracker.core.catalog.ExerciseTypes
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripAxes
import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.core.seed.SeedNames
import de.gymtracker.core.machines.Machine
import de.gymtracker.core.machines.MachineCatalogIndex
import de.gymtracker.core.machines.MachineType
import de.gymtracker.data.AssetSource
import de.gymtracker.data.ConcurrentCache
import de.gymtracker.data.arrayOrNull
import de.gymtracker.data.objects
import de.gymtracker.data.parseJson
import de.gymtracker.data.string
import de.gymtracker.data.stringOrNull
import de.gymtracker.data.strings
import kotlinx.serialization.json.jsonArray

/** Roh-Eintrag aus `assets/machines.json` inklusive Übungsdaten fürs Seeding. */
data class MachineSeed(
    val machine: Machine,
    val primary: List<String>,
    val secondary: List<String>,
    val mechanic: String,
    val force: String,
    val instructions: List<String>,
    val images: List<String>,
    /** Bewegungsmuster-Schlüssel für [de.gymtracker.core.machines.MotionLibrary]. */
    val pattern: String? = null,
)

class MachineCatalog(private val assets: AssetSource) {
    val seeds: List<MachineSeed> by lazy {
        parse(assets.text(ASSET_FILE))
    }
    /** 2D-Ausführungsanimation für ein Gerät (per `externalId` der Übung), sonst null. */
    fun motionFor(externalId: String?): de.gymtracker.core.machines.MotionSpec? {
        if (externalId != null && VariantId.source(externalId) != externalId) return motionFor(VariantId.source(externalId))
        // Herstellerneutrale Maschinenübung, die aus einem Gerät abgeleitet wurde: "pattern:<Muster>".
        externalId?.removePrefix(PATTERN_PREFIX)?.takeIf { externalId.startsWith(PATTERN_PREFIX) }?.let {
            return de.gymtracker.core.machines.MotionLibrary.forPattern(it)
        }
        val seed = externalId?.let { id -> seedsByExternalId[id] } ?: return null
        val spec = de.gymtracker.core.machines.MotionLibrary.forPattern(seed.pattern) ?: return null
        // Plate-Loaded-Geräte haben keinen Gewichtsturm.
        return if (seed.machine.type == MachineType.PLATE) spec.copy(stackX = null) else spec
    }

    /**
     * Eigene 2D-Animation für JEDE Übung: Geräte über ihr Bewegungsmuster, alle anderen
     * (auch eigene Übungen) über Name, Equipment, Kategorie und Hauptmuskeln.
     */
    private fun baseMotion(
        exercise: de.gymtracker.data.db.entity.ExerciseEntity,
        primary: List<de.gymtracker.core.model.Muscle>,
    ): de.gymtracker.core.machines.MotionSpec {
        val resolver = de.gymtracker.core.machines.MotionResolver
        // Variante (einarmig, einbeinig, abwechselnd) aus dem deutschen oder englischen Namen.
        val mode = resolver.limbModeOf(exercise.name) ?: resolver.limbModeOf(exercise.nameEn)
        val limb = resolver.limbOf(exercise.name) ?: resolver.limbOf(exercise.nameEn)
        // Zwischenspeicher: Listen rufen das beim Scrollen und bei jeder Neuzusammensetzung auf.
        val key = MotionKey(exercise.externalId, exercise.nameEn.ifBlank { exercise.name }, exercise.equipment, exercise.category, primary, mode, limb)
        return motionCache.getOrPut(key) {
            val spec = motionFor(exercise.externalId) ?: resolver.resolve(
                name = key.name,
                equipment = exercise.equipment,
                category = exercise.category,
                primary = primary,
            )
            if (mode == null) spec else resolver.withLimbMode(spec, mode, limb)
        }
    }

    /** Animation mit dem Griff der Übung, oder zur Vorschau mit einem anderen [grip]. */
    fun motionFor(
        exercise: de.gymtracker.data.db.entity.ExerciseEntity,
        primary: List<de.gymtracker.core.model.Muscle> = emptyList(),
        grip: Grip? = null,
    ): de.gymtracker.core.machines.MotionSpec {
        val base = baseMotion(exercise, primary)
        val place = placeOf(exercise, primary)
        val spec = de.gymtracker.core.machines.GripMotions.apply(place.typeKey, base, exercise.equipment, place.option, grip ?: place.grip)
        // Bankdrücken und Brustpresse schräg zeigen nur die Brust, auch wenn Trizeps oder Schulter als Hauptmuskel gelten.
        val shown = if (place.typeKey == "bench" || place.typeKey == "incline_press") setOf(de.gymtracker.core.model.Muscle.CHEST) else primary.toSet()
        return spec.copy(muscles = shown)
    }

    private data class MotionKey(
        val externalId: String?,
        val name: String,
        val equipment: Any?,
        val category: Any?,
        val primary: List<de.gymtracker.core.model.Muscle>,
        val mode: de.gymtracker.core.machines.LimbMode?,
        val limb: de.gymtracker.core.machines.Limb?,
    )

    private val germanNames by lazy { de.gymtracker.data.seed.GermanNames.load(assets) }

    /** Deutscher Name einer Seed- oder Geräteübung; in der englischen App steht er nicht in der Datenbank. */
    fun germanName(externalId: String?): String? {
        if (externalId == null) return null
        if (VariantId.source(externalId) != externalId) return germanName(VariantId.source(externalId))
        germanNames.exercises[externalId]?.let { return it }
        return seedsByExternalId[externalId]?.let { germanNames.machines[it.machine.name] }
    }

    /**
     * Deutscher Name, nach dem eine Übung eingeordnet wird. Griffvarianten eines Geräts heißen "Gerätename – Griff",
     * eingeordnet wird das Gerät selbst.
     */
    fun libraryName(ex: ExerciseEntity): String {
        val source = ex.externalId?.let { VariantId.source(it) }
        val device = source?.let { seedsByExternalId[it] } ?: return germanName(source) ?: ex.name
        return SeedNames.machineName(device.machine.brand, germanName(source) ?: device.machine.name, device.machine.model)
    }

    private val placeCache = ConcurrentCache<String, ExercisePlace>()

    /** Platz der Übung in der Bibliothek: Übungstyp, Ausführung oder Gerät, Griff. */
    fun placeOf(e: ExerciseWithMuscles): ExercisePlace = placeOf(e.exercise, e.primary)

    private fun placeOf(ex: ExerciseEntity, primary: List<Muscle>): ExercisePlace = placeCache.getOrPut("${ex.id}|${ex.name}|${ex.externalId}|${ex.equipment}|$primary|${AppLocale.language}") {
        if (ex.category == ExerciseCategory.CARDIO) {
            // Cardiogeräte sind je eine eigene Übung.
            return@getOrPut ExercisePlace("cardio:${ex.id}", null, ex.name, "", null, null, Grip.NONE, GripAxes.NONE)
        }
        val source = ex.externalId?.let { VariantId.source(it) }
        val device = source?.let { seedsByExternalId[it] }
        val pattern = if (ex.equipment == Equipment.MACHINE) baseMotion(ex, primary).id else null
        val place = ExerciseTypes.place(libraryName(ex), ex.equipment, pattern, device?.machine?.model in CABLE_PULLDOWNS, seed = germanName(source) != null || source?.startsWith(PATTERN_PREFIX) == true, VariantId.grip(ex.externalId))
        if (device == null || !AppLocale.isEnglish) place
        else place.copy(brand = place.brand?.let { ExerciseTypes.withoutGrip(SeedNames.machineName(device.machine.brand, device.machine.name, device.machine.model)) })
    }

    private val motionCache = ConcurrentCache<MotionKey, de.gymtracker.core.machines.MotionSpec>()

    private val seedsByExternalId: Map<String, MachineSeed> by lazy { seeds.associateBy { it.machine.externalId } }

    val index: MachineCatalogIndex by lazy { MachineCatalogIndex(seeds.map { it.machine }) }

    companion object {
        /** Präfix der `externalId` herstellerneutraler Maschinenübungen (Bewegungsmuster statt Gerät). */
        const val PATTERN_PREFIX = "pattern:"
        /** Latzüge mit Seil und Karabiner, an denen man den Griff wechselt; Hebelgeräte haben feste Griffe. */
        private val CABLE_PULLDOWNS = setOf("3020", "4116", "RS-2201")
        const val ASSET_FILE = "machines.json"

        fun parse(json: String): List<MachineSeed> =
            parseJson(json).jsonArray.objects().map { o ->
                fun strings(key: String): List<String> = o.arrayOrNull(key)?.strings().orEmpty()
                MachineSeed(
                    machine = Machine(
                        id = o.string("id"),
                        brand = o.string("brand"),
                        line = o.string("line"),
                        type = MachineType.valueOf(o.string("type")),
                        model = o.stringOrNull("model"),
                        name = o.string("name"),
                        demoRef = o.string("demoRef"),
                    ),
                    primary = strings("primary"),
                    secondary = strings("secondary"),
                    mechanic = o.string("mechanic"),
                    force = o.string("force"),
                    instructions = strings("instructions"),
                    images = strings("images"),
                    pattern = o.stringOrNull("pattern"),
                )
            }
    }
}
