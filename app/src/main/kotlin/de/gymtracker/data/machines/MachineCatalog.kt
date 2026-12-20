package de.gymtracker.data.machines

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.machines.Machine
import de.gymtracker.core.machines.MachineCatalogIndex
import de.gymtracker.core.machines.MachineType
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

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

@Singleton
class MachineCatalog @Inject constructor(@ApplicationContext private val context: Context) {
    val seeds: List<MachineSeed> by lazy {
        parse(context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() })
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

    private val motionCache = java.util.concurrent.ConcurrentHashMap<MotionKey, de.gymtracker.core.machines.MotionSpec>()

    private val seedsByExternalId: Map<String, MachineSeed> by lazy { seeds.associateBy { it.machine.externalId } }

    val index: MachineCatalogIndex by lazy { MachineCatalogIndex(seeds.map { it.machine }) }

    companion object {
        /** Präfix der `externalId` herstellerneutraler Maschinenübungen (Bewegungsmuster statt Gerät). */
        const val PATTERN_PREFIX = "pattern:"
        const val ASSET_FILE = "machines.json"

        fun parse(json: String): List<MachineSeed> {
            val arr = JSONArray(json)
            return List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                fun strings(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return List(a.length()) { a.getString(it) }
                }
                MachineSeed(
                    machine = Machine(
                        id = o.getString("id"),
                        brand = o.getString("brand"),
                        line = o.getString("line"),
                        type = MachineType.valueOf(o.getString("type")),
                        model = o.optString("model").takeIf { it.isNotEmpty() && it != "null" },
                        name = o.getString("name"),
                        demoRef = o.getString("demoRef"),
                    ),
                    primary = strings("primary"),
                    secondary = strings("secondary"),
                    mechanic = o.getString("mechanic"),
                    force = o.getString("force"),
                    instructions = strings("instructions"),
                    images = strings("images"),
                    pattern = o.optString("pattern").takeIf { it.isNotEmpty() && it != "null" },
                )
            }
        }
    }
}
