package de.gymtracker.core.model

import kotlin.math.roundToInt

/** Anzeigeeinheit. Intern wird immer in kg gespeichert. */
enum class WeightUnit(val symbol: String) {
    KG("kg"),
    LB("lb");

    /** Rechnet einen kg-Wert in diese Einheit um. */
    fun fromKg(kg: Double): Double = when (this) {
        KG -> kg
        LB -> kg * LB_PER_KG
    }

    /** Rechnet einen Wert dieser Einheit nach kg um. */
    fun toKg(value: Double): Double = when (this) {
        KG -> value
        LB -> value / LB_PER_KG
    }

    companion object {
        const val LB_PER_KG = 2.2046226218

        /** Rundet auf das nächste Vielfaches von [step] (z. B. 2.5), mindestens 0. */
        fun roundToStep(value: Double, step: Double): Double {
            require(step > 0.0) { "step must be > 0" }
            return ((value / step).roundToInt() * step).coerceAtLeast(0.0)
        }
    }
}
