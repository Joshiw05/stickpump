package de.gymtracker.core.workout

import de.gymtracker.core.progression.LoadGrid

object DropSets {
    /** Gewichte für `count` aufeinanderfolgende Drop-Sätze: je ~20 % weniger, auf einstellbare Werte abgerundet. */
    fun plan(fromKg: Double, grid: LoadGrid, count: Int = 1, dropFraction: Double = 0.2): List<Double> {
        require(count >= 1 && dropFraction in 0.05..0.5) { "invalid drop parameters" }
        if (fromKg <= 0.0) return emptyList()
        val out = mutableListOf<Double>()
        var prev = fromKg
        repeat(count) {
            var next = grid.snapDown(prev * (1.0 - dropFraction))
            if (next >= prev - 1e-6) next = grid.down(prev)
            if (next <= 0.0 || next >= prev - 1e-6) return out
            out += next
            prev = next
        }
        return out
    }
}
