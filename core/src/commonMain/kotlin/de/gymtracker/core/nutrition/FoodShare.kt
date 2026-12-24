package de.gymtracker.core.nutrition

import de.gymtracker.core.i18n.tr

/**
 * Regeln, ob ein eigenes Lebensmittel mit Open Food Facts geteilt werden darf. Dieselben Prüfungen laufen
 * vorab in der App und noch einmal im Vermittler auf stickpump.de.
 */
object FoodShare {
    const val MIN_NAME = 2
    const val MAX_NAME = 100
    const val MAX_BRAND = 100
    const val MAX_PORTION_G = 5000.0

    /** Ob ein Barcode zum Teilen taugt. Alles außer [OK] sperrt das Teilen. */
    enum class BarcodeCheck { OK, MISSING, INVALID, INTERNAL }

    /**
     * Die 13-stellige Form beginnt mit einem Präfix, das GS1 nicht weltweit vergibt: 020 bis 029 und 200 bis 299
     * (Verteilung innerhalb eines Landes, z. B. Waage), 040 bis 049 und 0000000 (nur innerhalb einer Firma), 050 bis 059 (reserviert),
     * 980 bis 999 (Pfandbons und Gutscheine). Bei EAN-8 gilt dasselbe für alle Nummern mit 2 am Anfang.
     * Quelle: https://www.gs1.org/standards/id-keys/company-prefix
     */
    fun barcodeCheck(raw: String?): BarcodeCheck {
        if (raw.isNullOrBlank()) return BarcodeCheck.MISSING
        val code = Barcode.normalize(raw) ?: return BarcodeCheck.INVALID
        val internal = code.startsWith("0000000") || when (code.length) {
            8 -> code.startsWith("2")
            else -> code.take(3).toInt().let { it in 20..29 || it in 40..59 || it in 200..299 || it >= 980 }
        }
        return if (internal) BarcodeCheck.INTERNAL else BarcodeCheck.OK
    }

    /** Kurzer Grund, warum nicht geteilt werden kann, oder null bei [BarcodeCheck.OK]. */
    fun reason(check: BarcodeCheck): String? = when (check) {
        BarcodeCheck.OK -> null
        BarcodeCheck.MISSING -> tr("Kein Barcode, daher nicht teilbar.", "No barcode, so it can't be shared.")
        BarcodeCheck.INTERNAL -> tr("Interner Barcode, nicht weltweit eindeutig.", "Internal barcode, not globally unique.")
        BarcodeCheck.INVALID -> tr("Barcode ungültig (Prüfziffer).", "Invalid barcode (check digit).")
    }

    /** Der Barcode in der Form, in der er gesendet wird, oder null, wenn er nicht geteilt werden darf. */
    fun barcodeFor(raw: String?): String? = if (barcodeCheck(raw) == BarcodeCheck.OK) Barcode.normalize(raw!!) else null

    /** Teilen geht nur mit einem weltweit eindeutigen Barcode, denn Open Food Facts kennt nur verpackte Produkte. */
    fun canShare(barcode: String?): Boolean = barcodeCheck(barcode) == BarcodeCheck.OK

    /** Null = in Ordnung, sonst die Meldung für den Nutzer. */
    fun problem(barcode: String?, name: String, brand: String?, per100: Nutrients, portionG: Double?): String? {
        val n = name.trim()
        val b = brand?.trim().orEmpty()
        return when {
            barcodeCheck(barcode) != BarcodeCheck.OK -> reason(barcodeCheck(barcode))
            n.length !in MIN_NAME..MAX_NAME -> tr("Der Name muss $MIN_NAME bis $MAX_NAME Zeichen lang sein.", "The name must be $MIN_NAME to $MAX_NAME characters long.")
            n.any { it.isISOControl() } -> tr("Der Name enthält ungültige Zeichen.", "The name contains invalid characters.")
            b.isEmpty() -> tr("Bitte gib den Hersteller an.", "Please enter the manufacturer.")
            b.length > MAX_BRAND || b.any { it.isISOControl() } -> tr("Der Hersteller ist ungültig (höchstens $MAX_BRAND Zeichen).", "The manufacturer is invalid (at most $MAX_BRAND characters).")
            per100.kcal <= 0.0 -> tr("Bitte gib die Kalorien an.", "Please enter the calories.")
            portionG != null && (!portionG.isFinite() || portionG <= 0 || portionG > MAX_PORTION_G) -> tr("Die Portionsgröße ist nicht plausibel.", "The serving size is not plausible.")
            else -> per100.problemPer100()
        }
    }
}
