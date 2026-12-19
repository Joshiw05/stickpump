package de.gymtracker.core.stats

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Reine Kennzahlen fürs Dashboard (Mini-Diagramme und Gewohnheiten). */
object DashboardStats {

    /** Arbeitssätze der letzten [count] Trainings, ältestes zuerst. [newestFirst] ist nach Datum absteigend sortiert. */
    fun lastWorkoutSets(newestFirst: List<Int>, count: Int = 7): List<Int> =
        newestFirst.take(count).reversed()

    /** Trainierte Kalendertage in lokaler Zeit. */
    fun trainedDates(starts: List<Instant>, zone: ZoneId): Set<LocalDate> =
        starts.map { it.atZone(zone).toLocalDate() }.toSet()

    /** Letzte [days] Tage bis einschließlich [today], ältester Tag zuerst; true = Training an dem Tag. */
    fun habitDays(trained: Set<LocalDate>, today: LocalDate, days: Int = 30): List<Boolean> =
        (days - 1 downTo 0).map { today.minusDays(it.toLong()) in trained }

    /** Anzahl Trainingstage in der laufenden Woche (Montag bis Sonntag). */
    fun daysThisWeek(trained: Set<LocalDate>, today: LocalDate): Int {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return trained.count { it in monday..sunday }
    }
}
