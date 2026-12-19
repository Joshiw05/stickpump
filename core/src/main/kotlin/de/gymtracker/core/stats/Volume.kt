package de.gymtracker.core.stats

import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Wochen laufen von Montag 00:00 bis zum nächsten Montag in der gegebenen Zeitzone. */
object WeekMath {
    fun weekStart(at: Instant, zone: ZoneId): Instant =
        at.atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant()

    /** Beginn der Woche, die [weeksAgo] Wochen vor der Woche von [now] liegt (0 = aktuelle Woche). */
    fun weekStartAgo(now: Instant, zone: ZoneId, weeksAgo: Int): Instant =
        now.atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weeksAgo.toLong())
            .atStartOfDay(zone).toInstant()

    /** Beginn der Woche nach [weekStart]. Rechnet in Kalendertagen, damit Zeitumstellungen die Woche nicht verschieben. */
    fun nextWeek(weekStart: Instant, zone: ZoneId): Instant =
        weekStart.atZone(zone).toLocalDate().plusWeeks(1).atStartOfDay(zone).toInstant()
}

/** Zusammenfassung von Muskelvolumen (gewichtete Arbeitssätze) zu Körperregionen. */
object VolumeMath {
    fun byRegion(muscleSets: Map<Muscle, Double>): Map<BodyRegion, Double> =
        BodyRegion.entries.associateWith { r -> muscleSets.filterKeys { it.region == r }.values.sum() }.filterValues { it > 0.0 }
}

/** Wo eine Wochen-Satzzahl im Verhältnis zu den Volumen-Landmarks liegt. */
enum class VolumeZone(val label: String) {
    NONE("Kein Training"),
    BELOW_MAINTENANCE("Unter Erhalt"),
    MAINTENANCE("Erhalt"),
    PRODUCTIVE("Aufbau"),
    HIGH("Hoch"),
    OVER("Über dem Maximum"),
}

/**
 * Volumen-Landmarks in gewichteten Sätzen pro Woche: MV (Erhalt), MEV (Mindestumfang für Aufbau),
 * MAV (oberes Ende des produktiven Bereichs), MRV (maximal erholbar). Eigene Richtwerte in Anlehnung an
 * gängige Trainingsliteratur, keine exakten Grenzen; individuell stark verschieden.
 */
data class VolumeLandmarks(val mv: Double, val mev: Double, val mav: Double, val mrv: Double) {
    init {
        require(0.0 <= mv && mv <= mev && mev <= mav && mav <= mrv) { "Landmarks müssen aufsteigend sein: $this" }
    }

    fun zone(sets: Double): VolumeZone = when {
        sets <= 0.0 -> VolumeZone.NONE
        sets < mv -> VolumeZone.BELOW_MAINTENANCE
        sets < mev -> VolumeZone.MAINTENANCE
        sets <= mav -> VolumeZone.PRODUCTIVE
        sets <= mrv -> VolumeZone.HIGH
        else -> VolumeZone.OVER
    }

    companion object {
        fun defaults(m: Muscle): VolumeLandmarks = DEFAULTS.getValue(m)

        private val DEFAULTS: Map<Muscle, VolumeLandmarks> = mapOf(
            Muscle.CHEST to VolumeLandmarks(6.0, 10.0, 16.0, 22.0),
            Muscle.LATS to VolumeLandmarks(6.0, 8.0, 14.0, 22.0),
            Muscle.UPPER_BACK to VolumeLandmarks(6.0, 8.0, 14.0, 22.0),
            Muscle.TRAPS to VolumeLandmarks(0.0, 2.0, 8.0, 16.0),
            Muscle.LOWER_BACK to VolumeLandmarks(0.0, 2.0, 6.0, 10.0),
            Muscle.FRONT_DELTS to VolumeLandmarks(0.0, 0.0, 6.0, 12.0),
            Muscle.SIDE_DELTS to VolumeLandmarks(0.0, 8.0, 16.0, 26.0),
            Muscle.REAR_DELTS to VolumeLandmarks(0.0, 6.0, 14.0, 24.0),
            Muscle.NECK to VolumeLandmarks(0.0, 0.0, 4.0, 10.0),
            Muscle.BICEPS to VolumeLandmarks(4.0, 8.0, 16.0, 26.0),
            Muscle.TRICEPS to VolumeLandmarks(4.0, 6.0, 12.0, 18.0),
            Muscle.FOREARMS to VolumeLandmarks(0.0, 2.0, 8.0, 16.0),
            Muscle.ABS to VolumeLandmarks(0.0, 2.0, 12.0, 22.0),
            Muscle.QUADS to VolumeLandmarks(6.0, 8.0, 14.0, 20.0),
            Muscle.HAMSTRINGS to VolumeLandmarks(4.0, 6.0, 12.0, 18.0),
            Muscle.GLUTES to VolumeLandmarks(0.0, 0.0, 8.0, 16.0),
            Muscle.ADDUCTORS to VolumeLandmarks(0.0, 0.0, 6.0, 12.0),
            Muscle.ABDUCTORS to VolumeLandmarks(0.0, 0.0, 6.0, 12.0),
            Muscle.CALVES to VolumeLandmarks(6.0, 8.0, 14.0, 20.0),
        ).also { check(it.keys == Muscle.entries.toSet()) { "Landmarks für jeden Muskel nötig" } }
    }
}
