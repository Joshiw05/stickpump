package de.gymtracker.data.seed

import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.seed.MappedExercise
import de.gymtracker.core.seed.SeedExercise
import de.gymtracker.core.seed.SeedMapping
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.machines.MachineSeed
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.ForceType
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import org.json.JSONArray
import org.json.JSONObject
import de.gymtracker.core.seed.SeedInstructions
import de.gymtracker.core.seed.SeedNames
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Importiert die gebündelten Seed-Übungen (free-exercise-db, Unlicense) aus den Assets.
 * Bereits vorhandene Einträge (gleiche `externalId`) werden nicht verändert,
 * damit Nutzeränderungen erhalten bleiben.
 */
@Singleton
class ExerciseSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GymDatabase,
    private val machines: MachineCatalog,
) {
    private val prefs get() = context.getSharedPreferences("seed", Context.MODE_PRIVATE)

    /** Gibt die Anzahl neu eingefügter Übungen zurück. */
    suspend fun seedIfNeeded(): Int {
        if (prefs.getInt(KEY_VERSION, 0) >= SEED_VERSION) return 0
        val inserted = seed()
        prefs.edit { putInt(KEY_VERSION, SEED_VERSION) }
        return inserted
    }

    suspend fun seed(): Int {
        val mapped = parse(context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() })
            .map(SeedMapping::map)
        val de = GermanNames.load(context)
        val deText = GermanInstructions.load(context)
        val dao = db.exerciseDao()
        return db.withTransaction {
            var inserted = 0
            for (m in mapped) {
                val german = de.exercises[m.externalId]
                val existing = dao.getByExternalId(m.externalId)
                val germanText = deText[m.externalId].orEmpty()
                if (existing != null) {
                    var updated: ExerciseEntity = existing
                    SeedInstructions.forExisting(existing.instructions, m.instructions, germanText)?.let {
                        updated = updated.copy(instructions = it)
                    }
                    SeedNames.forExisting(existing.name, existing.nameEn, m.name, german, de.previous[m.externalId].orEmpty())?.let {
                        updated = updated.copy(name = it.name, nameEn = it.nameEn)
                    }
                    if (updated != existing) dao.update(updated)
                    continue
                }
                val names = SeedNames.forInsert(m.name, german)
                dao.insertWithMuscles(m.toEntity().copy(name = names.name, nameEn = names.nameEn, instructions = SeedInstructions.forInsert(m.instructions, germanText)), m.toMuscleEntities())
                inserted++
            }
            // Gerätekatalog (Hoist, Hammer Strength, Gym80) als Übungen mit Maschinen-Equipment.
            for (seed in machines.seeds) {
                val mc = seed.machine
                val english = mc.exerciseName
                val german = de.machines[mc.name]?.let { SeedNames.machineName(mc.brand, it, mc.model) }
                val existing = dao.getByExternalId(mc.externalId)
                if (existing != null) {
                    SeedNames.forExisting(existing.name, existing.nameEn, english, german, de.previous[mc.externalId].orEmpty())?.let {
                        // Mit dem Namen auch die (eigenen, deutschen) Ausführungshinweise des Katalogs auffrischen.
                        dao.update(existing.copy(name = it.name, nameEn = it.nameEn, instructions = seed.instructions.joinToString("\n")))
                    }
                    continue
                }
                val names = SeedNames.forInsert(english, german)
                dao.insertWithMuscles(seed.toEntity().copy(name = names.name, nameEn = names.nameEn), seed.toMuscleEntities())
                inserted++
            }
            inserted
        }
    }

    companion object {
        const val ASSET_FILE = "exercises.json"
        /** Bei neuen Seed-Daten erhöhen. Der Import ergänzt nur fehlende Übungen. */
        const val SEED_VERSION = 10
        private const val KEY_VERSION = "exercise_seed_version"

        fun parse(json: String): List<SeedExercise> {
            val arr = JSONArray(json)
            return List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                fun strings(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return List(a.length()) { a.getString(it) }
                }
                SeedExercise(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    force = o.optString("force").takeIf { it.isNotEmpty() && it != "null" },
                    mechanic = o.optString("mechanic").takeIf { it.isNotEmpty() && it != "null" },
                    equipment = o.optString("equipment").takeIf { it.isNotEmpty() && it != "null" },
                    category = o.optString("category").takeIf { it.isNotEmpty() && it != "null" },
                    primaryMuscles = strings("primaryMuscles"),
                    secondaryMuscles = strings("secondaryMuscles"),
                    instructions = strings("instructions"),
                    images = strings("images"),
                )
            }
        }
    }
}

internal fun MappedExercise.toEntity() = ExerciseEntity(
    externalId = externalId,
    name = name,
    equipment = equipment,
    category = category,
    mechanic = mechanic,
    force = force,
    instructions = instructions,
    // Fotos werden nicht mehr verwendet (eigene 2D-Animationen).
    imagePaths = emptyList(),
)

internal fun MappedExercise.toMuscleEntities(): List<ExerciseMuscleEntity> =
    primary.map { ExerciseMuscleEntity(0, it, MuscleRole.PRIMARY) } +
        secondary.map { ExerciseMuscleEntity(0, it, MuscleRole.SECONDARY) }

internal fun MachineSeed.toEntity() = ExerciseEntity(
    externalId = machine.externalId,
    name = machine.exerciseName,
    equipment = Equipment.MACHINE,
    category = ExerciseCategory.STRENGTH,
    mechanic = Mechanic.valueOf(mechanic),
    force = ForceType.valueOf(force),
    instructions = instructions.joinToString("\n"),
    imagePaths = emptyList(),
)

internal fun MachineSeed.toMuscleEntities(): List<ExerciseMuscleEntity> =
    primary.map { ExerciseMuscleEntity(0, Muscle.valueOf(it), MuscleRole.PRIMARY) } +
        secondary.map { ExerciseMuscleEntity(0, Muscle.valueOf(it), MuscleRole.SECONDARY) }

/** Deutsche Namen aus `exercise_names_de.json` (eigene Übersetzung): Seed-ID bzw. englischer Gerätename -> Deutsch. */
internal class GermanNames(
    val exercises: Map<String, String>,
    val machines: Map<String, String>,
    /** Frühere Übersetzungen je Seed-ID, die bei einem Update ersetzt werden dürfen. */
    val previous: Map<String, List<String>> = emptyMap(),
) {
    companion object {
        const val ASSET = "exercise_names_de.json"

        fun parse(json: String): GermanNames {
            val o = JSONObject(json)
            fun map(key: String): Map<String, String> {
                val m = o.optJSONObject(key) ?: return emptyMap()
                return m.keys().asSequence().associateWith { m.getString(it) }
            }
            val prev = o.optJSONObject("previous")?.let { p ->
                p.keys().asSequence().associateWith { k -> p.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
            }.orEmpty()
            return GermanNames(map("exercises"), map("machines"), prev)
        }

        fun load(context: Context): GermanNames =
            runCatching { parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }) }
                .getOrElse { GermanNames(emptyMap(), emptyMap()) }
    }
}

/** Deutsche Ausführungshinweise aus `exercise_instructions_de.json` (eigene Übersetzung): Seed-ID -> Schritte. */
internal object GermanInstructions {
    const val ASSET = "exercise_instructions_de.json"

    fun parse(json: String): Map<String, List<String>> {
        val o = JSONObject(json)
        return o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
    }

    fun load(context: Context): Map<String, List<String>> =
        runCatching { parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }) }.getOrElse { emptyMap() }
}
