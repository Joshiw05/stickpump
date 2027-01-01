package de.gymtracker.core.model

import de.gymtracker.core.i18n.groupedThousands
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.workout.NumberInput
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

    /**
     * Text für die Anzeige: kg bis 2 Nachkommastellen, lb auf halbe Pfund gerundet ("45", "220.5").
     * Die Halbpfund-Rundung gleicht die kg-Rundung auf 0,01 aus, damit z. B. 20 × 10-lb-Stufen "200" bleiben.
     */
    fun format(kg: Double): String = when (this) {
        KG -> NumberInput.formatWeight(kg)
        LB -> NumberInput.formatWeight((fromKg(kg) * 2).roundToInt() / 2.0)
    }

    /** Wie [format], aber für Anzeigetexte mit Dezimalkomma ("82,14"). Eingabefelder behalten [format]. */
    fun display(kg: Double): String = format(kg).localDecimal()

    /** Rechnet die kg-Angaben in einem fertigen Text um, z. B. in Begründungen aus `:core` ("82,5 kg" wird "182 lb"). */
    fun inText(text: String): String =
        if (this == KG) text
        else KG_IN_TEXT.replace(text) { m -> display(m.groupValues[1].replace(',', '.').toDouble()) + " " + symbol }

    /** Eingabe in dieser Einheit nach kg. Null bei leerer oder ungültiger Eingabe. */
    fun parse(text: String): Double? = NumberInput.parseWeight(text)?.let { toKg(it) }

    /** Anzeige eines Gesamtvolumens auf Deutsch: kg als Tonnen ("12,5 t"), lb ganzzahlig mit Tausenderpunkt ("27.558 lb"). */
    fun formatTonnage(kg: Double): String = when (this) {
        KG -> NumberInput.formatWeight(kg / 1000.0).localDecimal() + " t"
        LB -> fromKg(kg).roundToInt().groupedThousands() + " lb"
    }

    companion object {
        const val LB_PER_KG = 2.2046226218
        private val KG_IN_TEXT = Regex("""(\d+(?:[.,]\d+)?) kg\b""")

        /** Rundet auf das nächste Vielfaches von [step] (z. B. 2.5), mindestens 0. */
        fun roundToStep(value: Double, step: Double): Double {
            require(step > 0.0) { "step must be > 0" }
            return ((value / step).roundToInt() * step).coerceAtLeast(0.0)
        }
    }
}
