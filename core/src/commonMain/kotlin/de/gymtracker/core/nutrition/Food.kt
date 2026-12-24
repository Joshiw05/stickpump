package de.gymtracker.core.nutrition

import de.gymtracker.core.i18n.tr

enum class Meal(val label: String) {
    BREAKFAST(tr("Frühstück", "Breakfast")), LUNCH(tr("Mittagessen", "Lunch")), DINNER(tr("Abendessen", "Dinner")), SNACK(tr("Snacks", "Snacks"));

    companion object {
        /** Naheliegende Mahlzeit zur Uhrzeit, Vorauswahl beim zentralen Plus. */
        fun forHour(hour: Int): Meal = when (hour) {
            in 4..10 -> BREAKFAST
            in 11..14 -> LUNCH
            in 17..21 -> DINNER
            else -> SNACK
        }
    }
}

/** Brennwert und Makros, je nach Verwendung pro 100 g (bzw. 100 ml) oder als Summe. */
data class Nutrients(val kcal: Double = 0.0, val proteinG: Double = 0.0, val carbsG: Double = 0.0, val fatG: Double = 0.0) {
    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, proteinG + o.proteinG, carbsG + o.carbsG, fatG + o.fatG)

    /** Umrechnung eines Werts pro 100 g auf [grams]. */
    fun forAmount(grams: Double): Nutrients = (grams / 100).let { Nutrients(kcal * it, proteinG * it, carbsG * it, fatG * it) }

    /** Prüft Angaben pro 100 g, z. B. bei eigenen Lebensmitteln. Null = in Ordnung, sonst die Meldung. */
    fun problemPer100(): String? {
        val all = listOf(kcal, proteinG, carbsG, fatG)
        return when {
            all.any { !it.isFinite() || it < 0 } -> tr("Nährwerte dürfen nicht negativ sein.", "Nutrition values must not be negative.")
            kcal > MAX_KCAL_PER_100 -> tr("Mehr als $MAX_KCAL_PER_100 kcal pro 100 g sind nicht möglich.", "More than $MAX_KCAL_PER_100 kcal per 100 g is not possible.")
            proteinG + carbsG + fatG > MAX_MACROS_PER_100 -> tr("Eiweiß, Kohlenhydrate und Fett ergeben zusammen mehr als 100 g.", "Protein, carbohydrates and fat add up to more than 100 g.")
            else -> null
        }
    }

    companion object {
        /** Reines Fett hat rund 900 kcal pro 100 g. */
        const val MAX_KCAL_PER_100 = 900
        /** Etwas Spielraum für gerundete Packungsangaben. */
        private const val MAX_MACROS_PER_100 = 102.0
    }
}

object Barcode {
    /**
     * Prüft einen gescannten EAN-8, UPC-A, EAN-13 oder GTIN-14 samt Prüfziffer und bringt ihn auf die Form der
     * Lebensmitteldatenbank: ohne führende Nullen, dann auf 8 bzw. 13 Stellen aufgefüllt. Null = kein gültiger Code.
     */
    fun normalize(raw: String): String? {
        val code = raw.trim()
        if (code.length !in setOf(8, 12, 13, 14) || code.any { it !in '0'..'9' }) return null
        val sum = code.dropLast(1).reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        if ((10 - sum % 10) % 10 != code.last() - '0') return null
        val digits = code.trimStart('0')
        return when {
            digits.isEmpty() -> null
            digits.length <= 8 -> digits.padStart(8, '0')
            else -> digits.padStart(13, '0')
        }
    }
}

object FoodSearch {
    /** Wandelt eine Eingabe in eine FTS-Abfrage um: jedes Wort als Präfix, alle müssen vorkommen. Null = nichts zu suchen. */
    fun matchQuery(input: String): String? =
        input.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            .takeIf { words -> words.any { it.length >= 2 } }
            ?.joinToString(" ") { "$it*" }
}
