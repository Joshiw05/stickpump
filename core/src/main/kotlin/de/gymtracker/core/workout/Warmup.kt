package de.gymtracker.core.workout

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.progression.LoadGrid
import kotlin.math.abs

data class WarmupSet(val weightKg: Double, val reps: Int)

/**
 * Aufwärmrampe zum ersten Arbeitsgewicht.
 *
 * - Grundübung, noch nicht warm: 40 % × 8, 60 % × 5, 80 % × 3 (ab 100 kg: 40/60/75/90 % × 8/5/3/1).
 * - Grundübung, Muskel schon durch eine frühere Übung warm: ein Satz mit 65 % × 4.
 * - Isolationsübung: ein Satz mit 50 % × 10, nur wenn der Muskel noch nicht warm ist.
 * - Gewichte fallen auf einstellbare Werte des Geräts (Stange ist die Untergrenze bei Langhanteln).
 * - Sätze, die gleich schwer wie ein vorheriger sind oder zu nah am Arbeitsgewicht liegen (≥ 95 %), entfallen.
 */
object WarmupCalculator {

    private data class Step(val fraction: Double, val reps: Int)

    private val normal = listOf(Step(0.4, 8), Step(0.6, 5), Step(0.8, 3))
    private val heavy = listOf(Step(0.4, 8), Step(0.6, 5), Step(0.75, 3), Step(0.9, 1))
    private const val HEAVY_FROM_KG = 100.0
    private const val TOO_CLOSE = 0.95

    fun plan(
        workKg: Double,
        equipment: Equipment,
        compound: Boolean,
        grid: LoadGrid,
        alreadyWarm: Boolean,
    ): List<WarmupSet> {
        if (workKg <= 0.0 || equipment == Equipment.BODYWEIGHT || equipment == Equipment.BANDS) return emptyList()
        val steps = when {
            compound && alreadyWarm -> listOf(Step(0.65, 4))
            compound -> if (workKg >= HEAVY_FROM_KG) heavy else normal
            alreadyWarm -> emptyList()
            else -> listOf(Step(0.5, 10))
        }
        val result = mutableListOf<WarmupSet>()
        for (s in steps) {
            val w = grid.snapNearest(workKg * s.fraction)
            if (w <= 0.0 || w >= workKg * TOO_CLOSE) continue
            if (result.any { abs(it.weightKg - w) < 1e-6 }) continue
            result += WarmupSet(w, s.reps)
        }
        return result
    }
}
