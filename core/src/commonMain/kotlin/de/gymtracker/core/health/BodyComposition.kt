package de.gymtracker.core.health

/**
 * Eine Waagen-Messung mit allen Werten, die dazu passen. Anteile in Prozent des Körpergewichts,
 * [muscleMassPercent] ist geschätzt (Magermasse minus Knochenmasse).
 */
data class BodyCompositionSnapshot(
    val timestampMs: Long,
    val weightKg: Double?,
    val bodyFatPercent: Double?,
    val leanMassPercent: Double?,
    val muscleMassPercent: Double?,
    val boneMassPercent: Double?,
    val bodyWaterPercent: Double?,
    val bmrKcal: Double?,
    /** Geschätzte Muskelmasse in kg (Magermasse minus Knochenmasse), null wenn die Waage eines von beiden nicht liefert. */
    val muscleMassKg: Double? = null,
)

/** Veränderung gegenüber der vorigen Messung in Prozentpunkten; null, wenn einer der beiden Werte fehlt. */
data class BodyCompositionChange(val bodyFatPoints: Double?, val muscleMassPoints: Double?)

/** Reine Regeln, die Einzelwerte aus Health Connect zu Messungen zusammenfassen. Eine Waage schreibt jeden Wert als eigenen Eintrag. */
object BodyComposition {
    /** Einträge mit höchstens so viel Abstand gehören zur selben Messung. */
    const val MEASUREMENT_GAP_MS = 15L * 60 * 1000

    /** Fasst die Einträge zeitlich zu Messungen zusammen und berechnet die Anteile. Nur Messungen mit Körperzusammensetzung, älteste zuerst. */
    fun snapshots(samples: List<BodyMetricSample>): List<BodyCompositionSnapshot> {
        val sorted = samples.sortedBy { it.timestampMs }
        val clusters = ArrayList<MutableList<BodyMetricSample>>()
        for (s in sorted) {
            val last = clusters.lastOrNull()
            if (last != null && s.timestampMs - last.last().timestampMs <= MEASUREMENT_GAP_MS) last += s else clusters += mutableListOf(s)
        }
        var knownWeight: Double? = null
        val out = ArrayList<BodyCompositionSnapshot>()
        for (c in clusters) {
            // Letzter Eintrag je Wert gewinnt. Fehlt das Gewicht in der Messung, gilt das zuletzt bekannte.
            val weight = c.lastNonNull { it.weightKg } ?: knownWeight
            c.lastNonNull { it.weightKg }?.let { knownWeight = it }
            val fat = c.lastNonNull { it.bodyFatPercent }
            val lean = c.lastNonNull { it.leanMassKg }
            val bone = c.lastNonNull { it.boneMassKg }
            val water = c.lastNonNull { it.bodyWaterKg }
            val bmr = c.lastNonNull { it.bmrKcal }
            if (fat == null && lean == null && bone == null && water == null && bmr == null) continue
            fun pct(kg: Double?) = if (kg != null && weight != null) kg / weight * 100 else null
            out += BodyCompositionSnapshot(
                timestampMs = c.last().timestampMs,
                weightKg = weight,
                bodyFatPercent = fat,
                leanMassPercent = pct(lean),
                muscleMassPercent = if (lean != null && bone != null) pct(lean - bone) else null,
                boneMassPercent = pct(bone),
                bodyWaterPercent = pct(water),
                bmrKcal = bmr,
                muscleMassKg = if (lean != null && bone != null) lean - bone else null,
            )
        }
        return out
    }

    /** Änderung der neuesten Messung gegenüber der davor, jeweils nur über Messungen, die den Wert haben. */
    fun change(snapshots: List<BodyCompositionSnapshot>): BodyCompositionChange = BodyCompositionChange(
        bodyFatPoints = lastDelta(snapshots) { it.bodyFatPercent },
        muscleMassPoints = lastDelta(snapshots) { it.muscleMassPercent },
    )

    /** Verlauf der Fettmasse in kg; nur Messungen mit Körperfett und bekanntem Gewicht. */
    fun bodyFatKgPoints(snapshots: List<BodyCompositionSnapshot>): List<TrendPoint> = snapshots.mapNotNull { s ->
        val fat = s.bodyFatPercent ?: return@mapNotNull null
        s.weightKg?.let { TrendPoint(s.timestampMs, it * fat / 100) }
    }

    /** Verlauf der geschätzten Muskelmasse in kg; nur Messungen, die Magermasse und Knochenmasse haben. */
    fun muscleMassKgPoints(snapshots: List<BodyCompositionSnapshot>): List<TrendPoint> =
        snapshots.mapNotNull { s -> s.muscleMassKg?.let { TrendPoint(s.timestampMs, it) } }

    /** Verlauf der geschätzten Muskelmasse als Anteil am Körpergewicht der Messung in Prozent. */
    fun muscleMassPercentPoints(snapshots: List<BodyCompositionSnapshot>): List<TrendPoint> =
        snapshots.mapNotNull { s -> s.muscleMassPercent?.let { TrendPoint(s.timestampMs, it) } }

    /** Messungen seit [sinceMs] (einschließlich). */
    fun since(snapshots: List<BodyCompositionSnapshot>, sinceMs: Long) = snapshots.filter { it.timestampMs >= sinceMs }

    /** Body-Mass-Index; null bei fehlender oder unplausibler Größe. */
    fun bmi(weightKg: Double?, heightCm: Double?): Double? {
        if (weightKg == null || heightCm == null || heightCm !in 100.0..250.0) return null
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** WHO-Einstufung des BMI für Erwachsene. */
    enum class BmiClass { UNDER, NORMAL, OVER }

    fun bmiClass(bmi: Double) = when {
        bmi < 18.5 -> BmiClass.UNDER
        bmi < 25.0 -> BmiClass.NORMAL
        else -> BmiClass.OVER
    }

    private inline fun List<BodyMetricSample>.lastNonNull(f: (BodyMetricSample) -> Double?): Double? =
        asReversed().firstNotNullOfOrNull(f)

    private fun lastDelta(s: List<BodyCompositionSnapshot>, f: (BodyCompositionSnapshot) -> Double?): Double? {
        val values = s.mapNotNull(f)
        return if (values.size < 2) null else values.last() - values[values.size - 2]
    }
}
