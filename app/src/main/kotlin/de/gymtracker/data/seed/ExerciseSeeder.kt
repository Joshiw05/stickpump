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
import org.json.JSONArray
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
        val dao = db.exerciseDao()
        return db.withTransaction {
            var inserted = 0
            for (m in mapped) {
                if (dao.getByExternalId(m.externalId) != null) continue
                dao.insertWithMuscles(m.toEntity(), m.toMuscleEntities())
                inserted++
            }
            inserted
        }
    }

    companion object {
        const val ASSET_FILE = "exercises.json"
        /** Bei neuen Seed-Daten erhöhen. Der Import ergänzt nur fehlende Übungen. */
        const val SEED_VERSION = 1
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
    imagePaths = imagePaths,
)

internal fun MappedExercise.toMuscleEntities(): List<ExerciseMuscleEntity> =
    primary.map { ExerciseMuscleEntity(0, it, MuscleRole.PRIMARY) } +
        secondary.map { ExerciseMuscleEntity(0, it, MuscleRole.SECONDARY) }
