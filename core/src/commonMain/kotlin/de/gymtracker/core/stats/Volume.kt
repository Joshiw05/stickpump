package de.gymtracker.core.stats

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.monday
import de.gymtracker.core.time.plusDays
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/** Wochen laufen von Montag 00:00 bis zum nächsten Montag in der gegebenen Zeitzone. */
object WeekMath {
    fun weekStart(at: Instant, zone: TimeZone): Instant =
        at.toLocalDateTime(zone).date.monday().atStartOfDayIn(zone)

    /** Beginn der Woche, die [weeksAgo] Wochen vor der Woche von [now] liegt (0 = aktuelle Woche). */
    fun weekStartAgo(now: Instant, zone: TimeZone, weeksAgo: Int): Instant =
        now.toLocalDateTime(zone).date.monday().minusDays(7 * weeksAgo).atStartOfDayIn(zone)

    /** Beginn der Woche nach [weekStart]. Rechnet in Kalendertagen, damit Zeitumstellungen die Woche nicht verschieben. */
    fun nextWeek(weekStart: Instant, zone: TimeZone): Instant =
        weekStart.toLocalDateTime(zone).date.plusDays(7).atStartOfDayIn(zone)
}

/** Zusammenfassung von Muskelvolumen (gewichtete Arbeitssätze) zu Körperregionen. */
object VolumeMath {
    fun byRegion(muscleSets: Map<Muscle, Double>): Map<BodyRegion, Double> =
        BodyRegion.entries.associateWith { r -> muscleSets.filterKeys { it.region == r }.values.sum() }.filterValues { it > 0.0 }
}

/** Wo eine Wochen-Satzzahl im Verhältnis zu den Volumen-Landmarks liegt. */
enum class VolumeZone(val label: String) {
    NONE(tr("Kein Training", "No training")),
    BELOW_MAINTENANCE(tr("Unter Erhalt", "Below maintenance")),
    MAINTENANCE(tr("Erhalt", "Maintenance")),
    PRODUCTIVE(tr("Aufbau", "Growth")),
    HIGH(tr("Hoch", "High")),
    OVER(tr("Über dem Maximum", "Above maximum")),
}

/**
 * Volumen-Landmarks in gewichteten Sätzen pro Woche: MV (Erhalt), MEV (Mindestumfang für Aufbau),
 * MAV (oberes Ende des produktiven Bereichs), MRV (maximal erholbar). Eigene Richtwerte in Anlehnung an
 * gängige Trainingsliteratur, keine exakten Grenzen; individuell stark verschieden.
 * Muskeln, die bei Verbundübungen stark mitarbeiten (vordere Schulter, Gesäß, Nacken, Adduktoren/Abduktoren),
 * haben ein kleines MEV größer 0: Ein einzelner Nebenmuskel-Satz gilt noch nicht als Aufbau.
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

        /** Eigene Werte je Muskel ("CHEST=6,10,16,22;LATS=…"); fehlende oder ungültige Einträge bleiben Standard. */
        fun decodeOverrides(text: String?): Map<Muscle, VolumeLandmarks> {
            if (text.isNullOrBlank()) return emptyMap()
            return text.split(';').mapNotNull { entry ->
                val (name, nums) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                val muscle = Muscle.entries.firstOrNull { it.name == name.trim() } ?: return@mapNotNull null
                val v = nums.split(',').map { it.trim().toDoubleOrNull() ?: return@mapNotNull null }
                if (v.size != 4 || v.any { !it.isFinite() || it < 0.0 || it > MAX_SETS }) return@mapNotNull null
                runCatching { muscle to VolumeLandmarks(v[0], v[1], v[2], v[3]) }.getOrNull()
            }.toMap()
        }

        /** Speichert nur Abweichungen vom Standard. */
        fun encodeOverrides(map: Map<Muscle, VolumeLandmarks>): String =
            map.filter { (m, lm) -> lm != defaults(m) }.entries.sortedBy { it.key.ordinal }
                .joinToString(";") { (m, lm) -> "${m.name}=${lm.mv},${lm.mev},${lm.mav},${lm.mrv}" }

        /** Obergrenze für eigene Eingaben (Sätze pro Woche und Muskel). */
        const val MAX_SETS = 100.0

        private val DEFAULTS: Map<Muscle, VolumeLandmarks> = mapOf(
            Muscle.CHEST to VolumeLandmarks(6.0, 10.0, 16.0, 22.0),
            Muscle.LATS to VolumeLandmarks(6.0, 8.0, 14.0, 22.0),
            Muscle.UPPER_BACK to VolumeLandmarks(6.0, 8.0, 14.0, 22.0),
            Muscle.TRAPS to VolumeLandmarks(0.0, 2.0, 8.0, 16.0),
            Muscle.LOWER_BACK to VolumeLandmarks(0.0, 2.0, 6.0, 10.0),
            Muscle.FRONT_DELTS to VolumeLandmarks(0.0, 2.0, 8.0, 12.0),
            Muscle.SIDE_DELTS to VolumeLandmarks(0.0, 8.0, 16.0, 26.0),
            Muscle.REAR_DELTS to VolumeLandmarks(0.0, 6.0, 14.0, 24.0),
            Muscle.NECK to VolumeLandmarks(0.0, 2.0, 4.0, 10.0),
            Muscle.BICEPS to VolumeLandmarks(4.0, 8.0, 16.0, 26.0),
            Muscle.TRICEPS to VolumeLandmarks(4.0, 6.0, 12.0, 18.0),
            Muscle.FOREARMS to VolumeLandmarks(0.0, 2.0, 8.0, 16.0),
            Muscle.ABS to VolumeLandmarks(0.0, 2.0, 12.0, 22.0),
            Muscle.QUADS to VolumeLandmarks(6.0, 8.0, 14.0, 20.0),
            Muscle.HAMSTRINGS to VolumeLandmarks(4.0, 6.0, 12.0, 18.0),
            Muscle.GLUTES to VolumeLandmarks(0.0, 4.0, 8.0, 16.0),
            Muscle.ADDUCTORS to VolumeLandmarks(0.0, 3.0, 6.0, 12.0),
            Muscle.ABDUCTORS to VolumeLandmarks(0.0, 3.0, 6.0, 12.0),
            Muscle.CALVES to VolumeLandmarks(6.0, 8.0, 14.0, 20.0),
        ).also { check(it.keys == Muscle.entries.toSet()) { "Landmarks für jeden Muskel nötig" } }
    }
}
