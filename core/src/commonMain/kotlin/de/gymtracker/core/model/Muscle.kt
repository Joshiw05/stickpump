package de.gymtracker.core.model

import de.gymtracker.core.i18n.tr

/** Grobe Körperpartie für Volumenübersicht und Body-Map. */
enum class BodyRegion(val label: String) {
    CHEST(tr("Brust", "Chest")),
    BACK(tr("Rücken", "Back")),
    SHOULDERS(tr("Schultern", "Shoulders")),
    ARMS(tr("Arme", "Arms")),
    CORE(tr("Rumpf", "Core")),
    LEGS(tr("Beine", "Legs")),
}

/**
 * Feingranulare Muskelgruppe für Volumen-Tracking.
 * Schultern sind in drei Anteile getrennt, weil Hypertrophie-Volumen pro Anteil geplant wird.
 */
enum class Muscle(val label: String, val region: BodyRegion) {
    CHEST(tr("Brust", "Chest"), BodyRegion.CHEST),
    LATS(tr("Latissimus", "Lats"), BodyRegion.BACK),
    UPPER_BACK(tr("Oberer Rücken", "Upper back"), BodyRegion.BACK),
    TRAPS(tr("Trapez", "Traps"), BodyRegion.BACK),
    LOWER_BACK(tr("Unterer Rücken", "Lower back"), BodyRegion.BACK),
    FRONT_DELTS(tr("Vordere Schulter", "Front delts"), BodyRegion.SHOULDERS),
    SIDE_DELTS(tr("Seitliche Schulter", "Side delts"), BodyRegion.SHOULDERS),
    REAR_DELTS(tr("Hintere Schulter", "Rear delts"), BodyRegion.SHOULDERS),
    NECK(tr("Nacken", "Neck"), BodyRegion.SHOULDERS),
    BICEPS(tr("Bizeps", "Biceps"), BodyRegion.ARMS),
    TRICEPS(tr("Trizeps", "Triceps"), BodyRegion.ARMS),
    FOREARMS(tr("Unterarme", "Forearms"), BodyRegion.ARMS),
    ABS(tr("Bauch", "Abs"), BodyRegion.CORE),
    QUADS(tr("Quadrizeps", "Quadriceps"), BodyRegion.LEGS),
    HAMSTRINGS(tr("Beinbeuger", "Hamstrings"), BodyRegion.LEGS),
    GLUTES(tr("Gesäß", "Glutes"), BodyRegion.LEGS),
    ADDUCTORS(tr("Adduktoren", "Adductors"), BodyRegion.LEGS),
    ABDUCTORS(tr("Abduktoren", "Abductors"), BodyRegion.LEGS),
    CALVES(tr("Waden", "Calves"), BodyRegion.LEGS),
}
