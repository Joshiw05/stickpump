package de.gymtracker.core.gym

import kotlin.math.floor
import kotlin.math.round

/** Ergebnis einer Scheibenberechnung. Alle Werte in kg. */
data class PlateLoad(
    val targetKg: Double,
    val barKg: Double,
    /** Scheiben für EINE Seite, absteigend. */
    val perSide: List<Double>,
    /** Tatsächlich geladenes Gesamtgewicht (Stange + beide Seiten). */
    val loadedKg: Double,
) {
    /** Fehlbetrag zum Ziel (positiv: Ziel liegt über dem Ladbaren). */
    val shortfallKg: Double get() = round2(targetKg - loadedKg)
    val isExact: Boolean get() = shortfallKg == 0.0
}

/**
 * Berechnet, welche Scheiben pro Seite auf eine Langhantel gehören.
 * Scheiben werden paarweise und in beliebiger Anzahl angenommen. Es wird nie mehr geladen als das
 * Ziel; ist es nicht exakt ladbar, ergibt sich das nächstniedrigere ladbare Gewicht.
 */
object PlateCalculator {

    fun load(targetKg: Double, barKg: Double, platesKg: List<Double>): PlateLoad {
        val plates = platesKg.filter { it > 0 }.distinct().sortedDescending()
        if (targetKg <= barKg || plates.isEmpty()) {
            return PlateLoad(targetKg, barKg, emptyList(), barKg)
        }
        // In 0,01-kg-Einheiten rechnen, um Gleitkommafehler zu vermeiden.
        var remaining = floor((targetKg - barKg) / 2.0 * 100.0 + 1e-6).toLong()
        val result = mutableListOf<Double>()
        for (p in plates) {
            val unit = round(p * 100.0).toLong()
            if (unit <= 0) continue
            val n = remaining / unit
            repeat(n.toInt()) { result += p }
            remaining -= n * unit
        }
        return PlateLoad(targetKg, barKg, result, round2(barKg + 2 * result.sum()))
    }

    /** Kleinste Gewichtsänderung der Langhantel (zwei kleinste Scheiben). */
    fun smallestStep(platesKg: List<Double>): Double =
        platesKg.filter { it > 0 }.minOrNull()?.let { 2 * it } ?: 0.0
}

internal fun round2(v: Double): Double = round(v * 100.0) / 100.0
