package de.gymtracker.core.stats

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Ein beendetes Training für die Wochenstatistik. Tonnage ohne Aufwärmsätze. */
data class SessionStat(val startedAt: Instant, val durationSeconds: Long, val workingSets: Int, val tonnageKg: Double)

data class WeekSummary(
    val weekStart: Instant,
    val sessions: Int,
    val workingSets: Int,
    val tonnageKg: Double,
    val durationSeconds: Long,
)

/** Bester Satz je Trainingstag einer Übung für Verlaufsdiagramme. */
data class ExercisePoint(val time: Instant, val e1rmKg: Double?, val topWeightKg: Double, val volumeKg: Double)

object Summaries {

    /** Die letzten [weeks] Wochen (älteste zuerst, aktuelle Woche zuletzt), leere Wochen inklusive. */
    fun weekly(sessions: List<SessionStat>, now: Instant, zone: ZoneId, weeks: Int): List<WeekSummary> {
        require(weeks > 0) { "weeks muss positiv sein" }
        return (weeks - 1 downTo 0).map { ago ->
            val start = WeekMath.weekStartAgo(now, zone, ago)
            val end = WeekMath.nextWeek(start, zone)
            val inWeek = sessions.filter { it.startedAt >= start && it.startedAt < end }
            WeekSummary(
                weekStart = start,
                sessions = inWeek.size,
                workingSets = inWeek.sumOf { it.workingSets },
                tonnageKg = inWeek.sumOf { it.tonnageKg },
                durationSeconds = inWeek.sumOf { it.durationSeconds },
            )
        }
    }

    /**
     * Anzahl aufeinanderfolgender Wochen mit mindestens einem Training, rückwärts ab der aktuellen Woche.
     * Hat die aktuelle Woche noch kein Training, zählt sie nicht als Unterbrechung (die Woche läuft noch).
     */
    fun weekStreak(weekly: List<WeekSummary>): Int {
        var i = weekly.lastIndex
        if (i >= 0 && weekly[i].sessions == 0) i--
        var n = 0
        while (i >= 0 && weekly[i].sessions > 0) { n++; i-- }
        return n
    }

    /** Je Trainingstag: bestes geschätztes 1RM, höchstes Gewicht und Volumen (Gewicht × Wdh.). Älteste zuerst. */
    fun exerciseSeries(sets: List<SetRecord>): List<ExercisePoint> =
        sets.groupBy { it.time }.toSortedMap().map { (time, group) ->
            ExercisePoint(
                time = time,
                e1rmKg = group.mapNotNull { OneRepMax.estimate(it.weightKg, it.reps, it.rir) }.maxOrNull(),
                topWeightKg = group.maxOf { it.weightKg },
                volumeKg = group.sumOf { it.weightKg * it.reps },
            )
        }

    fun duration(start: Instant, end: Instant?): Long = if (end == null) 0 else Duration.between(start, end).seconds.coerceAtLeast(0)
}
