package de.gymtracker.core.nutrition

import de.gymtracker.core.i18n.tr

/** Bestimmt, welche Zuckerregel gilt. Die Reihenfolge entspricht der Spalte `kind` in `foods.db`, neue Werte nur anhängen. */
enum class FoodKind {
    FOOD,
    /** Flüssige Kalorien sättigen wenig, daher strengere Zuckergrenzen. */
    DRINK,
    /** Obst und Gemüse ohne Zuckerzusatz: Der eigene Zucker zählt nicht. */
    PRODUCE,
    /** Wird nie bewertet. */
    ALCOHOL,
}

/** Weitere Nährwerte pro 100 g bzw. 100 ml, null = nicht bekannt. */
data class NutrientDetails(
    val sugarG: Double? = null,
    val saturatedFatG: Double? = null,
    val fiberG: Double? = null,
    val saltG: Double? = null,
    val kind: FoodKind = FoodKind.FOOD,
) {
    /** Umrechnung eines Werts pro 100 g auf [grams]. */
    fun forAmount(grams: Double): NutrientDetails = (grams / 100).let { f ->
        copy(sugarG = sugarG?.times(f), saturatedFatG = saturatedFatG?.times(f), fiberG = fiberG?.times(f), saltG = saltG?.times(f))
    }
}

enum class QualityLevel(val label: String) { GOOD(tr("Hochwertig", "High quality")), MEDIUM(tr("Mittel", "Medium")), POOR(tr("Eher selten", "Rather rarely")) }

/** Ergebnis der Ampel mit anzeigbarer Begründung. */
data class FoodQuality(val level: QualityLevel, val positives: List<String>, val negatives: List<String>)

/**
 * Nährwert-Ampel. Eiweiß und Ballaststoffe geben Pluspunkte, Zucker, gesättigtes Fett und Salz Minuspunkte, je 0 bis 2.
 * Wenig Eiweiß oder viele Kohlenhydrate sind kein Minuspunkt. Quellen der Grenzen: docs/DATA_SOURCES.md.
 */
object FoodQualityRater {
    /** Ab [some] gibt es einen Punkt, ab [much] zwei. */
    private class Limits(val some: Double, val much: Double)

    /** Eiweiß in g je 100 kcal, Vorgabe des Nutzers. */
    private val PROTEIN = Limits(6.0, 9.9)
    /** Nährwertangaben "Ballaststoffquelle" und "hoher Ballaststoffgehalt", je 100 g oder je 100 kcal. */
    private val FIBER = Limits(3.0, 6.0)
    private val FIBER_PER_100_KCAL = Limits(1.5, 3.0)
    private val SUGAR = Limits(5.0, 22.5)
    private val SUGAR_DRINK = Limits(2.5, 8.0)
    private val SATURATED = Limits(1.5, 5.0)
    /** Bei Ölen und Fetten zählt der Anteil am Fett, sonst wäre jedes Öl rot. */
    private val SATURATED_SHARE = Limits(0.2, 0.4)
    private const val PURE_FAT_G = 60.0
    private val SALT = Limits(0.3, 1.5)
    /** Darunter sind Werte je 100 kcal nur Rundungsrauschen. */
    private const val MIN_KCAL = 20.0

    /** Null, wenn Zucker, gesättigtes Fett oder Salz unbekannt sind oder eine Bewertung nichts aussagt (Alkohol, Wasser, Kaffee, Light-Getränke). */
    fun rate(per100: Nutrients, details: NutrientDetails): FoodQuality? {
        val sugar = details.sugarG ?: return null
        val saturated = details.saturatedFatG ?: return null
        val salt = details.saltG ?: return null
        val fiber = details.fiberG ?: 0.0
        val hasEnergy = per100.kcal >= MIN_KCAL
        if (details.kind == FoodKind.ALCOHOL) return null
        if (details.kind == FoodKind.DRINK && !hasEnergy && sugar <= SUGAR_DRINK.some) return null
        fun per100Kcal(grams: Double) = if (hasEnergy) grams / per100.kcal * 100 else 0.0

        val protein = atLeast(per100Kcal(per100.proteinG), PROTEIN)
        val fibers = maxOf(atLeast(fiber, FIBER), atLeast(per100Kcal(fiber), FIBER_PER_100_KCAL))
        val sugars = when (details.kind) {
            FoodKind.PRODUCE -> 0
            FoodKind.DRINK -> above(sugar, SUGAR_DRINK)
            else -> above(sugar, SUGAR)
        }
        val saturates = if (per100.fatG >= PURE_FAT_G) above(saturated / per100.fatG, SATURATED_SHARE) else above(saturated, SATURATED)
        val salts = above(salt, SALT)

        val minus = sugars + saturates + salts
        val score = protein + fibers - minus
        return FoodQuality(
            level = when {
                minus == 0 || score >= 1 -> QualityLevel.GOOD
                score <= -2 -> QualityLevel.POOR
                else -> QualityLevel.MEDIUM
            },
            positives = listOfNotNull(reason(protein, tr("gutes Eiweiß", "good protein"), tr("viel Eiweiß", "lots of protein")), reason(fibers, tr("Ballaststoffe", "Fiber"), tr("viele Ballaststoffe", "lots of fiber"))),
            negatives = listOfNotNull(
                reason(sugars, tr("etwas Zucker", "some sugar"), tr("viel Zucker", "lots of sugar")),
                reason(saturates, tr("etwas gesättigtes Fett", "some saturated fat"), tr("viel gesättigtes Fett", "lots of saturated fat")),
                reason(salts, tr("etwas Salz", "some salt"), tr("viel Salz", "lots of salt")),
            ),
        )
    }

    private fun atLeast(v: Double, l: Limits) = if (v >= l.much) 2 else if (v >= l.some) 1 else 0
    private fun above(v: Double, l: Limits) = if (v > l.much) 2 else if (v > l.some) 1 else 0
    private fun reason(points: Int, some: String, much: String) = when (points) { 0 -> null; 1 -> some; else -> much }
}
