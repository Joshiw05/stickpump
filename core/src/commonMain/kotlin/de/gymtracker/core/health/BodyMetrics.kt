package de.gymtracker.core.health

/** Eine Messung aus einer Gesundheitsquelle (z. B. Health Connect). Gewicht in kg, Körperfett in Prozent. */
data class BodyMetricSample(
    val externalId: String,
    val timestampMs: Long,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    /** Magermasse, Knochenmasse und Körperwasser als Masse in kg (so legt Health Connect sie ab), Grundumsatz in kcal pro Tag. */
    val leanMassKg: Double? = null,
    val boneMassKg: Double? = null,
    val bodyWaterKg: Double? = null,
    val bmrKcal: Double? = null,
)

/** Reine Regeln für Import, Deduplizierung und Auswertung von Körperdaten. */
object BodyMetrics {
    val WEIGHT_RANGE_KG = 20.0..400.0
    val BODY_FAT_RANGE = 1.0..75.0
    val LEAN_MASS_RANGE_KG = 10.0..300.0
    val BONE_MASS_RANGE_KG = 0.5..10.0
    val BODY_WATER_RANGE_KG = 5.0..200.0
    val BMR_RANGE_KCAL = 500.0..6000.0
    /** Ohne Verlaufs-Berechtigung liefert Health Connect ohnehin nur die letzten 30 Tage. */
    const val INITIAL_DAYS = 365L
    /** Vollständiger Verlauf: so weit zurück, dass praktisch alle Messungen erfasst werden. */
    const val FULL_HISTORY_DAYS = 365L * 30
    const val OVERLAP_DAYS = 2L
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * Bereinigt Rohdaten: unplausible Werte entfallen (Messung ohne gültigen Wert wird verworfen),
     * doppelte `externalId` werden zusammengeführt (die Messung mit dem neueren Zeitstempel gewinnt),
     * Ergebnis aufsteigend nach Zeit.
     */
    fun normalize(samples: List<BodyMetricSample>): List<BodyMetricSample> {
        val valid = samples.mapNotNull { s ->
            val w = s.weightKg?.takeIf { it.isFinite() && it in WEIGHT_RANGE_KG }
            val f = s.bodyFatPercent?.takeIf { it.isFinite() && it in BODY_FAT_RANGE }
            val lean = s.leanMassKg?.takeIf { it.isFinite() && it in LEAN_MASS_RANGE_KG }
            val bone = s.boneMassKg?.takeIf { it.isFinite() && it in BONE_MASS_RANGE_KG }
            val water = s.bodyWaterKg?.takeIf { it.isFinite() && it in BODY_WATER_RANGE_KG }
            val bmr = s.bmrKcal?.takeIf { it.isFinite() && it in BMR_RANGE_KCAL }
            if (w == null && f == null && lean == null && bone == null && water == null && bmr == null) null
            else s.copy(weightKg = w, bodyFatPercent = f, leanMassKg = lean, boneMassKg = bone, bodyWaterKg = water, bmrKcal = bmr)
        }
        return valid.groupBy { it.externalId }
            .map { (_, group) -> group.maxBy { it.timestampMs } }
            .sortedBy { it.timestampMs }
    }

    /**
     * Beginn des Lesefensters: beim ersten Sync [INITIAL_DAYS] Tage zurück, danach seit dem letzten
     * Sync minus [OVERLAP_DAYS] (Überlappung fängt spät eingetroffene Messungen ab, Duplikate entfallen per `externalId`).
     */
    fun syncStartMs(lastSyncMs: Long?, nowMs: Long, needsFullHistory: Boolean = false): Long {
        // Einmal den gesamten Verlauf lesen, sobald die Verlaufs-Berechtigung neu erteilt wurde.
        if (needsFullHistory) return nowMs - FULL_HISTORY_DAYS * DAY_MS
        val initial = nowMs - INITIAL_DAYS * DAY_MS
        if (lastSyncMs == null || lastSyncMs <= 0L) return initial
        return (lastSyncMs - OVERLAP_DAYS * DAY_MS).coerceIn(initial, nowMs)
    }

    /** Die letzten [n] Gewichtswerte in zeitlicher Reihenfolge (älteste zuerst). */
    fun lastWeights(samples: List<BodyMetricSample>, n: Int): List<Double> =
        samples.filter { it.weightKg != null }.sortedBy { it.timestampMs }.takeLast(n).map { it.weightKg!! }

    fun latestWeight(samples: List<BodyMetricSample>): BodyMetricSample? =
        samples.filter { it.weightKg != null }.maxByOrNull { it.timestampMs }

    fun latestBodyFat(samples: List<BodyMetricSample>): BodyMetricSample? =
        samples.filter { it.bodyFatPercent != null }.maxByOrNull { it.timestampMs }

    /**
     * Soll ein Health-Connect-Gewicht das gespeicherte Körpergewicht ersetzen? Nur wenn die Übernahme an ist
     * und die Messung neuer ist als der aktuelle Wert, damit eine neuere manuelle Eingabe nicht still überschrieben wird.
     */
    fun shouldAdoptWeight(enabled: Boolean, currentAtMs: Long, sampleAtMs: Long): Boolean =
        enabled && sampleAtMs > currentAtMs
}
