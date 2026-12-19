package de.gymtracker.core.stats

import de.gymtracker.core.model.Muscle

enum class BodySide { FRONT, BACK }

/**
 * Verbindet die Flächen der Körperkarte (Bezeichner aus den SVG-Daten) mit unseren Muskeln.
 * Eine Fläche zeigt den höchsten Wert der zugeordneten Muskeln. Flächen ohne Zuordnung bleiben neutral.
 */
object BodyMap {
    private val front: Map<String, List<Muscle>> = mapOf(
        "chest" to listOf(Muscle.CHEST),
        "abs" to listOf(Muscle.ABS),
        "obliques" to listOf(Muscle.ABS),
        "deltoids" to listOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS),
        "biceps" to listOf(Muscle.BICEPS),
        "triceps" to listOf(Muscle.TRICEPS),
        "forearm" to listOf(Muscle.FOREARMS),
        "trapezius" to listOf(Muscle.TRAPS),
        "neck" to listOf(Muscle.NECK),
        "quadriceps" to listOf(Muscle.QUADS),
        "adductors" to listOf(Muscle.ADDUCTORS),
        "calves" to listOf(Muscle.CALVES),
    )

    private val back: Map<String, List<Muscle>> = mapOf(
        "trapezius" to listOf(Muscle.TRAPS),
        "upper-back" to listOf(Muscle.UPPER_BACK, Muscle.LATS),
        "lower-back" to listOf(Muscle.LOWER_BACK),
        "deltoids" to listOf(Muscle.REAR_DELTS, Muscle.SIDE_DELTS),
        "triceps" to listOf(Muscle.TRICEPS),
        "forearm" to listOf(Muscle.FOREARMS),
        "gluteal" to listOf(Muscle.GLUTES, Muscle.ABDUCTORS),
        "hamstring" to listOf(Muscle.HAMSTRINGS),
        "adductors" to listOf(Muscle.ADDUCTORS),
        "calves" to listOf(Muscle.CALVES),
        "neck" to listOf(Muscle.NECK),
    )

    fun slugs(side: BodySide): Map<String, List<Muscle>> = if (side == BodySide.FRONT) front else back

    /** Wert je Fläche. Flächen, für die kein zugeordneter Muskel einen Wert hat, fehlen. */
    fun slugValues(side: BodySide, muscleValues: Map<Muscle, Double>): Map<String, Double> =
        slugs(side).mapNotNull { (slug, muscles) ->
            muscles.mapNotNull { muscleValues[it] }.maxOrNull()?.let { slug to it }
        }.toMap()
}
