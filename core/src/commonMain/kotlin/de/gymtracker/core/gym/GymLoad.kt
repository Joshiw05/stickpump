package de.gymtracker.core.gym

import de.gymtracker.core.model.Equipment

/** Gewichtsausstattung eines Gyms (unabhängig von Room). */
data class GymLoadSpec(
    val barKg: Double = 20.0,
    val ezBarKg: Double = 10.0,
    val platesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val dumbbellMinKg: Double = 2.0,
    val dumbbellMaxKg: Double = 50.0,
    val dumbbellStepKg: Double = 2.0,
    val cableStepKg: Double = 2.5,
)

/** Gewichtsstapel einer Maschine. `addOnKg` sind Zusatzgewichte, die einzeln oder kombiniert zugelegt werden. */
data class StackSpec(
    val minKg: Double,
    val maxKg: Double,
    val stepKg: Double,
    val addOnKg: List<Double> = emptyList(),
) {
    init {
        require(stepKg > 0) { "step must be > 0" }
        require(maxKg >= minKg) { "max must be >= min" }
    }
}

/**
 * Welche Gewichte sind an einem Gerät tatsächlich einstellbar? Grundlage für Progression
 * (Phase 6): Vorschläge müssen auf ladbare Werte fallen.
 */
object GymLoad {

    private const val DEFAULT_STEP = 2.5

    /** Alle einstellbaren Werte eines Stapels, aufsteigend. Zusatzgewichte werden kombiniert (höchstens drei). */
    fun stackOptions(stack: StackSpec): List<Double> {
        val base = generateSequence(stack.minKg) { it + stack.stepKg }
            .map(::round2).takeWhile { it <= stack.maxKg + 1e-9 }.toList()
        val addOns = subsetSums(stack.addOnKg.filter { it > 0 }.distinct().take(3))
        return base.flatMap { b -> addOns.map { round2(b + it) } }.distinct().sorted()
    }

    private fun subsetSums(values: List<Double>): List<Double> =
        values.fold(listOf(0.0)) { acc, v -> acc + acc.map { it + v } }.map(::round2).distinct()

    fun dumbbellOptions(spec: GymLoadSpec): List<Double> =
        stackOptions(StackSpec(spec.dumbbellMinKg, spec.dumbbellMaxKg, spec.dumbbellStepKg))

    /** Kleinste Schrittweite für das Gerät; bei Stapel mit Zusatzgewichten die kleinste Lücke. */
    fun increment(equipment: Equipment, spec: GymLoadSpec, stack: StackSpec? = null): Double {
        if (stack != null) {
            val opts = stackOptions(stack)
            return opts.zipWithNext { a, b -> round2(b - a) }.filter { it > 0 }.minOrNull() ?: stack.stepKg
        }
        return when (equipment) {
            Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH_MACHINE ->
                PlateCalculator.smallestStep(spec.platesKg).takeIf { it > 0 } ?: DEFAULT_STEP
            Equipment.DUMBBELL -> spec.dumbbellStepKg
            Equipment.CABLE -> spec.cableStepKg
            Equipment.MACHINE, Equipment.KETTLEBELL, Equipment.BODYWEIGHT, Equipment.BANDS, Equipment.OTHER, Equipment.BENCH -> DEFAULT_STEP
        }
    }

    /** Nächster einstellbarer Wert, der nicht über `weightKg` liegt (rundet ab, nie über das Ziel). */
    fun snapDown(weightKg: Double, equipment: Equipment, spec: GymLoadSpec, stack: StackSpec? = null): Double {
        if (weightKg <= 0) return 0.0
        discreteOptions(equipment, spec, stack)?.let { opts ->
            return opts.lastOrNull { it <= weightKg + 1e-9 } ?: opts.first()
        }
        return when (equipment) {
            Equipment.BARBELL, Equipment.SMITH_MACHINE -> PlateCalculator.load(weightKg, spec.barKg, spec.platesKg).loadedKg
            Equipment.EZ_BAR -> PlateCalculator.load(weightKg, spec.ezBarKg, spec.platesKg).loadedKg
            else -> roundDownToStep(weightKg, increment(equipment, spec))
        }
    }

    /** Nächster einstellbarer Wert (gerundet, kann auch darüber liegen). */
    fun snapNearest(weightKg: Double, equipment: Equipment, spec: GymLoadSpec, stack: StackSpec? = null): Double {
        val down = snapDown(weightKg, equipment, spec, stack)
        val up = next(down, equipment, spec, stack, up = true)
        return if (kotlin.math.abs(up - weightKg) < kotlin.math.abs(weightKg - down)) up else down
    }

    /** Ein Schritt nach oben oder unten ausgehend von einem (ggf. nicht ladbaren) Gewicht. */
    fun next(weightKg: Double, equipment: Equipment, spec: GymLoadSpec, stack: StackSpec? = null, up: Boolean = true): Double {
        discreteOptions(equipment, spec, stack)?.let { opts ->
            return if (up) opts.firstOrNull { it > weightKg + 1e-9 } ?: opts.last()
            else opts.lastOrNull { it < weightKg - 1e-9 } ?: opts.first()
        }
        val step = increment(equipment, spec)
        val snapped = snapDown(weightKg, equipment, spec)
        // Leichter als die leere Stange: Die nächste Stufe ist die Stange selbst.
        if (snapped > weightKg + 1e-9) return snapped
        return if (up) {
            // Von einem ladbaren Wert eine Stufe hoch; ein nicht ladbarer Wert springt auf die nächste Stufe über ihm.
            snapDown(snapped + step, equipment, spec).let { if (it > weightKg + 1e-9) it else snapDown(snapped + 2 * step, equipment, spec) }
        } else {
            val floorKg = when (equipment) {
                Equipment.BARBELL, Equipment.SMITH_MACHINE -> spec.barKg
                Equipment.EZ_BAR -> spec.ezBarKg
                else -> 0.0
            }
            if (snapped < weightKg - 1e-9) snapped else maxOf(floorKg, snapDown(snapped - step, equipment, spec))
        }
    }

    private fun discreteOptions(equipment: Equipment, spec: GymLoadSpec, stack: StackSpec?): List<Double>? = when {
        stack != null -> stackOptions(stack)
        equipment == Equipment.DUMBBELL -> dumbbellOptions(spec)
        else -> null
    }

    private fun roundDownToStep(w: Double, step: Double): Double =
        round2(kotlin.math.floor(w / step + 1e-9) * step)
}
