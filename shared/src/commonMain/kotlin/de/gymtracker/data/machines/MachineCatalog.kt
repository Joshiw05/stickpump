package de.gymtracker.data.machines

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
    fun motionFor(
        exercise: de.gymtracker.data.db.entity.ExerciseEntity,
        primary: List<de.gymtracker.core.model.Muscle> = emptyList(),
    ): de.gymtracker.core.machines.MotionSpec {
        // Zwischenspeicher: Listen rufen das beim Scrollen und bei jeder Neuzusammensetzung auf.
        val key = MotionKey(exercise.externalId, exercise.nameEn.ifBlank { exercise.name }, exercise.equipment, exercise.category, primary)
        return motionCache.getOrPut(key) {
            val resolver = de.gymtracker.core.machines.MotionResolver
            // Variante (einarmig, einbeinig, abwechselnd) aus dem deutschen oder englischen Namen.
            val mode = resolver.limbModeOf(exercise.name) ?: resolver.limbModeOf(exercise.nameEn)
            val limb = resolver.limbOf(exercise.name) ?: resolver.limbOf(exercise.nameEn)
            val spec = motionFor(exercise.externalId) ?: resolver.resolve(
                name = key.name,
                equipment = exercise.equipment,
                category = exercise.category,
                primary = primary,
            )
            if (mode == null) spec else resolver.withLimbMode(spec, mode, limb)
        }
    }

    private data class MotionKey(
        val externalId: String?,
        val name: String,
        val equipment: Any?,
        val category: Any?,
        val primary: List<de.gymtracker.core.model.Muscle>,
    )

    private val germanNames by lazy { de.gymtracker.data.seed.GermanNames.load(assets) }

    /** Deutscher Name einer Seed- oder Geräteübung; in der englischen App steht er nicht in der Datenbank. */
    fun germanName(externalId: String?): String? {
        if (externalId == null) return null
        germanNames.exercises[externalId]?.let { return it }
        return seedsByExternalId[externalId]?.let { germanNames.machines[it.machine.name] }
    }

    private val motionCache = ConcurrentCache<MotionKey, de.gymtracker.core.machines.MotionSpec>()

    private val seedsByExternalId: Map<String, MachineSeed> by lazy { seeds.associateBy { it.machine.externalId } }

    val index: MachineCatalogIndex by lazy { MachineCatalogIndex(seeds.map { it.machine }) }

    companion object {
        /** Präfix der `externalId` herstellerneutraler Maschinenübungen (Bewegungsmuster statt Gerät). */
        const val PATTERN_PREFIX = "pattern:"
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
