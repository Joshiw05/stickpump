package de.gymtracker.core.seed

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.ForceType
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle

/** Rohdaten einer Übung aus free-exercise-db (Unlicense). */
data class SeedExercise(
    val id: String,
    val name: String,
    val force: String?,
    val mechanic: String?,
    val equipment: String?,
    val category: String?,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val instructions: List<String>,
    val images: List<String>,
)

/** Übung nach dem Mapping auf das App-Modell. */
data class MappedExercise(
    val externalId: String,
    val name: String,
    val equipment: Equipment,
    val category: ExerciseCategory,
    val mechanic: Mechanic?,
    val force: ForceType?,
    val instructions: String,
    val imagePaths: List<String>,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
)

object SeedMapping {

    /** Übung mit den Muskeln aus [MuscleTable], sonst mit denen der Quelle. */
    fun map(seed: SeedExercise): MappedExercise {
        val source = fromSource(seed)
        val muscles = MuscleTable.of(seed.id) ?: return source
        return source.copy(primary = muscles.primary, secondary = muscles.secondary)
    }

    /**
     * Zuordnung früherer Versionen: ohne [MuscleTable], mit [corrected] = false auch ohne die erste Korrektur vom Dezember 2026.
     * Der Seeder erkennt daran, welche vorhandenen Übungen noch unverändert sind und umgestellt werden dürfen.
     */
    fun fromSource(seed: SeedExercise, corrected: Boolean = true): MappedExercise {
        val primary = seed.primaryMuscles.flatMap { muscles(it, seed.name, corrected) }.distinct()
        // Ein Muskel ist nie gleichzeitig primär und sekundär.
        var secondary = seed.secondaryMuscles.flatMap { muscles(it, seed.name, corrected) }.distinct() - primary.toSet()
        // Die Quelle ist uneinheitlich: Manche Hammer-Curl-Varianten führen die Unterarme, andere nicht. Alle gleich behandeln.
        if (corrected && Muscle.BICEPS in primary && "hammer curl" in seed.name.lowercase() && Muscle.FOREARMS !in secondary) {
            secondary = secondary + Muscle.FOREARMS
        }
        // Maschinen-Butterfly (Pec Deck): wie im Gerätekatalog arbeitet die vordere Schulter mit.
        if (corrected && seed.name.trim().equals("Butterfly", ignoreCase = true) && Muscle.FRONT_DELTS !in secondary && Muscle.FRONT_DELTS !in primary) {
            secondary = secondary + Muscle.FRONT_DELTS
        }
        return MappedExercise(
            externalId = seed.id,
            name = seed.name.trim(),
            equipment = equipment(seed.equipment, seed.name),
            category = category(seed.category),
            mechanic = when (seed.mechanic) {
                "compound" -> Mechanic.COMPOUND
                "isolation" -> Mechanic.ISOLATION
                else -> null
            },
            force = when (seed.force) {
                "push" -> ForceType.PUSH
                "pull" -> ForceType.PULL
                "static" -> ForceType.STATIC
                else -> null
            },
            instructions = seed.instructions.joinToString("\n") { it.trim() },
            imagePaths = seed.images,
            primary = primary,
            secondary = secondary,
        )
    }

    fun muscles(seedName: String, exerciseName: String, corrected: Boolean = true): List<Muscle> = when (seedName) {
        "abdominals" -> listOf(Muscle.ABS)
        "abductors" -> listOf(Muscle.ABDUCTORS)
        "adductors" -> listOf(Muscle.ADDUCTORS)
        "biceps" -> listOf(Muscle.BICEPS)
        "calves" -> listOf(Muscle.CALVES)
        "chest" -> listOf(Muscle.CHEST)
        "forearms" -> listOf(Muscle.FOREARMS)
        "glutes" -> listOf(Muscle.GLUTES)
        "hamstrings" -> listOf(Muscle.HAMSTRINGS)
        "lats" -> listOf(Muscle.LATS)
        "lower back" -> listOf(Muscle.LOWER_BACK)
        "middle back" -> listOf(Muscle.UPPER_BACK)
        "neck" -> listOf(Muscle.NECK)
        "quadriceps" -> listOf(Muscle.QUADS)
        "traps" -> listOf(Muscle.TRAPS)
        "triceps" -> listOf(Muscle.TRICEPS)
        "shoulders" -> listOf(deltoid(exerciseName, corrected))
        else -> emptyList()
    }

    /**
     * Die Quelle kennt nur "shoulders". Der Anteil wird aus dem Übungsnamen abgeleitet:
     * hintere Schulter (Rear/Face Pull/Reverse Fly/Außenrotation), vordere (Front Raise, Presses),
     * sonst seitliche (Lateral/Side Raise, Upright Row).
     */
    fun deltoid(exerciseName: String, corrected: Boolean = true): Muscle {
        val n = exerciseName.lowercase()
        return when {
            REAR_HINTS.any { it in n } -> Muscle.REAR_DELTS
            "front" in n -> Muscle.FRONT_DELTS
            // Fliegende und Crossover (Schulter-Horizontaladduktion) belasten die vordere, nicht die seitliche Schulter.
            corrected && FRONT_FLY_HINTS.any { it in n } -> Muscle.FRONT_DELTS
            SIDE_HINTS.any { it in n } -> Muscle.SIDE_DELTS
            FRONT_PRESS_HINTS.any { it in n } -> Muscle.FRONT_DELTS
            else -> Muscle.SIDE_DELTS
        }
    }

    fun equipment(seedName: String?, exerciseName: String): Equipment {
        if ("smith" in exerciseName.lowercase()) return Equipment.SMITH_MACHINE
        return when (seedName) {
            "body only" -> Equipment.BODYWEIGHT
            "barbell" -> Equipment.BARBELL
            "dumbbell" -> Equipment.DUMBBELL
            "cable" -> Equipment.CABLE
            "machine" -> Equipment.MACHINE
            "kettlebells" -> Equipment.KETTLEBELL
            "bands" -> Equipment.BANDS
            "e-z curl bar" -> Equipment.EZ_BAR
            else -> Equipment.OTHER
        }
    }

    /**
     * Olympic Weightlifting und Strongman werden bewusst als OTHER geführt:
     * Power/Explosivkraft wird nicht automatisch programmiert (Nicht-Ziel).
     */
    fun category(seedName: String?): ExerciseCategory = when (seedName) {
        "strength", "powerlifting" -> ExerciseCategory.STRENGTH
        "stretching" -> ExerciseCategory.STRETCHING
        "plyometrics" -> ExerciseCategory.PLYOMETRICS
        "cardio" -> ExerciseCategory.CARDIO
        else -> ExerciseCategory.OTHER
    }

    private val REAR_HINTS = listOf(
        "rear", "reverse fly", "reverse flye", "reverse machine fly", "face pull", "back fly", "back flye",
        "pull apart", "external rotation", "internal rotation", "crucifix",
    )
    private val FRONT_FLY_HINTS = listOf("fly", "flye", "crossover")
    private val SIDE_HINTS = listOf("lateral", "side", "upright row", "raise", "scaption", "cuban")
    private val FRONT_PRESS_HINTS = listOf("press", "push", "jerk", "thruster", "snatch", "clean", "handstand")
}
