package de.gymtracker.core.model

import de.gymtracker.core.i18n.tr

/** Equipment-Kategorie einer Übung, auch Grundlage für Gym-Profile. */
enum class Equipment(val label: String) {
    BARBELL(tr("Langhantel", "Barbell")),
    EZ_BAR(tr("SZ-Stange", "EZ bar")),
    DUMBBELL(tr("Kurzhantel", "Dumbbell")),
    KETTLEBELL("Kettlebell"),
    CABLE(tr("Kabelzug", "Cable machine")),
    MACHINE(tr("Maschine", "Machine")),
    SMITH_MACHINE(tr("Multipresse", "Smith machine")),
    BODYWEIGHT(tr("Körpergewicht", "Body weight")),
    BANDS(tr("Bänder", "Bands")),
    OTHER(tr("Sonstiges", "Other")),
    /** Nur Gym-Ausstattung: Hantelbank (flach/schräg). Übungen selbst haben nie dieses Equipment. */
    BENCH(tr("Hantelbank", "Bench")),
}

/** Rolle eines Muskels in einer Übung. Für Volumen: primär 1,0, sekundär 0,5 (konfigurierbar). */
enum class MuscleRole { PRIMARY, SECONDARY }

/** Kategorie einer Übung. Nur STRENGTH wird automatisch programmiert. */
enum class ExerciseCategory { STRENGTH, CARDIO, STRETCHING, PLYOMETRICS, OTHER }

enum class Mechanic { COMPOUND, ISOLATION }

enum class ForceType { PUSH, PULL, STATIC }

/** Trainingsziel eines Plans. */
enum class ProgramGoal(val label: String) {
    STRENGTH(tr("Kraft", "Strength")),
    HYPERTROPHY(tr("Hypertrophie", "Hypertrophy")),
    POWERBUILDING(tr("Kraft + Hypertrophie", "Strength + hypertrophy")),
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
