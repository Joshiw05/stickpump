package de.gymtracker.core.model

/** Equipment-Kategorie einer Übung, auch Grundlage für Gym-Profile. */
enum class Equipment(val label: String) {
    BARBELL("Langhantel"),
    EZ_BAR("SZ-Stange"),
    DUMBBELL("Kurzhantel"),
    KETTLEBELL("Kettlebell"),
    CABLE("Kabelzug"),
    MACHINE("Maschine"),
    SMITH_MACHINE("Multipresse"),
    BODYWEIGHT("Körpergewicht"),
    BANDS("Bänder"),
    OTHER("Sonstiges"),
    /** Nur Gym-Ausstattung: Hantelbank (flach/schräg). Übungen selbst haben nie dieses Equipment. */
    BENCH("Hantelbank"),
}

/** Rolle eines Muskels in einer Übung. Für Volumen: primär 1,0, sekundär 0,5 (konfigurierbar). */
enum class MuscleRole { PRIMARY, SECONDARY }

/** Kategorie einer Übung. Nur STRENGTH wird automatisch programmiert. */
enum class ExerciseCategory { STRENGTH, CARDIO, STRETCHING, PLYOMETRICS, OTHER }

enum class Mechanic { COMPOUND, ISOLATION }

enum class ForceType { PUSH, PULL, STATIC }

/** Trainingsziel eines Plans. */
enum class ProgramGoal(val label: String) {
    STRENGTH("Kraft"),
    HYPERTROPHY("Hypertrophie"),
    POWERBUILDING("Kraft + Hypertrophie"),
}

/** Herkunft eines Plans. */
enum class ProgramSource { GENERATED, CUSTOM, IMPORTED }

/** Progressionsregel je geplanter Übung. Ausgestaltung folgt in Phase 6. */
enum class ProgressionRule {
    NONE,
    LINEAR,
    DOUBLE_PROGRESSION,
    RIR_AUTOREGULATED,
}

/** Volumen-Gewichtung je Muskelrolle. */
object VolumeWeights {
    const val PRIMARY = 1.0
    const val SECONDARY = 0.5

    fun of(role: MuscleRole): Double = when (role) {
        MuscleRole.PRIMARY -> PRIMARY
        MuscleRole.SECONDARY -> SECONDARY
    }
}
