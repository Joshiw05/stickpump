package de.gymtracker.core.model

/** Grobe Körperpartie für Volumenübersicht und Body-Map. */
enum class BodyRegion(val label: String) {
    CHEST("Brust"),
    BACK("Rücken"),
    SHOULDERS("Schultern"),
    ARMS("Arme"),
    CORE("Rumpf"),
    LEGS("Beine"),
}

/**
 * Feingranulare Muskelgruppe für Volumen-Tracking.
 * Schultern sind in drei Anteile getrennt, weil Hypertrophie-Volumen pro Anteil geplant wird.
 */
enum class Muscle(val label: String, val region: BodyRegion) {
    CHEST("Brust", BodyRegion.CHEST),
    LATS("Latissimus", BodyRegion.BACK),
    UPPER_BACK("Oberer Rücken", BodyRegion.BACK),
    TRAPS("Trapez", BodyRegion.BACK),
    LOWER_BACK("Unterer Rücken", BodyRegion.BACK),
    FRONT_DELTS("Vordere Schulter", BodyRegion.SHOULDERS),
    SIDE_DELTS("Seitliche Schulter", BodyRegion.SHOULDERS),
    REAR_DELTS("Hintere Schulter", BodyRegion.SHOULDERS),
    NECK("Nacken", BodyRegion.SHOULDERS),
    BICEPS("Bizeps", BodyRegion.ARMS),
    TRICEPS("Trizeps", BodyRegion.ARMS),
    FOREARMS("Unterarme", BodyRegion.ARMS),
    ABS("Bauch", BodyRegion.CORE),
    QUADS("Quadrizeps", BodyRegion.LEGS),
    HAMSTRINGS("Beinbeuger", BodyRegion.LEGS),
    GLUTES("Gesäß", BodyRegion.LEGS),
    ADDUCTORS("Adduktoren", BodyRegion.LEGS),
    ABDUCTORS("Abduktoren", BodyRegion.LEGS),
    CALVES("Waden", BodyRegion.LEGS),
}
