package de.gymtracker.data.seed

import de.gymtracker.data.db.withTransaction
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
import de.gymtracker.data.AssetSource
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.arrayOrNull
import de.gymtracker.data.objects
import de.gymtracker.data.parseJson
import de.gymtracker.data.string
import de.gymtracker.data.stringOrNull
import de.gymtracker.data.strings
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import de.gymtracker.core.seed.SeedInstructions
import de.gymtracker.core.seed.SeedNames
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale

/**
 * Importiert die gebündelten Seed-Übungen (free-exercise-db, Unlicense).
 * Bereits vorhandene Einträge (gleiche `externalId`) werden nicht verändert,
 * damit Nutzeränderungen erhalten bleiben.
 */
class ExerciseSeeder(
    private val assets: AssetSource,
    private val prefs: KeyValueStore,
    private val db: GymDatabase,
    private val machines: MachineCatalog,
) {
    /** Gibt die Anzahl neu eingefügter Übungen zurück. */
    suspend fun seedIfNeeded(): Int {
        var inserted = 0
        if (prefs.getInt(KEY_VERSION, 0) < SEED_VERSION) {
            inserted = seed()
            prefs.edit { putInt(KEY_VERSION, SEED_VERSION) }
        }
        applyLanguage(AppLocale.language)
        return inserted
    }

    /**
     * Stellt Namen und Anleitungen der mitgelieferten Übungen auf die App-Sprache um. Nur Einträge, die noch
     * den Text der anderen Sprache tragen, werden geändert; selbst umbenannte Übungen und eigene Texte bleiben.
     * Läuft nur, wenn sich Sprache oder Seed-Version seit dem letzten Mal geändert haben.
     */
    private val machineStepsEn: Map<String, String> by lazy { MachineInstructionsEn.load(assets) }

    /** Ausführungshinweise eines Geräts als Text; die Katalogsprache ist Deutsch, Englisch kommt aus `machine_instructions_en.json`. */
    private fun MachineSeed.steps(english: Boolean): String =
        instructions.joinToString("\n") { if (english) machineStepsEn[it] ?: it else it }

    suspend fun applyLanguage(language: AppLanguage) {
        val marker = "${language.name}:$SEED_VERSION"
        if (prefs.getString(KEY_LANGUAGE, null) == marker) return
        val english = language == AppLanguage.EN
        val mapped = parse(assets.text(ASSET_FILE)).map(SeedMapping::map)
        val de = GermanNames.load(assets)
        val deText = GermanInstructions.load(assets)
        val dao = db.exerciseDao()
        db.withTransaction {
            for (m in mapped) {
                val existing = dao.getByExternalId(m.externalId) ?: continue
                val german = de.exercises[m.externalId]
                var updated = existing
                val germanName = german ?: m.name
                if (english && existing.name == germanName) updated = updated.copy(name = m.name)
                if (!english && german != null && existing.name == m.name) updated = updated.copy(name = german)
                val germanSteps = SeedInstructions.forInsert("", deText[m.externalId])
                if (english && germanSteps.isNotBlank() && existing.instructions == germanSteps) updated = updated.copy(instructions = m.instructions)
                if (!english && germanSteps.isNotBlank() && existing.instructions.trim() == m.instructions.trim()) updated = updated.copy(instructions = germanSteps)
                if (updated != existing) dao.update(updated)
            }
            for (seed in machines.seeds) {
                val mc = seed.machine
                val existing = dao.getByExternalId(mc.externalId) ?: continue
                val german = de.machines[mc.name]?.let { SeedNames.machineName(mc.brand, it, mc.model) }
                var updated = existing
                // Ausführungshinweise der Geräte: nur umstellen, was noch unverändert aus dem Katalog stammt.
                val stepsDe = seed.steps(false)
                val stepsEn = seed.steps(true)
                if (english && existing.instructions == stepsDe) updated = updated.copy(instructions = stepsEn)
                if (!english && existing.instructions == stepsEn) updated = updated.copy(instructions = stepsDe)
                if (german != null) {
                    if (english && existing.name == german) updated = updated.copy(name = mc.exerciseName)
                    if (!english && existing.name == mc.exerciseName) updated = updated.copy(name = german)
                }
                if (updated != existing) dao.update(updated)
            }
        }
        prefs.edit { putString(KEY_LANGUAGE, marker) }
    }

    suspend fun seed(): Int {
        val mapped = parse(assets.text(ASSET_FILE))
            .map(SeedMapping::map)
        val de = GermanNames.load(assets)
        val deText = GermanInstructions.load(assets)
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
                        dao.update(existing.copy(name = it.name, nameEn = it.nameEn, instructions = seed.steps(AppLocale.language == AppLanguage.EN)))
                    }
                    continue
                }
                val names = SeedNames.forInsert(english, german)
                dao.insertWithMuscles(seed.toEntity().copy(name = names.name, nameEn = names.nameEn, instructions = seed.steps(AppLocale.language == AppLanguage.EN)), seed.toMuscleEntities())
                inserted++
            }
            removeDroppedSeedExercises(dao, mapped.map { it.externalId }.toSet() + machines.seeds.map { it.machine.externalId })
            inserted
        }
    }

    /**
     * Seed-Übungen, die es im Bundle nicht mehr gibt, verschwinden aus der Liste, aber nur wenn sie unberührt sind
     * (siehe `untouchedSeedExercises`). Im Zweifel bleibt eine Übung erhalten.
     */
    private suspend fun removeDroppedSeedExercises(dao: de.gymtracker.data.db.dao.ExerciseDao, keep: Set<String>) {
        val drop = dao.untouchedSeedExercises().filter { it.externalId !in keep }.map { it.id }
        drop.chunked(500).forEach { dao.deleteByIds(it) }
    }

    companion object {
        const val PREFS = "seed"
        const val ASSET_FILE = "exercises.json"
        /** Bei neuen Seed-Daten erhöhen. Der Import ergänzt fehlende Übungen und räumt unberührte, entfernte Seed-Übungen auf. */
        const val SEED_VERSION = 13
        private const val KEY_VERSION = "exercise_seed_version"
        private const val KEY_LANGUAGE = "exercise_language"

        fun parse(json: String): List<SeedExercise> =
            parseJson(json).jsonArray.objects().map { o ->
                fun strings(key: String): List<String> = o.arrayOrNull(key)?.strings().orEmpty()
                SeedExercise(
                    id = o.string("id"),
                    name = o.string("name"),
                    force = o.stringOrNull("force"),
                    mechanic = o.stringOrNull("mechanic"),
                    equipment = o.stringOrNull("equipment"),
                    category = o.stringOrNull("category"),
                    primaryMuscles = strings("primaryMuscles"),
                    secondaryMuscles = strings("secondaryMuscles"),
                    instructions = strings("instructions"),
                    images = strings("images"),
                )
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
            val o = parseJson(json).jsonObject
            fun map(key: String): Map<String, String> = (o[key] as? JsonObject)?.let { m -> m.keys.associateWith { m.string(it) } }.orEmpty()
            val prev = (o["previous"] as? JsonObject)?.mapValues { it.value.jsonArray.strings() }.orEmpty()
            return GermanNames(map("exercises"), map("machines"), prev)
        }

        fun load(assets: AssetSource): GermanNames =
            runCatching { parse(assets.text(ASSET)) }
                .getOrElse { GermanNames(emptyMap(), emptyMap()) }
    }
}

/** Deutsche Ausführungshinweise aus `exercise_instructions_de.json` (eigene Übersetzung): Seed-ID -> Schritte. */
object GermanInstructions {
    const val ASSET = "exercise_instructions_de.json"

    fun parse(json: String): Map<String, List<String>> = parseJson(json).jsonObject.mapValues { it.value.jsonArray.strings() }

    fun load(assets: AssetSource): Map<String, List<String>> =
        runCatching { parse(assets.text(ASSET)) }.getOrElse { emptyMap() }
}

/** Englische Ausführungshinweise der Geräte aus `machine_instructions_en.json` (eigene Übersetzung): deutscher Satz -> Englisch. */
object MachineInstructionsEn {
    const val ASSET = "machine_instructions_en.json"

    fun parse(json: String): Map<String, String> = parseJson(json).jsonObject.mapValues { it.value.jsonPrimitive.content }

    fun load(assets: AssetSource): Map<String, String> = runCatching { parse(assets.text(ASSET)) }.getOrElse { emptyMap() }
}
