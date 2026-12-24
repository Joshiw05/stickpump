package de.gymtracker.core.nutrition

import de.gymtracker.core.i18n.tr

/**
 * Regeln, ob ein eigenes Lebensmittel mit Open Food Facts geteilt werden darf. Dieselben Prüfungen laufen
 * vorab in der App und noch einmal im Vermittler auf stickpump.de.
 */
object FoodShare {
    const val MIN_NAME = 2
    const val MAX_NAME = 100
    const val MAX_PORTION_G = 5000.0

    /** Der Barcode in der Form, in der er gesendet wird, oder null, wenn er fehlt oder ungültig ist. */
    fun barcodeFor(raw: String?): String? = raw?.let(Barcode::normalize)

    /** Teilen geht nur mit gültigem Barcode, denn Open Food Facts kennt nur verpackte Produkte. */
    fun canShare(barcode: String?): Boolean = barcodeFor(barcode) != null

    /** Null = in Ordnung, sonst die Meldung für den Nutzer. */
    fun problem(barcode: String?, name: String, per100: Nutrients, portionG: Double?): String? {
        val n = name.trim()
        return when {
            barcodeFor(barcode) == null -> tr("Ohne gültigen Barcode kann das Lebensmittel nicht geteilt werden.", "Without a valid barcode the food cannot be shared.")
            n.length !in MIN_NAME..MAX_NAME -> tr("Der Name muss $MIN_NAME bis $MAX_NAME Zeichen lang sein.", "The name must be $MIN_NAME to $MAX_NAME characters long.")
            n.any { it.isISOControl() } -> tr("Der Name enthält ungültige Zeichen.", "The name contains invalid characters.")
            per100.kcal <= 0.0 -> tr("Bitte gib die Kalorien an.", "Please enter the calories.")
            portionG != null && (!portionG.isFinite() || portionG <= 0 || portionG > MAX_PORTION_G) -> tr("Die Portionsgröße ist nicht plausibel.", "The serving size is not plausible.")
            else -> per100.problemPer100()
        }
    }
}
