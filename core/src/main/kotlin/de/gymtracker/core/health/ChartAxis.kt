package de.gymtracker.core.health

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Achsenbeschriftung und Punktauswahl für Verlaufsdiagramme (rein, ohne Android). */
object ChartAxis {

    /**
     * "Runde" Zwischenwerte für die Y-Achse, z. B. 76, 78, 80 … für 75,7–86,8.
     * Liefert Werte innerhalb von [min, max], höchstens etwa [target] + 1 Stück.
     */
    fun niceTicks(min: Double, max: Double, target: Int = 4): List<Double> {
        if (max - min < 1e-9) return listOf(min)
        val raw = (max - min) / target
        val mag = 10.0.pow(floor(log10(raw)))
        val step = listOf(1.0, 2.0, 5.0, 10.0).map { it * mag }.minBy { abs(kotlin.math.ln(it / raw)) }
        val first = ceil(min / step - 1e-9) * step
        val out = mutableListOf<Double>()
        var v = first
        while (v <= max + 1e-9) {
            out += ((v / step).roundToLong() * step).let { if (abs(it) < 1e-12) 0.0 else it }
            v += step
        }
        return out
    }

    /** Gleichmäßig verteilte Zeitpunkte zwischen [t0] und [t1] einschließlich beider Enden. */
    fun timeTicks(t0: Long, t1: Long, count: Int = 4): List<Long> {
        if (t1 <= t0 || count < 2) return listOf(t0)
        return (0 until count).map { i -> t0 + (t1 - t0) * i / (count - 1) }
    }

    /** Index des Punkts mit dem nächstgelegenen Zeitpunkt (Liste nach Zeit sortiert), null bei leerer Liste. */
    fun nearestIndex(points: List<TrendPoint>, timeMs: Long): Int? {
        if (points.isEmpty()) return null
        var lo = 0
        var hi = points.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (points[mid].timeMs < timeMs) lo = mid + 1 else hi = mid
        }
        if (lo > 0 && abs(points[lo - 1].timeMs - timeMs) <= abs(points[lo].timeMs - timeMs)) return lo - 1
        return lo
    }
}
